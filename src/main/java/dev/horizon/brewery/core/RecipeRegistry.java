package dev.horizon.brewery.core;

import dev.horizon.brewery.HorizonBrewery;
import dev.horizon.brewery.api.BrewRecipeView;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;

public final class RecipeRegistry {
    private final HorizonBrewery plugin;
    private final Map<String, BrewRecipe> recipes = new LinkedHashMap<>();
    private final Map<String, YeastProfile> yeasts = new LinkedHashMap<>();

    public RecipeRegistry(HorizonBrewery plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        Map<String, BrewRecipe> loadedRecipes = new LinkedHashMap<>();
        Map<String, YeastProfile> loadedYeasts = new LinkedHashMap<>();
        File file = new File(plugin.getDataFolder(), "recipes.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("recipes");

        if (root != null) {
            for (String id : root.getKeys(false)) {
                ConfigurationSection section = root.getConfigurationSection(id);
                if (section == null) continue;
                try {
                    Map<String, Integer> ingredients = new TreeMap<>();
                    ConfigurationSection ingredientSection = section.getConfigurationSection("ingredients");
                    if (ingredientSection == null || ingredientSection.getKeys(false).isEmpty()) continue;
                    for (String materialName : ingredientSection.getKeys(false)) {
                        Material material = Material.valueOf(materialName.toUpperCase(Locale.ROOT));
                        int amount = ingredientSection.getInt(materialName, 0);
                        if (!material.isItem() || amount < 1 || amount > 64) {
                            throw new IllegalArgumentException("Invalid ingredient " + materialName + "=" + amount);
                        }
                        ingredients.put(material.name(), amount);
                    }

                    String color = section.getString("color", "#FFFFFF");
                    if (!color.matches("#[0-9a-fA-F]{6}")) color = "#FFFFFF";

                    BrewRecipe recipe = new BrewRecipe(
                            id.toLowerCase(Locale.ROOT),
                            section.getString("display-name", id),
                            Map.copyOf(ingredients),
                            Set.copyOf(section.getStringList("allowed-yeasts").stream()
                                    .map(s -> s.toLowerCase(Locale.ROOT)).toList()),
                            Math.max(1L, section.getLong("fermentation-seconds", 60L)),
                            Math.max(0L, section.getLong("cooking-seconds", 0L)),
                            Math.max(0, Math.min(20, section.getInt("distillation-runs", 0))),
                            Math.max(0L, section.getLong("aging-seconds", 0L)),
                            section.getString("cauldron-type", "WATER").toUpperCase(Locale.ROOT),
                            section.getString("barrel-type", "OAK").toUpperCase(Locale.ROOT),
                            color,
                            Math.max(0.0, section.getDouble("intoxication", 0.0)),
                            List.copyOf(section.getStringList("effects"))
                    );
                    loadedRecipes.put(recipe.id(), recipe);
                } catch (Exception exception) {
                    plugin.getLogger().warning("Skipped invalid recipe '" + id + "': " + exception.getMessage());
                }
            }
        }

        ConfigurationSection yeastRoot = plugin.getConfig().getConfigurationSection("yeasts");
        if (yeastRoot != null) {
            for (String id : yeastRoot.getKeys(false)) {
                ConfigurationSection section = yeastRoot.getConfigurationSection(id);
                if (section == null) continue;
                try {
                    YeastProfile yeast = new YeastProfile(
                            id.toLowerCase(Locale.ROOT),
                            section.getString("display-name", id),
                            Math.max(0.1, section.getDouble("quality-multiplier", 1.0)),
                            Math.max(0.1, section.getDouble("fermentation-speed", 1.0)),
                            Set.copyOf(section.getStringList("recipes").stream()
                                    .map(s -> s.toLowerCase(Locale.ROOT)).toList())
                    );
                    loadedYeasts.put(yeast.id(), yeast);
                } catch (Exception exception) {
                    plugin.getLogger().warning("Skipped invalid yeast '" + id + "': " + exception.getMessage());
                }
            }
        }

        recipes.clear();
        recipes.putAll(loadedRecipes);
        yeasts.clear();
        yeasts.putAll(loadedYeasts);

        if (recipes.isEmpty()) plugin.getLogger().warning("No valid recipes loaded. Check recipes.yml.");
    }

    public int size() { return recipes.size(); }

    public Optional<BrewRecipe> get(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(recipes.get(id.toLowerCase(Locale.ROOT)));
    }

    public Optional<YeastProfile> yeast(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(yeasts.get(id.toLowerCase(Locale.ROOT)));
    }

    public boolean isIngredient(Material material) {
        return recipes.values().stream().anyMatch(recipe -> recipe.ingredients().containsKey(material.name()));
    }

    public boolean canStillMatch(Map<String, Integer> partial) {
        return recipes.values().stream().anyMatch(recipe -> RecipeMatcher.canStillMatch(partial, recipe.ingredients()));
    }

    public Optional<BrewRecipe> match(Map<String, Integer> exact) {
        return recipes.values().stream()
                .filter(recipe -> RecipeMatcher.exactMatch(exact, recipe.ingredients()))
                .findFirst();
    }

    public Collection<BrewRecipe> all() { return List.copyOf(recipes.values()); }

    public Collection<BrewRecipeView> views() {
        return recipes.values().stream().map(BrewRecipe::view).toList();
    }

    public Optional<BrewRecipeView> view(String id) { return get(id).map(BrewRecipe::view); }

    public record BrewRecipe(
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
    ) {
        public BrewRecipeView view() {
            return new BrewRecipeView(id, displayName, ingredients, allowedYeasts,
                    fermentationSeconds, cookingSeconds, distillationRuns, agingSeconds,
                    cauldronType, barrelType, color, intoxication, effects);
        }
    }

    public record YeastProfile(
            String id,
            String displayName,
            double qualityMultiplier,
            double fermentationSpeed,
            Set<String> recipes
    ) {
        public boolean allows(String recipeId) { return recipes.isEmpty() || recipes.contains(recipeId); }
    }
}
