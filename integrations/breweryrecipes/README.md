# BreweryRecipes 2.1.x provider patch

This integration is a small maintained-source patch for BreweryRecipes. Stock BreweryRecipes 2.1.0 only selects BreweryX or TheBrewingProject in `loadGuiIntegration()`; adding `softdepend: [BreweryRecipes]` to HorizonBrewery cannot change that code path.

## Build and install

1. Build HorizonBrewery from this repository with `gradle clean test shadowJar`.
2. Copy `build/libs/HorizonBrewery-0.2.0-alpha.jar` into the BreweryRecipes source checkout as `libs/HorizonBrewery.jar`.
3. Copy `HorizonBrewingIntegration.kt` to `src/main/kotlin/dev/jsinco/recipes/integration/`.
4. Apply `breweryrecipes-provider.patch` from the BreweryRecipes checkout root. The patch adds a compile-only API dependency, declares HorizonBrewery as a soft dependency, and selects this provider before the existing BreweryX/TBP providers.
5. Build BreweryRecipes normally and install both jars. Do not install BreweryX or TheBrewingProject merely to satisfy the stock loader.

The provider maps HorizonBrewery recipes into BreweryRecipes' recipe-book model, including ingredient counts, fermentation duration, cooking, distillation, aging, gradient display names, and tagged drink previews. It uses the public Bukkit ServicesManager API and does not access CMI.

## Compatibility notes

- The stock BreweryRecipes binary is not patched by HorizonBrewery and will still reject a server with neither BreweryX nor TheBrewingProject.
- The patch preserves the existing BreweryX and TheBrewingProject branches.
- BreweryRecipes does not model yeast cultures or intoxication as native recipe steps. Those mechanics remain owned by HorizonBrewery; the adapter presents their recipe metadata and creates HorizonBrewery-tagged sample drinks.
