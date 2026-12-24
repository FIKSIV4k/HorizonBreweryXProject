package dev.horizon.brewery.listener;

import dev.horizon.brewery.HorizonBrewery;
import dev.horizon.brewery.core.FermentationService;
import dev.horizon.brewery.core.RecipeRegistry.BrewRecipe;
import dev.horizon.brewery.core.VesselState;
import dev.horizon.brewery.item.BreweryItems;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.data.Levelled;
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
    public void onVesselUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null) return;

        if (block.getType() == Material.BREWING_STAND) {
            handleDistillation(event, block);
            return;
        }

        String cauldronType = cauldronType(block.getType());
        boolean barrel = block.getType() == Material.BARREL;
        if (!barrel && cauldronType == null) return;

        Player player = event.getPlayer();
        if (!player.hasPermission("horizonbrewery.use")) {
            event.setCancelled(true);
            plugin.message(player, "<red>У тебя нет доступа к пивоварению.");
            return;
        }

        event.setCancelled(true);
        ItemStack hand = event.getItem();
        if (hand == null || hand.getType().isAir()) {
            showStatus(player, block);
            return;
        }

        String yeastId = items.yeastId(hand);
        if (yeastId != null) {
            if (cauldronType != null && !cauldronReady(block, cauldronType, player)) return;
            FermentationService.StartResult result = plugin.fermentation().start(block, yeastId, cauldronType);
            switch (result) {
                case STARTED -> {
                    takeOne(player);
                    VesselState state = plugin.fermentation().get(block);
                    String stage = state != null && state.phase() == VesselState.Phase.COOKING
                            ? "Начался нагрев сусла." : "Началось брожение.";
                    plugin.message(player, "<green>Дрожжи добавлены. " + stage);
                }
                case NO_INGREDIENTS -> plugin.message(player, "<red>Сначала добавь ингредиенты.");
                case ALREADY_STARTED -> plugin.message(player, "<red>Эта ёмкость уже запущена.");
                case NO_RECIPE -> plugin.message(player, "<red>Состав не совпадает ни с одним рецептом.");
                case UNKNOWN_YEAST -> plugin.message(player, "<red>Неизвестная культура дрожжей.");
                case WRONG_YEAST -> plugin.message(player, "<red>Эти дрожжи не подходят для найденного рецепта.");
                case WRONG_CAULDRON -> plugin.message(player, "<red>Для этого рецепта нужен другой тип котла.");
                case SAVE_FAILED -> plugin.message(player, "<red>Не удалось сохранить ёмкость. Ничего не запущено.");
            }
            return;
        }

        if (hand.getType() == Material.GLASS_BOTTLE) {
            bottle(player, block);
            return;
        }

        if (cauldronType != null && !cauldronReady(block, cauldronType, player)) return;
        if (plugin.fermentation().addIngredient(block, hand.getType())) {
            consumeIngredient(player, hand.getType());
            VesselState state = plugin.fermentation().get(block);
            plugin.message(player, "<green>Добавлен ингредиент <white>" + hand.getType().name() +
                    "</white>. <gray>Состав: " + (state == null ? "-" : state.ingredients()));
            return;
        }

        showStatus(player, block);
    }

    private void handleDistillation(PlayerInteractEvent event, Block standBlock) {
        ItemStack hand = event.getItem();
        if (hand == null || hand.getType() != Material.GLASS_BOTTLE) return;
        Player player = event.getPlayer();
        if (!player.hasPermission("horizonbrewery.use")) {
            event.setCancelled(true);
            plugin.message(player, "<red>У тебя нет доступа к перегонке.");
            return;
        }
        if (!plugin.fermentation().hasDistillationTarget(standBlock)) return;

        event.setCancelled(true);
        BrewingStand stand = (BrewingStand) standBlock.getState();
        if (stand.getFuelLevel() <= 0) {
            plugin.message(player, "<red>В перегонном аппарате нет топлива. Добавь огненный порошок.");
            return;
        }

        // Progress changes only after confirming that fuel and a glass bottle are available.
        FermentationService.DistillationResult result = plugin.fermentation().distill(standBlock);
        if (!result.advanced()) {
            plugin.message(player, "<red>Не удалось сохранить этап перегонки. Предметы и топливо не потрачены.");
            return;
        }
        stand.setFuelLevel(stand.getFuelLevel() - 1);
        stand.update(true, false);
        takeOne(player);
        if (result.finished()) {
            plugin.message(player, "<gradient:#E8B58A:#B8A7D9>Перегонка завершена!</gradient> " +
                    "<gray>(" + result.required() + "/" + result.required() + "). Теперь напиток выдерживается или готов.");
        } else {
            plugin.message(player, "<gray>Перегонка: <#E8B58A>" + result.progress() + "/" +
                    result.required() + "</#E8B58A> <dark_gray>• " + result.recipeId() + "</dark_gray>");
        }
    }

    private boolean cauldronReady(Block block, String type, Player player) {
        if (!plugin.getConfig().getBoolean("cauldron.enabled", true)) {
            plugin.message(player, "<red>Работа с котлами отключена в конфигурации.");
            return false;
        }
        if ("WATER".equals(type)) {
            if (!(block.getBlockData() instanceof Levelled levelled) ||
                    levelled.getLevel() < levelled.getMaximumLevel()) {
                plugin.message(player, "<red>Наполни водяной котёл до краёв.");
                return false;
            }
        }
        if (!plugin.getConfig().getBoolean("cauldron.require-heat", true)) return true;

        Block below = block.getRelative(0, -1, 0);
        boolean heated = plugin.getConfig().getStringList("cauldron.heat-blocks").stream()
                .map(Material::matchMaterial)
                .anyMatch(material -> material != null && below.getType() == material);
        if (!heated) {
            plugin.message(player, "<red>Под котлом должен быть источник нагрева.");
            return false;
        }
        return true;
    }

    private String cauldronType(Material material) {
        return switch (material) {
            case WATER_CAULDRON -> "WATER";
            case LAVA_CAULDRON -> "LAVA";
            case POWDER_SNOW_CAULDRON -> "SNOW";
            default -> null;
        };
    }

    private void bottle(Player player, Block block) {
        VesselState state = plugin.fermentation().get(block);
        boolean early = plugin.fermentation().canBottleEarly(state);
        if (state == null || (state.phase() != VesselState.Phase.READY && !early)) {
            showStatus(player, block);
            return;
        }

        Optional<BrewRecipe> recipe = plugin.fermentation().recipe(state);
        if (recipe.isEmpty()) {
            plugin.message(player, "<red>Рецепт больше не существует. Обратись к администратору.");
            return;
        }

        VesselState drinkState = early
                ? plugin.fermentation().earlyBottleQuality(state, System.currentTimeMillis())
                : state;
        ItemStack drink = items.brew(recipe.get(), drinkState);

        // Delete the persisted vessel first, preventing duplicated brews if storage fails.
        if (!plugin.fermentation().clear(block)) {
            plugin.message(player, "<red>Не удалось сохранить розлив. Бутылка не была использована.");
            return;
        }

        takeOne(player);
        var leftovers = player.getInventory().addItem(drink);
        leftovers.values().forEach(leftover ->
                player.getWorld().dropItemNaturally(player.getLocation(), leftover));
        if (early) {
            plugin.message(player, "<yellow>Ты разлил напиток раньше времени. Крепость и качество снижены:</yellow> " +
                    recipe.get().displayName());
        } else {
            plugin.message(player, "<green>Готово! Ты разлил: " + recipe.get().displayName());
        }
    }

    private void showStatus(Player player, Block block) {
        VesselState state = plugin.fermentation().get(block);
        if (state == null || state.ingredients().isEmpty()) {
            plugin.message(player, "<gray>Пустая ёмкость. Добавляй ингредиенты по одному предмету.");
            return;
        }

        String phase = switch (state.phase()) {
            case MIXING -> "ожидает дрожжей";
            case COOKING -> "нагрев сусла";
            case FERMENTING -> "брожение";
            case DISTILLING -> "перегонка (" + state.distillationProgress() + "/" +
                    plugin.fermentation().recipe(state).map(BrewRecipe::distillationRuns).orElse(0) + ")";
            case AGING -> "выдержка";
            case READY -> "готово к розливу";
        };
        long seconds = Math.max(0L, (state.readyAt() - System.currentTimeMillis()) / 1000L);
        String remaining = state.phase() == VesselState.Phase.DISTILLING ? "ожидает перегонного аппарата"
                : seconds + " сек.";
        plugin.message(player, "<#E8B58A>Состояние:</#E8B58A> <white>" + phase +
                "</white> <gray>• Осталось: " + remaining + " • Состав: " + state.ingredients());
    }

    private void consumeIngredient(Player player, Material material) {
        takeOne(player);
        Material container = switch (material) {
            case HONEY_BOTTLE, POTION -> Material.GLASS_BOTTLE;
            case WATER_BUCKET, LAVA_BUCKET, MILK_BUCKET, POWDER_SNOW_BUCKET -> Material.BUCKET;
            default -> null;
        };
        if (container != null) {
            ItemStack returned = new ItemStack(container);
            var leftovers = player.getInventory().addItem(returned);
            leftovers.values().forEach(item ->
                    player.getWorld().dropItemNaturally(player.getLocation(), item));
        }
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
        BrewRecipe recipe = plugin.recipeRegistry().get(recipeId).orElse(null);
        if (recipe == null) return;

        if (!event.getPlayer().hasPermission("horizonbrewery.override.effects")) {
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
        plugin.intoxication().add(event.getPlayer(), items.intoxication(event.getItem()));
    }
}
