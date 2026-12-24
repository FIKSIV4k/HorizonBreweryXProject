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
    private final Set<String> ingredientMaterials = new HashSet<>();
    private final Map<String, Integer> legacyModelIds = new HashMap<>();

    public RecipeRegistry(HorizonBrewery plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        recipes.clear();
        yeasts.clear();
        ingredientMaterials.clear();
        loadLegacyModelIds();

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

                    String recipeId = id.toLowerCase(Locale.ROOT);
                    String color = section.getString("color", "#FFFFFF");
                    if (!color.matches("#[0-9a-fA-F]{6}")) color = "#FFFFFF";

                    int customModelData = section.getInt(
                            "custom-model-data",
                            legacyModelIds.getOrDefault(recipeId, 0)
                    );
                    if (customModelData < 0) {
                        throw new IllegalArgumentException("custom-model-data must be zero or a positive integer");
                    }

                    BrewRecipe recipe = new BrewRecipe(
                            recipeId,
                            section.getString("display-name", id),
                            Map.copyOf(ingredients),
                            Set.copyOf(section.getStringList("allowed-yeasts").stream()
                                    .map(s -> s.toLowerCase(Locale.ROOT)).toList()),
                            Math.max(1L, section.getLong("fermentation-seconds", 60L)),
                            Math.max(0L, section.getLong("secondary-fermentation-seconds", 0L)),
                            Math.max(0L, section.getLong("aging-seconds", 0L)),
                            color,
                            customModelData,
                            List.copyOf(section.getStringList("effects"))
                    );
                    recipes.put(recipe.id(), recipe);
                    ingredientMaterials.addAll(ingredients.keySet());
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
                yeasts.put(id.toLowerCase(Locale.ROOT), new YeastProfile(
                        id.toLowerCase(Locale.ROOT),
                        section.getString("display-name", id),
                        Math.max(0.1, section.getDouble("quality-multiplier", 1.0)),
                        Math.max(0.1, section.getDouble("fermentation-speed", 1.0)),
                        Set.copyOf(section.getStringList("recipes").stream()
                                .map(s -> s.toLowerCase(Locale.ROOT)).toList())
                ));
            }
        }

        if (recipes.isEmpty()) {
            plugin.getLogger().warning("No valid recipes loaded. Check recipes.yml.");
        }
    }

    private void loadLegacyModelIds() {
        File file = new File(plugin.getDataFolder(), "legacy-item-ids.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection modelIds = yaml.getConfigurationSection("model-data");
        if (modelIds == null) return;

        for (String recipeId : modelIds.getKeys(false)) {
            int value = modelIds.getInt(recipeId, 0);
            if (value > 0) {
                legacyModelIds.put(recipeId.toLowerCase(Locale.ROOT), value);
            }
        }
    }

    public int size() {
        return recipes.size();
    }

    public Optional<BrewRecipe> get(String id) {
        if (id == null) return Optional.empty();
        return Optional.ofNullable(recipes.get(id.toLowerCase(Locale.ROOT)));
    }

    public Optional<YeastProfile> yeast(String id) {
        if (id == null) return Optional.empty();
        return Optional.ofNullable(yeasts.get(id.toLowerCase(Locale.ROOT)));
    }

    public boolean isIngredient(Material material) {
        return material != null && ingredientMaterials.contains(material.name());
    }

    public boolean canStillMatch(Map<String, Integer> partial) {
        return recipes.values().stream().anyMatch(recipe ->
                RecipeMatcher.canStillMatch(partial, recipe.ingredients()));
    }

    public Optional<BrewRecipe> match(Map<String, Integer> exact) {
        return recipes.values().stream()
                .filter(recipe -> RecipeMatcher.exactMatch(exact, recipe.ingredients()))
                .findFirst();
    }

    public Collection<BrewRecipe> all() {
        return List.copyOf(recipes.values());
    }

    public Collection<BrewRecipeView> views() {
        return recipes.values().stream().map(BrewRecipe::view).toList();
    }

    public Optional<BrewRecipeView> view(String id) {
        return get(id).map(BrewRecipe::view);
    }

    public record BrewRecipe(
            String id,
            String displayName,
            Map<String, Integer> ingredients,
            Set<String> allowedYeasts,
            long fermentationSeconds,
            long secondaryFermentationSeconds,
            long agingSeconds,
            String color,
            int customModelData,
            List<String> effects
    ) {
        public BrewRecipeView view() {
            return new BrewRecipeView(id, displayName, ingredients, allowedYeasts,
                    fermentationSeconds, secondaryFermentationSeconds, agingSeconds,
                    color, customModelData, effects);
        }
    }

    public record YeastProfile(
            String id,
            String displayName,
            double qualityMultiplier,
            double fermentationSpeed,
            Set<String> recipes
    ) {
        public boolean allows(String recipeId) {
            return recipes.isEmpty() || recipes.contains(recipeId);
        }
    }
}
