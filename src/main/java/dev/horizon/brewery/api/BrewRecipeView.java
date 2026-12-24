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
        long agingSeconds,
        String color,
        List<String> effects
) { }
