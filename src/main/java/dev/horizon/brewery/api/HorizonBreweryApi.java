package dev.horizon.brewery.api;

import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.Optional;

/**
 * Public API for optional integrations.
 * The interface is registered through Bukkit's ServicesManager.
 */
public interface HorizonBreweryApi {
    Collection<BrewRecipeView> recipes();
    Optional<BrewRecipeView> recipe(String id);

    /**
     * Creates a tagged HorizonBrewery drink for recipe-book previews and external integrations.
     * Quality is clamped by the implementation to the supported range.
     */
    Optional<ItemStack> createDrink(String recipeId, double quality);
}
