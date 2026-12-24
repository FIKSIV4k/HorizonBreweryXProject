# HorizonBrewery

**Standalone brewing plugin for Purpur 26.2.** CMI is not required. The core owns its recipe model, storage, items and fermentation state.

## Included in this branch

- Barrel-based exact recipe matching and one-at-a-time ingredient insertion.
- Configurable yeast profiles with recipe restrictions, fermentation speed and quality multipliers.
- SQLite-persisted vessels; fermentation and aging timers use wall-clock deadlines, so time continues while the server is offline.
- Finished potion bottles with custom color, MiniMessage/hex/gradient display names, recipe ID, quality and intoxication stored in PDC.
- A protected 9-slot drink pouch. It only accepts drinks, persists its contents in the pouch item's PDC, and prevents hotbar swaps, offhand swaps, non-drink insertion and pouch movement while its GUI is open.
- Persistent intoxication with configured thresholds and gradual decay.
- Public read-only API plus tagged drink creation for external integrations.
- GitHub Actions builds from the repository's Java sources (the old uploaded source ZIP is not used by CI).

## Target

- Purpur 26.2
- Java 25
- Paper API 26.2 stable build line

## Build

~~~bash
gradle clean test shadowJar
~~~

The shaded plugin is generated at "build/libs/HorizonBrewery-0.2.0-alpha.jar". SQLite JDBC is bundled; Paper/Purpur API is supplied by the server.

## Install

1. Build the JAR using the command above or download the artifact from the GitHub Actions workflow.
2. Put the JAR in "plugins/".
3. Start the server once, then edit "plugins/HorizonBrewery/config.yml" and "recipes.yml".
4. Restart or run "/hbrew reload".

CMI is optional and is not required for normal brewing. The plugin also runs without BreweryX or TheBrewingProject.

## BreweryRecipes 2.1.x integration

Stock BreweryRecipes 2.1.x selects only BreweryX or TheBrewingProject and throws an exception if neither provider is present. A "softdepend" declaration on HorizonBrewery cannot change that code path.

This repository contains:
- "integrations/breweryrecipes/HorizonBrewingIntegration.kt" — provider implementation using HorizonBrewery's public API.
- "integrations/breweryrecipes/breweryrecipes-provider.patch" — patch for BreweryRecipes' provider selection and compile dependency.
- "integrations/breweryrecipes/README.md" — build/install steps.

To use the integration, build HorizonBrewery first, add its JAR as a compile-only dependency in the BreweryRecipes source checkout, copy the provider file, apply the patch, and rebuild BreweryRecipes. This does not replace or remove BreweryRecipes' existing BreweryX or TheBrewingProject integrations.

## Configuration

- "plugins/HorizonBrewery/config.yml": yeast cultures, pouch title, intoxication thresholds and runtime settings.
- "plugins/HorizonBrewery/recipes.yml": ingredients, compatible yeasts, process metadata, display color, effects and intoxication.
- "plugins/HorizonBrewery/vessels.db": SQLite vessel state.

Recipe display names accept MiniMessage including gradients, for example:

~~~yaml
display-name: "<gradient:#E8B58A:#B8A7D9>Напиток</gradient>"
color: "#D98A35"
~~~

## Commands

- "/hbrew help"
- "/hbrew item yeast <id> [amount]"
- "/hbrew item pouch"
- "/hbrew recipes"
- "/hbrew status"
- "/hbrew reload"

## Current scope and remaining work

This branch is an incremental alpha, not yet a full replacement for TheBrewingProject. The implemented live process is barrel mixing → yeast fermentation → barrel aging → bottling. Recipe metadata and the BreweryRecipes bridge already expose cooking and distillation information, but the live cauldron/mash, temperature control and brewing-stand distillation interactions still need to be implemented and integration-tested in-game. No existing Brewery feature was intentionally deleted.
