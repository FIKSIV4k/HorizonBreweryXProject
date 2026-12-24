package dev.horizon.brewery.item;

import dev.horizon.brewery.HorizonBrewery;
import dev.horizon.brewery.core.RecipeRegistry.BrewRecipe;
import dev.horizon.brewery.core.RecipeRegistry.YeastProfile;
import dev.horizon.brewery.core.VesselState;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class BreweryItems {
    private final HorizonBrewery plugin;
    private final NamespacedKey yeastKey;
    private final NamespacedKey brewKey;
    private final NamespacedKey qualityKey;
    private final NamespacedKey intoxicationKey;
    private final NamespacedKey pouchKey;
    private final NamespacedKey pouchIdKey;
    private final NamespacedKey pouchDataKey;

    public BreweryItems(HorizonBrewery plugin) {
        this.plugin = plugin;
        this.yeastKey = new NamespacedKey(plugin, "yeast_id");
        this.brewKey = new NamespacedKey(plugin, "brew_id");
        this.qualityKey = new NamespacedKey(plugin, "brew_quality");
        this.intoxicationKey = new NamespacedKey(plugin, "brew_intoxication");
        this.pouchKey = new NamespacedKey(plugin, "drink_pouch");
        this.pouchIdKey = new NamespacedKey(plugin, "drink_pouch_id");
        this.pouchDataKey = new NamespacedKey(plugin, "drink_pouch_data");
    }

    public ItemStack yeast(YeastProfile yeast, int amount) {
        ItemStack item = new ItemStack(Material.PAPER, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.miniMessage().deserialize(yeast.displayName()));
        meta.lore(List.of(
                plugin.miniMessage().deserialize("<gray>HorizonBrewery • дрожжевая культура</gray>"),
                plugin.miniMessage().deserialize("<dark_gray>ID: " + yeast.id() + "</dark_gray>"),
                plugin.miniMessage().deserialize("<gray>Качество: <white>" +
                        String.format(java.util.Locale.US, "%.2f", yeast.qualityMultiplier()) +
                        "</white> • Скорость: <white>" +
                        String.format(java.util.Locale.US, "%.2f", yeast.fermentationSpeed()) + "</white></gray>")
        ));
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
        try {
            int rgb = Integer.parseInt(recipe.color().substring(1), 16);
            meta.setColor(Color.fromRGB(rgb));
        } catch (RuntimeException ignored) {
            meta.setColor(Color.fromRGB(255, 255, 255));
        }

        double quality = Math.max(0.0, vessel.quality());
        String grade = quality >= 1.15 ? "<gradient:#E8B58A:#FFF0B8>Превосходное</gradient>"
                : quality >= 0.95 ? "<gradient:#A8D8A0:#E8F5C8>Хорошее</gradient>"
                : "<gradient:#B8A7A8:#D8C6C8>Обычное</gradient>";

        meta.displayName(plugin.miniMessage().deserialize(recipe.displayName()));
        List<Component> lore = new ArrayList<>();
        lore.add(plugin.miniMessage().deserialize("<gray>Качество: " + grade + " <dark_gray>(" +
                String.format(java.util.Locale.US, "%.0f%%", quality * 100.0) + ")</dark_gray></gray>"));
        lore.add(plugin.miniMessage().deserialize("<gray>Рецепт: <white>" + recipe.id() + "</white></gray>"));
        if (recipe.agingSeconds() > 0L) {
            lore.add(plugin.miniMessage().deserialize("<gray>Выдержка: <#E8B58A>завершена</#E8B58A></gray>"));
        }
        if (recipe.distillationRuns() > 0) {
            lore.add(plugin.miniMessage().deserialize("<gray>Перегонка: <white>" +
                    recipe.distillationRuns() + " раз.</white></gray>"));
        }
        lore.add(plugin.miniMessage().deserialize("<dark_gray>HorizonBrewery</dark_gray>"));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(brewKey, PersistentDataType.STRING, recipe.id());
        meta.getPersistentDataContainer().set(qualityKey, PersistentDataType.DOUBLE, quality);
        meta.getPersistentDataContainer().set(intoxicationKey, PersistentDataType.DOUBLE, recipe.intoxication());
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack pouch() {
        ItemStack item = new ItemStack(Material.BUNDLE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.miniMessage().deserialize(
                plugin.getConfig().getString("pouch.title", "<gradient:#E8B58A:#B8A7D9>Мешочек для напитков</gradient>")
        ));
        meta.lore(List.of(
                plugin.miniMessage().deserialize("<gray>Правый клик — открыть</gray>"),
                plugin.miniMessage().deserialize("<dark_gray>Вмещает до 9 напитков</dark_gray>")
        ));
        meta.setMaxStackSize(1);
        var pdc = meta.getPersistentDataContainer();
        pdc.set(pouchKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(pouchIdKey, PersistentDataType.STRING, UUID.randomUUID().toString());
        pdc.set(pouchDataKey, PersistentDataType.STRING, "");
        item.setItemMeta(meta);
        return item;
    }

    public boolean isPouch(ItemStack item) {
        return item != null && item.hasItemMeta() &&
                item.getItemMeta().getPersistentDataContainer().has(pouchKey, PersistentDataType.BYTE);
    }

    public String pouchId(ItemStack item) {
        if (!isPouch(item)) return null;
        return item.getItemMeta().getPersistentDataContainer().get(pouchIdKey, PersistentDataType.STRING);
    }

    public ItemStack[] pouchContents(ItemStack pouch) {
        ItemStack[] contents = new ItemStack[9];
        if (!isPouch(pouch)) return contents;
        String serialized = pouch.getItemMeta().getPersistentDataContainer()
                .get(pouchDataKey, PersistentDataType.STRING);
        if (serialized == null || serialized.isBlank()) return contents;

        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(serialized);
            for (int slot = 0; slot < contents.length; slot++) {
                ItemStack stack = yaml.getItemStack("slot-" + slot);
                contents[slot] = isDrink(stack) ? stack : null;
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("A drink pouch contained invalid saved data; it was left empty: " +
                    exception.getMessage());
        }
        return contents;
    }

    public void setPouchContents(ItemStack pouch, ItemStack[] contents) {
        if (!isPouch(pouch)) return;
        YamlConfiguration yaml = new YamlConfiguration();
        for (int slot = 0; slot < Math.min(9, contents.length); slot++) {
            ItemStack stack = contents[slot];
            if (isDrink(stack)) yaml.set("slot-" + slot, stack);
        }
        ItemMeta meta = pouch.getItemMeta();
        meta.getPersistentDataContainer().set(pouchDataKey, PersistentDataType.STRING, yaml.saveToString());
        pouch.setItemMeta(meta);
    }

    public boolean isDrink(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        if (brewId(item) != null) return true;
        return switch (item.getType()) {
            case POTION, SPLASH_POTION, LINGERING_POTION, HONEY_BOTTLE, MILK_BUCKET -> true;
            default -> false;
        };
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

    public double intoxication(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0.0;
        Double value = item.getItemMeta().getPersistentDataContainer().get(intoxicationKey, PersistentDataType.DOUBLE);
        return value == null ? 0.0 : value;
    }
}
