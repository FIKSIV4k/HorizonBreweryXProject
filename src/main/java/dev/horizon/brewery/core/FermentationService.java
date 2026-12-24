package dev.horizon.brewery.core;

import dev.horizon.brewery.HorizonBrewery;
import dev.horizon.brewery.core.RecipeRegistry.BrewRecipe;
import dev.horizon.brewery.core.RecipeRegistry.YeastProfile;
import org.bukkit.Material;
import org.bukkit.block.Block;

import java.sql.SQLException;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.UUID;
import java.util.logging.Level;

public final class FermentationService {
    private final HorizonBrewery plugin;
    private final RecipeRegistry recipes;
    private final BreweryStore store;

    /*
     * Barrel interactions and the global scheduler both run synchronously on the
     * server thread. A plain HashMap is sufficient and avoids concurrent-map
     * overhead. The priority queue means ordinary ticks do not scan every barrel.
     */
    private final Map<LocationKey, VesselState> vessels = new HashMap<>();
    private final PriorityQueue<DueVessel> dueVessels =
            new PriorityQueue<>(Comparator.comparingLong(DueVessel::wakeAt));
    private final int maxIngredients;

    public FermentationService(HorizonBrewery plugin, RecipeRegistry recipes, BreweryStore store) {
        this.plugin = plugin;
        this.recipes = recipes;
        this.store = store;
        this.maxIngredients = Math.max(1, plugin.getConfig().getInt("settings.max-ingredients-per-vessel", 64));
    }

    public void load(Collection<VesselState> loaded) {
        vessels.clear();
        dueVessels.clear();
        for (VesselState state : loaded) {
            LocationKey key = new LocationKey(state.worldId(), state.x(), state.y(), state.z());
            vessels.put(key, state);
            enqueueIfScheduled(key, state);
        }
    }

    public int activeVesselCount() {
        return vessels.size();
    }

    public void reloadRecipes() {
        // Recipe data is looked up on demand; existing vessels keep their saved recipe id and timers.
    }

    public VesselState get(Block block) {
        return vessels.get(LocationKey.of(block));
    }

    public boolean addIngredient(Block block, Material material) {
        if (!recipes.isIngredient(material)) return false;
        LocationKey key = LocationKey.of(block);
        VesselState state = vessels.getOrDefault(key, empty(key));
        if (state.phase() != VesselState.Phase.MIXING) return false;

        Map<String, Integer> ingredients = new HashMap<>(state.ingredients());
        int current = ingredients.getOrDefault(material.name(), 0);
        int total = ingredients.values().stream().mapToInt(Integer::intValue).sum();
        if (total >= maxIngredients || current >= maxIngredients) return false;

        ingredients.put(material.name(), current + 1);
        if (!recipes.canStillMatch(ingredients)) return false;

        return save(key, state.withIngredients(ingredients));
    }

    public StartResult start(Block block, String yeastId) {
        LocationKey key = LocationKey.of(block);
        VesselState state = vessels.get(key);
        if (state == null || state.ingredients().isEmpty()) return StartResult.NO_INGREDIENTS;
        if (state.phase() != VesselState.Phase.MIXING) return StartResult.ALREADY_STARTED;

        BrewRecipe recipe = recipes.match(state.ingredients()).orElse(null);
        if (recipe == null) return StartResult.NO_RECIPE;
        YeastProfile yeast = recipes.yeast(yeastId).orElse(null);
        if (yeast == null) return StartResult.UNKNOWN_YEAST;
        if (!recipe.allowedYeasts().isEmpty() && !recipe.allowedYeasts().contains(yeast.id())) {
            return StartResult.WRONG_YEAST;
        }
        if (!yeast.allows(recipe.id())) return StartResult.WRONG_YEAST;

        long now = System.currentTimeMillis();
        long duration = scaleSeconds(recipe.fermentationSeconds(), 1_000.0 / yeast.fermentationSpeed());
        double quality = Math.max(0.1, Math.min(2.0, yeast.qualityMultiplier()));
        VesselState started = state.withPhase(
                recipe.id(),
                yeast.id(),
                VesselState.Phase.FERMENTING,
                now,
                safeAdd(now, duration),
                quality
        );
        return save(key, started) ? StartResult.STARTED : StartResult.SAVE_FAILED;
    }

    /**
     * Called by one global scheduler. Only deadlines that have actually expired
     * are processed. No player, chunk, block or entity scans are performed.
     */
    public void tick(long now) {
        while (!dueVessels.isEmpty() && dueVessels.peek().wakeAt() <= now) {
            DueVessel due = dueVessels.poll();
            VesselState current = vessels.get(due.key());

            // A newer save may have replaced this deadline. Ignore stale queue nodes.
            if (current == null || current.phase() != due.phase() || current.readyAt() != due.readyAt()) {
                continue;
            }

            BrewRecipe recipe = recipes.get(current.recipeId()).orElse(null);
            if (recipe == null) {
                VesselState reset = current.withPhase(
                        null, null, VesselState.Phase.MIXING, 0L, 0L, 1.0
                );
                if (!save(due.key(), reset)) {
                    retry(due, now);
                }
                plugin.getLogger().warning(
                        "Recipe '" + current.recipeId() + "' was removed; vessel reset to mixing."
                );
                continue;
            }

            VesselState next = current;
            int transitionGuard = 0;
            while (next.phase() != VesselState.Phase.READY
                    && next.phase() != VesselState.Phase.MIXING
                    && next.readyAt() > 0L
                    && next.readyAt() <= now
                    && transitionGuard++ < 4) {
                next = FermentationTimeline.advance(
                        next,
                        recipe.secondaryFermentationSeconds(),
                        recipe.agingSeconds()
                );
            }
            if (next != current && !save(due.key(), next)) {
                retry(due, now);
            }
        }
    }

    public List<VesselState> snapshot() {
        return List.copyOf(vessels.values());
    }

    public boolean clear(Block block) {
        LocationKey key = LocationKey.of(block);
        VesselState existing = vessels.get(key);
        if (existing == null) return false;

        try {
            // Delete persistent state first. If SQLite fails, the drink is not bottled
            // and the in-memory barrel remains intact, preventing duplicate output.
            store.delete(key.worldId(), key.x(), key.y(), key.z());
            vessels.remove(key);
            return true;
        } catch (SQLException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not delete vessel " + key, exception);
            return false;
        }
    }

    public Optional<BrewRecipe> recipe(VesselState state) {
        return state.recipeId() == null ? Optional.empty() : recipes.get(state.recipeId());
    }

    private boolean save(LocationKey key, VesselState state) {
        try {
            store.save(state);
            vessels.put(key, state);
            enqueueIfScheduled(key, state);
            return true;
        } catch (SQLException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not persist vessel " + key, exception);
            return false;
        }
    }

    private void enqueueIfScheduled(LocationKey key, VesselState state) {
        if (state.phase() != VesselState.Phase.MIXING
                && state.phase() != VesselState.Phase.READY
                && state.readyAt() > 0L) {
            dueVessels.add(new DueVessel(key, state.phase(), state.readyAt(), state.readyAt()));
        }
    }

    private VesselState empty(LocationKey key) {
        return new VesselState(key.worldId(), key.x(), key.y(), key.z(), Map.of(),
                null, null, VesselState.Phase.MIXING, 0L, 0L, 1.0);
    }

    private void retry(DueVessel failed, long now) {
        dueVessels.add(new DueVessel(
                failed.key(),
                failed.phase(),
                failed.readyAt(),
                safeAdd(now, 5_000L)
        ));
    }

    private long scaleSeconds(long seconds, double multiplier) {
        double scaled = Math.max(1.0, seconds * multiplier);
        if (scaled >= Long.MAX_VALUE / 1_000.0) return Long.MAX_VALUE;
        return Math.max(1L, Math.round(scaled * 1_000.0));
    }

    private long safeAdd(long start, long durationMillis) {
        if (durationMillis > Long.MAX_VALUE - start) return Long.MAX_VALUE;
        return start + durationMillis;
    }

    public enum StartResult {
        STARTED, NO_INGREDIENTS, ALREADY_STARTED, NO_RECIPE, UNKNOWN_YEAST, WRONG_YEAST, SAVE_FAILED
    }

    public record LocationKey(UUID worldId, int x, int y, int z) {
        public static LocationKey of(Block block) {
            return new LocationKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }
    }

    private record DueVessel(
            LocationKey key,
            VesselState.Phase phase,
            long readyAt,
            long wakeAt
    ) {
    }
}
