package dev.horizon.brewery.item;

import dev.horizon.brewery.HorizonBrewery;
import dev.horizon.brewery.core.RecipeRegistry.BrewRecipe;
import dev.horizon.brewery.core.RecipeRegistry.YeastProfile;
import dev.horizon.brewery.core.VesselState;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class BreweryItems {
    private static final Pattern HEX_TAG = Pattern.compile("(?i)</?#([0-9a-f]{6})>");
    private static final String DEFAULT_GRADIENT_START = "#E8B58A";
    private static final String DEFAULT_GRADIENT_END = "#B8A7D9";

    private final HorizonBrewery plugin;
    private final NamespacedKey yeastKey;
    private final NamespacedKey brewKey;
    private final NamespacedKey qualityKey;

    public BreweryItems(HorizonBrewery plugin) {
        this.plugin = plugin;
        this.yeastKey = new NamespacedKey(plugin, "yeast_id");
        this.brewKey = new NamespacedKey(plugin, "brew_id");
        this.qualityKey = new NamespacedKey(plugin, "brew_quality");
    }

    public ItemStack yeast(YeastProfile yeast, int amount) {
        ItemStack item = new ItemStack(Material.PAPER, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.miniMessage().deserialize(yeast.displayName()));
        meta.lore(List.of(Component.text("HorizonBrewery • дрожжевая культура"),
                Component.text("ID: " + yeast.id())));
        meta.getPersistentDataContainer().set(yeastKey, PersistentDataType.STRING, yeast.id());
        item.setItemMeta(meta);
        return item;
    }

    public String yeastId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(yeastKey, PersistentDataType.STRING);
    }

    public ItemStack brew(BrewRecipe recipe, VesselState vessel) {
        ItemStack item = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) item.getItemMeta();

        String hex = recipe.color().substring(1);
        try {
            int rgb = Integer.parseInt(hex, 16);
            meta.setColor(Color.fromRGB(rgb));
        } catch (NumberFormatException ignored) {
            // Recipe color was already validated during config loading.
        }

        meta.displayName(plugin.miniMessage().deserialize(renderDrinkName(recipe.displayName(), vessel.quality())));
        if (recipe.customModelData() > 0) {
            // These legacy numbers are intentionally kept verbatim for existing resource packs.
            meta.setCustomModelData(recipe.customModelData());
        }

        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("Качество: " + String.format(Locale.US, "%.0f%%", vessel.quality() * 100.0)));
        lore.add(Component.text("Рецепт: " + recipe.id()));
        if (recipe.secondaryFermentationSeconds() > 0L) {
            lore.add(Component.text("Вторичное брожение: завершено"));
        }
        if (recipe.agingSeconds() > 0L) {
            lore.add(Component.text("Выдержка: завершена"));
        }

        meta.lore(lore);
        meta.getPersistentDataContainer().set(brewKey, PersistentDataType.STRING, recipe.id());
        meta.getPersistentDataContainer().set(qualityKey, PersistentDataType.DOUBLE, vessel.quality());
        item.setItemMeta(meta);
        return item;
    }

    private String renderDrinkName(String configuredName, double quality) {
        String name = configuredName == null || configuredName.isBlank() ? "Напиток" : configuredName;
        if (!plugin.getConfig().getBoolean("settings.drink-name-gradient.enabled", true)) {
            return name;
        }

        // A pipe-separated name may define low / normal / excellent quality labels.
        String[] qualityNames = name.split("[/|]", 3);
        if (qualityNames.length > 1) {
            double normalizedQuality = Math.max(0.0, Math.min(2.0, quality));
            int qualityIndex = normalizedQuality < 0.85 ? 0 : normalizedQuality < 1.15 ? 1 : qualityNames.length - 1;
            name = qualityNames[Math.min(qualityIndex, qualityNames.length - 1)].trim();
        }

        // Respect an explicitly configured MiniMessage gradient/rainbow.
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.contains("<gradient") || lower.contains("<rainbow")) {
            return name;
        }

        // Remove a legacy single-colour prefix so it does not override the new gradient.
        name = HEX_TAG.matcher(name).replaceAll("");

        String start = validHex(plugin.getConfig().getString(
                "settings.drink-name-gradient.start", DEFAULT_GRADIENT_START), DEFAULT_GRADIENT_START);
        String end = validHex(plugin.getConfig().getString(
                "settings.drink-name-gradient.end", DEFAULT_GRADIENT_END), DEFAULT_GRADIENT_END);

        return "<gradient:" + start + ":" + end + ">" + name + "</gradient>";
    }

    private String validHex(String value, String fallback) {
        if (value == null || !value.matches("#[0-9a-fA-F]{6}")) return fallback;
        return value;
    }

    public String brewId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(brewKey, PersistentDataType.STRING);
    }

    public double quality(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 1.0;
        Double quality = item.getItemMeta().getPersistentDataContainer().get(qualityKey, PersistentDataType.DOUBLE);
        return quality == null ? 1.0 : quality;
    }
}
