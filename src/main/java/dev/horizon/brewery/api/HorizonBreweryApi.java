package dev.horizon.brewery.api;

import java.util.Collection;
import java.util.Optional;

/**
 * Public read-only API for optional integrations.
 * The interface is registered through Bukkit's ServicesManager.
 */
public interface HorizonBreweryApi {
    Collection<BrewRecipeView> recipes();
    Optional<BrewRecipeView> recipe(String id);
}
