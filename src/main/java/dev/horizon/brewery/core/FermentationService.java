package dev.horizon.brewery.core;

import dev.horizon.brewery.HorizonBrewery;
import dev.horizon.brewery.core.RecipeRegistry.BrewRecipe;
import dev.horizon.brewery.core.RecipeRegistry.YeastProfile;
import org.bukkit.Material;
import org.bukkit.block.Block;

import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class FermentationService {
    private static final double DISTILLATION_RADIUS_SQUARED = 8.0 * 8.0;

    private final HorizonBrewery plugin;
    private final RecipeRegistry recipes;
    private final BreweryStore store;
    private final Map<LocationKey, VesselState> vessels = new ConcurrentHashMap<>();
    private final int maxIngredients;

    public FermentationService(HorizonBrewery plugin, RecipeRegistry recipes, BreweryStore store) {
        this.plugin = plugin;
        this.recipes = recipes;
        this.store = store;
        this.maxIngredients = Math.max(1, plugin.getConfig().getInt("settings.max-ingredients-per-vessel", 64));
    }

    public void load(Collection<VesselState> loaded) {
        for (VesselState state : loaded) {
            vessels.put(new LocationKey(state.worldId(), state.x(), state.y(), state.z()), state);
        }
    }

    public int activeVesselCount() { return vessels.size(); }

    public void reloadRecipes() {
        // Existing vessels retain their saved recipe IDs and wall-clock deadlines.
    }

    public VesselState get(Block block) { return vessels.get(LocationKey.of(block)); }

    public boolean addIngredient(Block block, Material material) {
        if (!recipes.isIngredient(material)) return false;
        LocationKey key = LocationKey.of(block);
        VesselState state = vessels.getOrDefault(key, empty(key));
        if (state.phase() != VesselState.Phase.MIXING) return false;

        Map<String, Integer> ingredients = new TreeMap<>(state.ingredients());
        int current = ingredients.getOrDefault(material.name(), 0);
        int total = ingredients.values().stream().mapToInt(Integer::intValue).sum();
        if (total >= maxIngredients || current >= maxIngredients) return false;
        ingredients.put(material.name(), current + 1);
        if (!recipes.canStillMatch(ingredients)) return false;
        return save(key, state.withIngredients(ingredients));
    }

    /**
     * Starts the recipe from a barrel. The null cauldron type keeps the legacy
     * barrel workflow working; cauldron interactions pass their actual type.
     */
    public StartResult start(Block block, String yeastId) {
        return start(block, yeastId, null);
    }

    public StartResult start(Block block, String yeastId, String cauldronType) {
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
        if (cauldronType != null && !recipe.cauldronType().equalsIgnoreCase(cauldronType)) {
            return StartResult.WRONG_CAULDRON;
        }

        long now = System.currentTimeMillis();
        double quality = Math.max(0.1, Math.min(2.0, yeast.qualityMultiplier()));
        VesselState.Phase firstPhase = recipe.cookingSeconds() > 0L
                ? VesselState.Phase.COOKING : VesselState.Phase.FERMENTING;
        long duration = firstPhase == VesselState.Phase.COOKING
                ? recipe.cookingSeconds() * 1000L
                : fermentationDuration(recipe, yeast);
        VesselState next = state.withPhase(recipe.id(), yeast.id(), firstPhase,
                now, now + Math.max(1L, duration), quality);
        return save(key, next) ? StartResult.STARTED : StartResult.SAVE_FAILED;
    }

    /**
     * Advances only already-loaded vessel records near the clicked brewing stand.
     * No world/chunk scan is performed and no unloaded chunk is force-loaded.
     */
    public boolean hasDistillationTarget(Block brewingStand) {
        LocationKey stand = LocationKey.of(brewingStand);
        return vessels.entrySet().stream().anyMatch(entry ->
                entry.getKey().worldId().equals(stand.worldId()) &&
                entry.getValue().phase() == VesselState.Phase.DISTILLING &&
                entry.getKey().distanceSquared(stand) <= DISTILLATION_RADIUS_SQUARED
        );
    }

    public DistillationResult distill(Block brewingStand) {
        LocationKey stand = LocationKey.of(brewingStand);
        Map.Entry<LocationKey, VesselState> nearest = null;
        double nearestDistance = Double.MAX_VALUE;

        for (Map.Entry<LocationKey, VesselState> entry : vessels.entrySet()) {
            LocationKey key = entry.getKey();
            VesselState state = entry.getValue();
            if (!key.worldId().equals(stand.worldId()) || state.phase() != VesselState.Phase.DISTILLING) continue;
            double distance = key.distanceSquared(stand);
            if (distance <= DISTILLATION_RADIUS_SQUARED && distance < nearestDistance) {
                nearest = entry;
                nearestDistance = distance;
            }
        }

        if (nearest == null) return DistillationResult.none();
        LocationKey key = nearest.getKey();
        VesselState state = nearest.getValue();
        BrewRecipe recipe = recipes.get(state.recipeId()).orElse(null);
        if (recipe == null) return DistillationResult.none();

        int required = Math.max(1, recipe.distillationRuns());
        int progress = Math.min(required, state.distillationProgress() + 1);
        VesselState next = state.withDistillationProgress(progress);
        boolean finished = progress >= required;

        if (finished) {
            long now = System.currentTimeMillis();
            if (recipe.agingSeconds() > 0L) {
                next = next.withPhase(recipe.id(), state.yeastId(), VesselState.Phase.AGING,
                        state.startedAt(), now + recipe.agingSeconds() * 1000L, state.quality());
            } else {
                next = next.withPhase(recipe.id(), state.yeastId(), VesselState.Phase.READY,
                        state.startedAt(), 0L, state.quality());
            }
        }

        if (!save(key, next)) return new DistillationResult(false, false, state.distillationProgress(), required, recipe.id());
        return new DistillationResult(true, finished, progress, required, recipe.id());
    }

    /**
     * Processes stage deadlines using wall-clock time, so cooking, fermentation
     * and aging continue while the server is offline. Distillation is manual.
     */
    public void tick(long now) {
        for (Map.Entry<LocationKey, VesselState> entry : List.copyOf(vessels.entrySet())) {
            LocationKey key = entry.getKey();
            VesselState state = entry.getValue();

            // A small bounded loop lets a server that was offline advance through
            // multiple timed stages without waiting for another scheduler cycle.
            for (int step = 0; step < 4; step++) {
                if (state.phase() == VesselState.Phase.MIXING ||
                        state.phase() == VesselState.Phase.DISTILLING ||
                        state.phase() == VesselState.Phase.READY ||
                        state.readyAt() > now) break;

                BrewRecipe recipe = recipes.get(state.recipeId()).orElse(null);
                if (recipe == null) {
                    VesselState reset = state.withPhase(null, null, VesselState.Phase.MIXING, 0L, 0L, 1.0);
                    save(key, reset);
                    plugin.getLogger().warning("Recipe '" + state.recipeId() + "' was removed; vessel reset to mixing.");
                    break;
                }

                if (state.phase() == VesselState.Phase.COOKING) {
                    YeastProfile yeast = recipes.yeast(state.yeastId()).orElse(null);
                    if (yeast == null) {
                        save(key, state.withPhase(null, null, VesselState.Phase.MIXING, 0L, 0L, 1.0));
                        plugin.getLogger().warning("Yeast '" + state.yeastId() + "' was removed; vessel reset to mixing.");
                        break;
                    }
                    long fermentationStartsAt = state.readyAt();
                    long fermentationEndsAt = fermentationStartsAt + fermentationDuration(recipe, yeast);
                    state = state.withPhase(recipe.id(), yeast.id(), VesselState.Phase.FERMENTING,
                            fermentationStartsAt, fermentationEndsAt, state.quality());
                    if (!save(key, state)) break;
                    continue;
                }

                if (state.phase() == VesselState.Phase.FERMENTING) {
                    if (recipe.distillationRuns() > 0) {
                        state = state.withDistillationProgress(0)
                                .withPhase(recipe.id(), state.yeastId(), VesselState.Phase.DISTILLING,
                                        state.startedAt(), 0L, state.quality());
                        save(key, state);
                        break;
                    }
                    if (recipe.agingSeconds() > 0L) {
                        long agingEndsAt = state.readyAt() + recipe.agingSeconds() * 1000L;
                        state = state.withPhase(recipe.id(), state.yeastId(), VesselState.Phase.AGING,
                                state.startedAt(), agingEndsAt, state.quality());
                        if (!save(key, state)) break;
                        continue;
                    }
                    state = state.withPhase(recipe.id(), state.yeastId(), VesselState.Phase.READY,
                            state.startedAt(), 0L, state.quality());
                    save(key, state);
                    break;
                }

                if (state.phase() == VesselState.Phase.AGING) {
                    state = state.withPhase(recipe.id(), state.yeastId(), VesselState.Phase.READY,
                            state.startedAt(), 0L, state.quality());
                    save(key, state);
                    break;
                }
            }
        }
    }

    private long fermentationDuration(BrewRecipe recipe, YeastProfile yeast) {
        return Math.max(1L, Math.round(recipe.fermentationSeconds() * 1000.0 / yeast.fermentationSpeed()));
    }

    public List<VesselState> snapshot() { return List.copyOf(vessels.values()); }

    public boolean clear(Block block) {
        LocationKey key = LocationKey.of(block);
        VesselState removed = vessels.remove(key);
        if (removed == null) return false;
        try {
            store.delete(key.worldId(), key.x(), key.y(), key.z());
            return true;
        } catch (SQLException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not delete vessel " + key, exception);
            vessels.put(key, removed);
            return false;
        }
    }

    public Optional<BrewRecipe> recipe(VesselState state) {
        return state.recipeId() == null ? Optional.empty() : recipes.get(state.recipeId());
    }

    public boolean canBottleEarly(VesselState state) {
        if (state == null || state.phase() != VesselState.Phase.FERMENTING) return false;
        return recipe(state).map(recipe -> recipe.distillationRuns() == 0).orElse(false);
    }

    public VesselState earlyBottleQuality(VesselState state, long now) {
        long total = Math.max(1L, state.readyAt() - state.startedAt());
        double progress = Math.max(0.05, Math.min(1.0, (double) (now - state.startedAt()) / total));
        double underproofMultiplier = 0.25 + 0.75 * progress;
        return state.withQuality(Math.max(0.1, Math.min(2.0, state.quality() * underproofMultiplier)));
    }

    private boolean save(LocationKey key, VesselState state) {
        try {
            store.save(state);
            vessels.put(key, state);
            return true;
        } catch (SQLException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not persist vessel " + key, exception);
            return false;
        }
    }

    private VesselState empty(LocationKey key) {
        return new VesselState(key.worldId(), key.x(), key.y(), key.z(), Map.of(), null, null,
                VesselState.Phase.MIXING, 0L, 0L, 1.0);
    }

    public enum StartResult {
        STARTED, NO_INGREDIENTS, ALREADY_STARTED, NO_RECIPE, UNKNOWN_YEAST, WRONG_YEAST,
        WRONG_CAULDRON, SAVE_FAILED
    }

    public record DistillationResult(boolean advanced, boolean finished, int progress, int required, String recipeId) {
        private static DistillationResult none() {
            return new DistillationResult(false, false, 0, 0, null);
        }
    }

    public record LocationKey(UUID worldId, int x, int y, int z) {
        public static LocationKey of(Block block) {
            return new LocationKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }

        public double distanceSquared(LocationKey other) {
            double dx = (x + 0.5) - (other.x + 0.5);
            double dy = (y + 0.5) - (other.y + 0.5);
            double dz = (z + 0.5) - (other.z + 0.5);
            return dx * dx + dy * dy + dz * dz;
        }
    }
}
