# HorizonBrewery

**Standalone brewing plugin for Purpur 26.2.** CMI is not required. The core owns its recipe model, storage, items and fermentation state.

## Implemented in this branch

- Barrel and cauldron recipe mixing with exact ingredient matching.
- Full water cauldron checks and configurable heat-source blocks beneath cauldrons.
- Configurable yeast profiles with recipe restrictions, fermentation speed and quality multipliers.
- Live timed stages: optional cooking → fermentation → optional manual distillation → optional barrel aging → bottling.
- Manual distillation through a nearby brewing stand. Each distillation cycle consumes a fuel charge and an empty glass bottle; required progress is persisted.
- Early bottling during fermentation. Early drinks receive a lower quality multiplier and are marked in their lore.
- SQLite-persisted vessel state with an automatic migration adding distillation progress; wall-clock deadlines continue while the server is offline.
- Finished potion bottles with custom color, MiniMessage/hex/gradient display names, recipe ID, quality and intoxication stored in PDC.
- A protected 9-slot drink pouch. It only accepts drinks, persists its contents in the pouch item's PDC, and prevents hotbar swaps, offhand swaps, non-drink insertion and pouch movement while its GUI is open.
- Persistent intoxication with configured thresholds and gradual decay.
- Public API plus tagged drink creation for external integrations.
- GitHub Actions builds from the repository's Java sources; it does not depend on the truncated ZIP archive.

## Target

- Purpur 26.2
- Java 25
- Paper API 26.2 stable build line

## Build

~~~bash
gradle clean test shadowJar
~~~

The shaded plugin is generated at build/libs/HorizonBrewery-0.2.0-alpha.jar. SQLite JDBC is bundled; Paper/Purpur API is supplied by the server.

## Install

1. Build the JAR using the command above or download the artifact from the GitHub Actions workflow.
2. Put the JAR in plugins/.
3. Start the server once, then edit plugins/HorizonBrewery/config.yml and plugins/HorizonBrewery/recipes.yml.
4. Restart or run /hbrew reload.

CMI is optional and is not required for normal brewing. The plugin also runs without BreweryX or TheBrewingProject.

## BreweryRecipes 2.1.x integration

Stock BreweryRecipes 2.1.x selects only BreweryX or TheBrewingProject and throws an exception if neither provider is present. A softdepend declaration on HorizonBrewery cannot change that code path.

This repository contains:
- integrations/breweryrecipes/HorizonBrewingIntegration.kt — provider implementation using HorizonBrewery's public API.
- integrations/breweryrecipes/breweryrecipes-provider.patch — patch for BreweryRecipes' provider selection and compile dependency.
- integrations/breweryrecipes/README.md — build/install steps.

To use the integration, build HorizonBrewery first, add its JAR as a compile-only dependency in the BreweryRecipes source checkout, copy the provider file, apply the patch, and rebuild BreweryRecipes. This preserves the existing BreweryX and TheBrewingProject providers. The adapter has not yet been compiled as part of the BreweryRecipes upstream project; its build must be verified against the exact BreweryRecipes source version you use.

## Configuration

- plugins/HorizonBrewery/config.yml: yeast cultures, heat blocks, pouch title, intoxication thresholds and runtime settings.
- plugins/HorizonBrewery/recipes.yml: ingredients, compatible yeasts, process stages, cauldron/barrel types, display color, effects and intoxication.
- plugins/HorizonBrewery/vessels.db: SQLite vessel state.

Recipe display names accept MiniMessage including gradients, for example:

~~~yaml
display-name: "<gradient:#E8B58A:#B8A7D9>Напиток</gradient>"
color: "#D98A35"
~~~

The cauldron.heat-blocks list is checked directly below the cauldron. Cooking time and each later stage are configured per recipe.

## Commands

- /hbrew help
- /hbrew item yeast <id> [amount]
- /hbrew item pouch
- /hbrew recipes
- /hbrew status
- /hbrew reload

## Not yet a complete TheBrewingProject replacement

This is an incremental alpha. The current live flow supports cauldron/barrel ingredient mixing, heat-source validation, cooking, yeast fermentation, brewing-stand distillation, aging, early/normal bottling, a pouch, quality and intoxication. It does not yet reproduce every TheBrewingProject feature: the legacy TBP recipe catalogue/importer (including the advertised 60+ converted recipes), custom ingredient/recipe crafting framework, detailed temperature regulation, and all legacy side effects still require implementation and server-side validation. The uploaded source ZIP was truncated and could not supply those missing definitions. Existing code was extended on a feature branch; the original main branch remains untouched.
