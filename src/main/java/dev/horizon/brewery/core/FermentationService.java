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
        long duration = Math.max(1L, Math.round(recipe.fermentationSeconds() * 1000.0 / yeast.fermentationSpeed()));
        double quality = Math.max(0.1, Math.min(2.0, yeast.qualityMultiplier()));
        VesselState next = state.withPhase(recipe.id(), yeast.id(), VesselState.Phase.FERMENTING,
                now, now + duration, quality);
        return save(key, next) ? StartResult.STARTED : StartResult.SAVE_FAILED;
    }

    /**
     * Visits only persisted active vessels held in memory. It never scans worlds,
     * chunks or entities and never force-loads a chunk.
     */
    public void tick(long now) {
        for (Map.Entry<LocationKey, VesselState> entry : List.copyOf(vessels.entrySet())) {
            LocationKey key = entry.getKey();
            VesselState state = entry.getValue();
            if (state.phase() == VesselState.Phase.MIXING || state.phase() == VesselState.Phase.READY ||
                    state.readyAt() > now) continue;

            BrewRecipe recipe = recipes.get(state.recipeId()).orElse(null);
            if (recipe == null) {
                save(key, state.withPhase(null, null, VesselState.Phase.MIXING, 0L, 0L, 1.0));
                plugin.getLogger().warning("Recipe '" + state.recipeId() + "' was removed; vessel reset to mixing.");
                continue;
            }

            if (state.phase() == VesselState.Phase.FERMENTING && recipe.agingSeconds() > 0L) {
                long agingReadyAt = state.readyAt() + recipe.agingSeconds() * 1000L;
                if (agingReadyAt > now) {
                    save(key, state.withPhase(recipe.id(), state.yeastId(), VesselState.Phase.AGING,
                            state.startedAt(), agingReadyAt, state.quality()));
                    continue;
                }
            }

            save(key, state.withPhase(recipe.id(), state.yeastId(), VesselState.Phase.READY,
                    state.startedAt(), 0L, state.quality()));
        }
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
        STARTED, NO_INGREDIENTS, ALREADY_STARTED, NO_RECIPE, UNKNOWN_YEAST, WRONG_YEAST, SAVE_FAILED
    }

    public record LocationKey(UUID worldId, int x, int y, int z) {
        public static LocationKey of(Block block) {
            return new LocationKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }
    }
}
