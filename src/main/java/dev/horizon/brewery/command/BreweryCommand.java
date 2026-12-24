package dev.horizon.brewery.command;

import dev.horizon.brewery.HorizonBrewery;
import dev.horizon.brewery.core.RecipeRegistry.YeastProfile;
import dev.horizon.brewery.item.BreweryItems;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.ArrayList;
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
            plugin.message(sender, "<white>/hbrew reload</white> <dark_gray>— перезагрузить конфиги");
            plugin.message(sender, "<white>/hbrew item yeast <id> [количество]</white> <dark_gray>— выдать дрожжи");
            plugin.message(sender, "<white>/hbrew status</white> <dark_gray>— показать число активных бочек");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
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
                return true;
            }
            case "status" -> {
                plugin.message(sender, "<gray>Загружено активных бочек: <white>" +
                        plugin.fermentation().activeVesselCount());
                return true;
            }
            case "item" -> {
                if (!sender.hasPermission("horizonbrewery.admin")) {
                    plugin.message(sender, "<red>Недостаточно прав.");
                    return true;
                }
                if (args.length < 3 || !args[1].equalsIgnoreCase("yeast")) {
                    plugin.message(sender, "<red>Использование: /hbrew item yeast <id> [amount]");
                    return true;
                }
                YeastProfile yeast = plugin.recipes().yeast(args[2]).orElse(null);
                if (yeast == null) {
                    plugin.message(sender, "<red>Неизвестные дрожжи. Проверь config.yml.");
                    return true;
                }
                int amount = 1;
                if (args.length >= 4) {
                    try {
                        amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
                    } catch (NumberFormatException exception) {
                        plugin.message(sender, "<red>Количество должно быть числом от 1 до 64.");
                        return true;
                    }
                }
                if (!(sender instanceof Player player)) {
                    plugin.message(sender, "<red>Эту команду нужно выполнить от игрока.");
                    return true;
                }
                var leftovers = player.getInventory().addItem(items.yeast(yeast, amount));
                leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
                plugin.message(sender, "<green>Выдана культура: " + yeast.displayName());
                return true;
            }
            default -> {
                plugin.message(sender, "<red>Неизвестная подкоманда. Используй /hbrew.");
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return filter(List.of("reload", "item", "status"), args[0]);
        if (args.length == 2 && args[0].equalsIgnoreCase("item")) return filter(List.of("yeast"), args[1]);
        if (args.length == 3 && args[0].equalsIgnoreCase("item") && args[1].equalsIgnoreCase("yeast")) {
            return filter(plugin.recipes().all().stream().flatMap(r -> r.allowedYeasts().stream()).distinct().toList(), args[2]);
        }
        return List.of();
    }

    private List<String> filter(List<String> values, String prefix) {
        return values.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))).toList();
    }
}
