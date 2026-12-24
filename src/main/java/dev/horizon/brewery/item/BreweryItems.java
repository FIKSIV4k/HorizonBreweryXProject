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

public final class BreweryItems {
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
        } catch (NumberFormatException ignored) { }
        meta.displayName(plugin.miniMessage().deserialize(recipe.displayName()));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("Качество: " + String.format(java.util.Locale.US, "%.0f%%", vessel.quality() * 100.0)));
        lore.add(Component.text("Рецепт: " + recipe.id()));
        if (recipe.agingSeconds() > 0L) lore.add(Component.text("Выдержка: завершена"));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(brewKey, PersistentDataType.STRING, recipe.id());
        meta.getPersistentDataContainer().set(qualityKey, PersistentDataType.DOUBLE, vessel.quality());
        item.setItemMeta(meta);
        return item;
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
