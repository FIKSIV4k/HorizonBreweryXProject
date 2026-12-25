# TheBrewingProject 3.5.3 — Horizon patch

This integration builds a **custom TheBrewingProject 3.5.3 JAR** from the original BreweryTeam source tag and applies the Horizon patch. It does not replace or rewrite the upstream repository.

Target runtime: Purpur/Paper 26.2. The upstream 3.5.3 build configuration explicitly lists 26.2 as a supported Paper version.

## What changes

- Puke items can be selected in `events.yml`. Defaults are `SOUL_SAND` and `MOSS_BLOCK`, chosen randomly for each spawned item.
- The puke spawn interval defaults to **2 ticks** instead of 1. At 20 TPS this cuts temporary item-entity spawns by about 50% while keeping the same event duration.
- Spigot's world item-despawn setting is cached once per puke event/world, instead of reading the configuration for every item.
- The expected statistics count is adjusted to the actual number of spawned items.
- Event-probability variables are compiled once per event-planning pass, not once for every possible event.
- Drunk-tooltip variables are compiled once per tooltip render, not once per tooltip entry.
- Example recipe names demonstrate MiniMessage gradients for weak/normal/excellent quality variants.
- Rotten flesh no longer changes Brewery alcohol or toxin modifiers. A runtime guard also ignores it when an older `modifiers.yml` still contains the legacy entry.
- Items with encrypted brew data that cannot be decrypted by the configured current or previous keys are skipped safely. The item is left untouched, a single warning is logged, and player inventory migration continues instead of throwing from `PlayerJoinEvent`.
- Cauldrons and distilleries retain subtle, low-frequency particle effects. No repeating ambience sounds are added; audio remains tied to discrete interactions and completed distillation batches.

## Gradient recipe names

TheBrewingProject 3.5.3 already parses `potion-attributes.name` with MiniMessage for both the finished drink and the recipe's display name. No new parser or item ID is needed.

A quality-aware name can use slash-separated variants; each variant can contain its own gradient:

~~~yaml
potion-attributes:
  name: "<gradient:#B8A7A8:#D8C6C8>Weak Berry Wine</gradient>/<gradient:#B77BC8:#E8A6C6>Berry Wine</gradient>/<gradient:#E8B58A:#FFF0B8>Reserve Berry Wine</gradient>"
~~~

The workflow runs `apply-gradient-recipes.py` to add gradient examples to bundled beer and wine recipe names. Recipe IDs, ingredients, steps, effects and CustomModelData values are not changed.

## Sound behavior

No continuous or timer-based ambience sounds are added. The distillery process sound is played once only after at least one brew is successfully transferred to the output inventory and its `BrewDistillEvent` is accepted; it is no longer played from the regular process timer. Other one-shot sounds remain tied to player actions such as adding an ingredient, extracting a cauldron brew, or accessing the distillery. The Horizon additions are visual-only particle effects.

## Puke settings

The first startup after installing the custom build adds these fields to `events.yml` under `puke`:

~~~yaml
puke:
  materials:
    - SOUL_SAND
    - MOSS_BLOCK
  spawn-interval-ticks: 2
~~~

You can add any valid block item to `materials`. Invalid or empty entries fall back to Soul Sand and Moss Block. Set `spawn-interval-ticks: 1` to restore the original 20-item-per-second animation; larger values reduce temporary item entities further.

## Build

1. Open the **Actions** tab in this repository.
2. Run **Build TheBrewingProject 3.5.3 (Horizon)** with `workflow_dispatch`.
3. The workflow applies the Java patch, then runs `apply-gradient-recipes.py` against the bundled beer and wine recipe files.
4. Download the `TheBrewingProject-Horizon-3.5.3` artifact from the completed run.
5. Back up your current JAR and plugin data folder, then replace only the JAR and restart the server.

The workflow checks out the official `BreweryTeam/TheBrewingProject` tag `v3.5.3`, applies `horizon-tbp-3.5.3.patch`, and runs:

~~~bash
./gradlew --no-daemon clean :bukkit-impl:shadowJar
~~~

No source or binary is modified in the upstream BreweryTeam repository.
