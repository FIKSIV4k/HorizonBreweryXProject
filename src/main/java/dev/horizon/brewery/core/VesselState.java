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
        double quality,
        int distillationProgress
) {
    public VesselState {
        ingredients = Map.copyOf(ingredients);
        if (distillationProgress < 0) distillationProgress = 0;
        if (!Double.isFinite(quality)) quality = 1.0;
    }

    /** Backwards-compatible constructor for callers that do not track distillation yet. */
    public VesselState(UUID worldId, int x, int y, int z, Map<String, Integer> ingredients,
                       String recipeId, String yeastId, Phase phase, long startedAt,
                       long readyAt, double quality) {
        this(worldId, x, y, z, ingredients, recipeId, yeastId, phase,
                startedAt, readyAt, quality, 0);
    }

    public enum Phase {
        MIXING,
        COOKING,
        FERMENTING,
        DISTILLING,
        AGING,
        READY
    }

    public VesselState withIngredients(Map<String, Integer> value) {
        return new VesselState(worldId, x, y, z, value, recipeId, yeastId,
                Phase.MIXING, 0L, 0L, quality, 0);
    }

    public VesselState withPhase(String recipe, String yeast, Phase next,
                                 long started, long ready, double score) {
        int progress = next == Phase.MIXING ? 0 : distillationProgress;
        return new VesselState(worldId, x, y, z, ingredients, recipe, yeast,
                next, started, ready, score, progress);
    }

    public VesselState withDistillationProgress(int value) {
        return new VesselState(worldId, x, y, z, ingredients, recipeId, yeastId,
                phase, startedAt, readyAt, quality, value);
    }

    public VesselState withQuality(double value) {
        return new VesselState(worldId, x, y, z, ingredients, recipeId, yeastId,
                phase, startedAt, readyAt, value, distillationProgress);
    }
}
