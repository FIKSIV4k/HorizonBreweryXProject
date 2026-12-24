package dev.horizon.brewery.command;

import dev.horizon.brewery.HorizonBrewery;
import dev.horizon.brewery.core.RecipeRegistry.YeastProfile;
import dev.horizon.brewery.item.BreweryItems;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;

public final class BreweryCommand implements CommandExecutor, TabCompleter {
    private final HorizonBrewery plugin;
    private final BreweryItems items;

    public BreweryCommand(HorizonBrewery plugin) {
        this.plugin = plugin;
        this.items = new BreweryItems(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            help(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "help" -> help(sender);
            case "reload" -> {
                if (!sender.hasPermission("horizonbrewery.admin")) {
                    plugin.message(sender, "<red>Недостаточно прав.");
                    return true;
                }
                try {
                    plugin.reloadBrewery();
                    plugin.message(sender, "<green>Конфигурации перезагружены.");
                } catch (Exception exception) {
                    plugin.getLogger().severe("Reload failed: " + exception.getMessage());
                    plugin.message(sender, "<red>Не удалось перезагрузить конфигурацию. Подробности в консоли.");
                }
            }
            case "status" -> plugin.message(sender, "<gray>Активных ёмкостей: <white>" +
                    plugin.fermentation().activeVesselCount());
            case "item" -> giveItem(sender, args);
            case "recipes" -> {
                plugin.message(sender, "<gradient:#E8B58A:#B8A7D9>Рецептов загружено: " +
                        plugin.recipeRegistry().size() + "</gradient>");
                plugin.recipeRegistry().all().forEach(recipe ->
                        plugin.message(sender, "<gray>• " + recipe.displayName() + " <dark_gray>(" +
                                recipe.id() + ")</dark_gray>"));
            }
            default -> {
                plugin.message(sender, "<red>Неизвестная подкоманда. Используй /hbrew help.");
            }
        }
        return true;
    }

    private void giveItem(CommandSender sender, String[] args) {
        if (!sender.hasPermission("horizonbrewery.admin")) {
            plugin.message(sender, "<red>Недостаточно прав.");
            return;
        }
        if (!(sender instanceof Player player)) {
            plugin.message(sender, "<red>Эту команду нужно выполнить от игрока.");
            return;
        }
        if (args.length < 2) {
            plugin.message(sender, "<red>Использование: /hbrew item yeast|pouch ...");
            return;
        }

        String type = args[1].toLowerCase(Locale.ROOT);
        ItemStack output;
        int amount = parseAmount(args, type.equals("pouch") ? 2 : 3);
        if (amount < 1) {
            plugin.message(sender, "<red>Количество должно быть числом от 1 до 64.");
            return;
        }

        if (type.equals("pouch")) {
            output = items.pouch();
            output.setAmount(1);
        } else if (type.equals("yeast")) {
            if (args.length < 3) {
                plugin.message(sender, "<red>Использование: /hbrew item yeast <id> [amount]");
                return;
            }
            YeastProfile yeast = plugin.recipeRegistry().yeast(args[2]).orElse(null);
            if (yeast == null) {
                plugin.message(sender, "<red>Неизвестные дрожжи. Проверь config.yml.");
                return;
            }
            output = items.yeast(yeast, amount);
        } else {
            plugin.message(sender, "<red>Неизвестный предмет. Доступно: yeast, pouch.");
            return;
        }

        var leftovers = player.getInventory().addItem(output);
        leftovers.values().forEach(item ->
                player.getWorld().dropItemNaturally(player.getLocation(), item));
        plugin.message(sender, "<green>Предмет выдан.");
    }

    private int parseAmount(String[] args, int index) {
        if (args.length <= index) return 1;
        try {
            return Math.max(1, Math.min(64, Integer.parseInt(args[index])));
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private void help(CommandSender sender) {
        plugin.message(sender, "<white>/hbrew item yeast <id> [amount]</white> <dark_gray>— выдать дрожжи");
        plugin.message(sender, "<white>/hbrew item pouch</white> <dark_gray>— выдать мешочек");
        plugin.message(sender, "<white>/hbrew recipes</white> <dark_gray>— список рецептов");
        plugin.message(sender, "<white>/hbrew status</white> <dark_gray>— активные ёмкости");
        plugin.message(sender, "<white>/hbrew reload</white> <dark_gray>— перезагрузить настройки");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return filter(List.of("help", "reload", "item", "recipes", "status"), args[0]);
        if (args.length == 2 && args[0].equalsIgnoreCase("item")) {
            return filter(List.of("yeast", "pouch"), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("item") && args[1].equalsIgnoreCase("yeast")) {
            return filter(plugin.recipeRegistry().all().stream()
                    .flatMap(recipe -> recipe.allowedYeasts().stream()).distinct().toList(), args[2]);
        }
        return List.of();
    }

    private List<String> filter(List<String> values, String prefix) {
        return values.stream().filter(value ->
                value.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))).toList();
    }
}
