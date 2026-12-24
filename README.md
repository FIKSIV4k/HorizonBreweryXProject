# HorizonBrewery

**Standalone brewing engine for Purpur 26.2.** The core does not depend on TheBrewingProject or BreweryX and does not compile against their APIs.

## Current foundation

- Barrel-based recipe mixing, yeast selection, fermentation, aging and bottling.
- SQLite-backed vessel state with wall-clock deadlines. Fermentation and aging progress continue while the server is offline.
- One scheduled service checks active records only. It does not scan players, chunks or nearby entities and never force-loads chunks.
- Recipe and yeast profiles are YAML-configurable.
- Yeast and finished drinks are identified with PersistentDataContainer tags, never by display name or lore.
- Read-only public service API for future integrations.
- SQLite JDBC is bundled; Purpur/Paper API is provided by the server.

## Target runtime

- Purpur 26.2
- Java 25
- Paper API 26.2 build line

## Build

```bash
mvn --batch-mode clean verify
```

The shaded plugin is generated under `target/`. GitHub Actions also builds the project and uploads the JAR as a workflow artifact.

## Compatibility

### TheBrewingProject

Not required. HorizonBrewery owns its recipe model, storage, vessel state and item metadata.

### BreweryRecipes

Stock BreweryRecipes 2.1.0 does not support a third-party brewing provider: its loader explicitly chooses BreweryX or TheBrewingProject and throws when neither is present. A real integration therefore requires a small provider addition to BreweryRecipes itself or a maintained compatible build. HorizonBrewery exposes a public API for that bridge; the core does not pretend that `softdepend` alone makes stock BreweryRecipes compatible.

Source reference: [BreweryRecipes provider selection](https://github.com/BreweryTeam/BreweryRecipes/blob/master/src/main/kotlin/dev/jsinco/recipes/BreweryRecipes.kt).

### CMI

CMI is optional. Its custom-item and custom-recipe hooks are being implemented as a separate adapter so the core remains loadable without CMI. The exact adapter must be verified against the installed CMI 9.8.x JAR before being called complete.

## Configuration

- `plugins/HorizonBrewery/config.yml`: yeast cultures and runtime settings.
- `plugins/HorizonBrewery/recipes.yml`: ingredient counts, yeast compatibility, fermentation/aging duration, drink color and effects.
- `plugins/HorizonBrewery/vessels.db`: persistent vessel state.

## Commands

- `/hbrew` — command help.
- `/hbrew item yeast <id> [amount]` — issue a configured yeast culture.
- `/hbrew reload` — reload YAML configuration.
- `/hbrew status` — active vessel count.

A barrel accepts recipe ingredients one item at a time. Add a configured yeast culture to begin fermentation. Use an empty glass bottle once the recipe reaches READY.

## Development status

This is an actively developed foundation, not a release candidate. The next stages are the CMI custom-recipe adapter, BreweryRecipes provider bridge, cauldron/mash workflow, distillation, temperature control, expanded item catalogue, and automated integration tests on a real Purpur 26.2 server. Do not treat the current snapshot as a finished replacement for TheBrewingProject yet.
