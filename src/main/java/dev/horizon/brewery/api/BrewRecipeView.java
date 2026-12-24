package dev.horizon.brewery.api;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record BrewRecipeView(
        String id,
        String displayName,
        Map<String, Integer> ingredients,
        Set<String> allowedYeasts,
        long fermentationSeconds,
        long secondaryFermentationSeconds,
        long agingSeconds,
        String color,
        int customModelData,
        List<String> effects
) { }
