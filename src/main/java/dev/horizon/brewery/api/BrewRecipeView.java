package dev.horizon.brewery.api;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable recipe metadata exposed to addons such as BreweryRecipes.
 * Time values are expressed in seconds; material keys use Bukkit names.
 */
public record BrewRecipeView(
        String id,
        String displayName,
        Map<String, Integer> ingredients,
        Set<String> allowedYeasts,
        long fermentationSeconds,
        long cookingSeconds,
        int distillationRuns,
        long agingSeconds,
        String cauldronType,
        String barrelType,
        String color,
        double intoxication,
        List<String> effects
) { }
