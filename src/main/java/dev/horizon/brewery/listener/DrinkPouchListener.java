package dev.horizon.brewery.listener;

import dev.horizon.brewery.HorizonBrewery;
import dev.horizon.brewery.item.BreweryItems;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.block.Action;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class DrinkPouchListener implements Listener {
    private final HorizonBrewery plugin;
    private final BreweryItems items;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public DrinkPouchListener(HorizonBrewery plugin) {
        this.plugin = plugin;
        this.items = new BreweryItems(plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPouchUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack held = event.getItem();
        if (!items.isPouch(held)) return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!player.hasPermission("horizonbrewery.use")) {
            plugin.message(player, "<red>У тебя нет доступа к мешочку.");
            return;
        }
        if (sessions.containsKey(player.getUniqueId())) return;

        String title = plugin.getConfig().getString("pouch.title",
                "<gradient:#E8B58A:#B8A7D9>Мешочек для напитков</gradient>");
        PouchHolder holder = new PouchHolder(player.getUniqueId());
        Inventory inventory = Bukkit.createInventory(holder, 9, plugin.miniMessage().deserialize(title));
        holder.inventory = inventory;
        inventory.setContents(items.pouchContents(held));
        sessions.put(player.getUniqueId(), new Session(items.pouchId(held)));
        player.openInventory(inventory);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPouchClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof PouchHolder holder)) return;
        if (!(event.getWhoClicked() instanceof Player player) ||
                !holder.owner.equals(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }

        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();
        boolean topClick = event.getClickedInventory() == top;
        if (event.getClick() == ClickType.NUMBER_KEY ||
                event.getClick() == ClickType.SWAP_OFFHAND ||
                event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            event.setCancelled(true);
            return;
        }

        if (items.isPouch(current) || items.isPouch(cursor)) {
            event.setCancelled(true);
            return;
        }

        if (topClick && cursor != null && !cursor.getType().isAir() && !items.isDrink(cursor)) {
            event.setCancelled(true);
            plugin.message(player, "<red>В мешочке можно хранить только напитки.");
            return;
        }

        if (!topClick && event.isShiftClick() && current != null &&
                !current.getType().isAir() && !items.isDrink(current)) {
            event.setCancelled(true);
            plugin.message(player, "<red>В мешочек можно перемещать только напитки.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPouchDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof PouchHolder)) return;
        for (Map.Entry<Integer, ItemStack> entry : event.getNewItems().entrySet()) {
            if (entry.getKey() < top.getSize() && !items.isDrink(entry.getValue())) {
                event.setCancelled(true);
                if (event.getWhoClicked() instanceof Player player) {
                    plugin.message(player, "<red>В мешочке можно хранить только напитки.");
                }
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHotbarSwap(PlayerItemHeldEvent event) {
        if (sessions.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrop(PlayerDropItemEvent event) {
        if (sessions.containsKey(event.getPlayer().getUniqueId()) &&
                items.isPouch(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPouchClose(InventoryCloseEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof PouchHolder holder)) return;
        Session session = sessions.remove(holder.owner);
        if (session == null || !(event.getPlayer() instanceof Player player)) return;

        ItemStack pouch = findPouch(player, session.pouchId);
        if (pouch == null) {
            plugin.getLogger().warning("Drink pouch " + session.pouchId + " was not found on close for " +
                    player.getUniqueId() + "; pouch contents were not written to another item.");
            return;
        }
        items.setPouchContents(pouch, top.getContents());
    }

    private ItemStack findPouch(Player player, String id) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (items.isPouch(item) && id.equals(items.pouchId(item))) return item;
        }
        ItemStack offhand = player.getInventory().getItemInOffHand();
        return items.isPouch(offhand) && id.equals(items.pouchId(offhand)) ? offhand : null;
    }

    private record Session(String pouchId) { }

    private static final class PouchHolder implements InventoryHolder {
        private final UUID owner;
        private Inventory inventory;

        private PouchHolder(UUID owner) {
            this.owner = owner;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
