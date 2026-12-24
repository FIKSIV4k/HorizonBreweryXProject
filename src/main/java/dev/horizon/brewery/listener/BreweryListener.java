package dev.horizon.brewery.listener;

import dev.horizon.brewery.HorizonBrewery;
import dev.horizon.brewery.core.FermentationService;
import dev.horizon.brewery.core.RecipeRegistry.BrewRecipe;
import dev.horizon.brewery.core.VesselState;
import dev.horizon.brewery.item.BreweryItems;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Locale;
import java.util.Optional;

public final class BreweryListener implements Listener {
    private final HorizonBrewery plugin;
    private final BreweryItems items;

    public BreweryListener(HorizonBrewery plugin) {
        this.plugin = plugin;
        this.items = new BreweryItems(plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBarrelUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.BARREL) return;

        Player player = event.getPlayer();
        ItemStack hand = event.getItem();
        if (!player.hasPermission("horizonbrewery.use")) {
            plugin.message(player, "<red>У тебя нет доступа к бродильной бочке.");
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);
        if (hand == null || hand.getType().isAir()) {
            showStatus(player, block);
            return;
        }

        String yeastId = items.yeastId(hand);
        if (yeastId != null) {
            FermentationService.StartResult result = plugin.fermentation().start(block, yeastId);
            switch (result) {
                case STARTED -> {
                    takeOne(player);
                    plugin.message(player, "<green>Дрожжи добавлены. Первичное брожение началось.");
                }
                case NO_INGREDIENTS -> plugin.message(player, "<red>Сначала добавь ингредиенты в бочку.");
                case ALREADY_STARTED -> plugin.message(player, "<red>Эта бочка уже запущена.");
                case NO_RECIPE -> plugin.message(player, "<red>Состав не совпадает ни с одним рецептом.");
                case UNKNOWN_YEAST -> plugin.message(player, "<red>Неизвестная культура дрожжей.");
                case WRONG_YEAST -> plugin.message(player, "<red>Эти дрожжи не подходят для найденного рецепта.");
                case SAVE_FAILED -> plugin.message(player, "<red>Не удалось сохранить бочку. Ничего не было запущено.");
            }
            return;
        }

        if (hand.getType() == Material.GLASS_BOTTLE) {
            bottle(player, block);
            return;
        }

        if (plugin.fermentation().addIngredient(block, hand.getType())) {
            takeOne(player);
            VesselState state = plugin.fermentation().get(block);
            plugin.message(player, "<green>Добавлен ингредиент <white>" + hand.getType().name() +
                    "</white>. <gray>Состав: " + state.ingredients());
            return;
        }

        showStatus(player, block);
    }

    private void bottle(Player player, Block block) {
        VesselState state = plugin.fermentation().get(block);
        if (state == null || state.phase() != VesselState.Phase.READY) {
            showStatus(player, block);
            return;
        }

        Optional<BrewRecipe> recipe = plugin.fermentation().recipe(state);
        if (recipe.isEmpty()) {
            plugin.message(player, "<red>Рецепт больше не существует. Обратись к администратору.");
            return;
        }

        // Prepare the result first, then delete persistent state. If SQLite fails,
        // the player keeps their bottle and the ready vessel remains available.
        ItemStack drink = items.brew(recipe.get(), state);
        if (!plugin.fermentation().clear(block)) {
            plugin.message(player, "<red>Не удалось завершить розлив. Попробуй ещё раз.");
            return;
        }
        takeOne(player);
        var leftovers = player.getInventory().addItem(drink);
        leftovers.values().forEach(leftover -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
        plugin.message(player, "<green>Готово! Ты разлил: " + recipe.get().displayName());
    }

    private void showStatus(Player player, Block block) {
        VesselState state = plugin.fermentation().get(block);
        if (state == null || state.ingredients().isEmpty()) {
            plugin.message(player, "<gray>Пустая бочка. Добавляй ингредиенты по одному предмету.");
            return;
        }

        String phase = switch (state.phase()) {
            case MIXING -> "ожидает дрожжей";
            case FERMENTING -> "первичное брожение";
            case SECONDARY_FERMENTING -> "вторичное брожение";
            case AGING -> "выдержка";
            case READY -> "готово к розливу";
        };
        long seconds = state.readyAt() <= 0L
                ? 0L
                : Math.max(0L, (state.readyAt() - System.currentTimeMillis() + 999L) / 1_000L);
        plugin.message(player, "<#E8B58A>Состояние:</#E8B58A> <white>" + phase +
                "</white> <gray>• Осталось: " + seconds + " сек. • Состав: " + state.ingredients());
    }

    private void takeOne(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getAmount() <= 1) player.getInventory().setItemInMainHand(null);
        else item.setAmount(item.getAmount() - 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrink(PlayerItemConsumeEvent event) {
        String recipeId = items.brewId(event.getItem());
        if (recipeId == null) return;
        BrewRecipe recipe = plugin.recipes().get(recipeId).orElse(null);
        if (recipe == null) return;
        for (String effectSpec : recipe.effects()) {
            String[] parts = effectSpec.split(":");
            if (parts.length != 3) continue;
            try {
                PotionEffectType type = PotionEffectType.getByName(parts[0].toUpperCase(Locale.ROOT));
                int seconds = Integer.parseInt(parts[1]);
                int amplifier = Integer.parseInt(parts[2]);
                if (type != null && seconds > 0 && amplifier >= 0) {
                    event.getPlayer().addPotionEffect(new PotionEffect(type, seconds * 20, amplifier));
                }
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("Invalid effect in recipe " + recipeId + ": " + effectSpec);
            }
        }
    }
}
