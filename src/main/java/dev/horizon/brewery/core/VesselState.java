package dev.horizon.brewery.core;

import java.util.Map;
import java.util.UUID;

public record VesselState(
        UUID worldId,
        int x,
        int y,
        int z,
        Map<String, Integer> ingredients,
        String recipeId,
        String yeastId,
        Phase phase,
        long startedAt,
        long readyAt,
        double quality
) {
    public VesselState {
        ingredients = Map.copyOf(ingredients);
    }

    public enum Phase {
        MIXING,
        FERMENTING,
        SECONDARY_FERMENTING,
        AGING,
        READY
    }

    public VesselState withIngredients(Map<String, Integer> value) {
        return new VesselState(worldId, x, y, z, value, recipeId, yeastId,
                Phase.MIXING, 0L, 0L, quality);
    }

    public VesselState withPhase(String recipe, String yeast, Phase next, long started, long ready, double score) {
        return new VesselState(worldId, x, y, z, ingredients, recipe, yeast, next, started, ready, score);
    }
}
