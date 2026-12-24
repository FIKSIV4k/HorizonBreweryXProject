package dev.horizon.brewery.core;

import dev.horizon.brewery.HorizonBrewery;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.logging.Level;

/**
 * Persistent intoxication meter. Only online players are visited; no world or
 * entity scans are performed.
 */
public final class IntoxicationService {
    private final HorizonBrewery plugin;
    private final NamespacedKey key;

    public IntoxicationService(HorizonBrewery plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "intoxication");
    }

    public double value(Player player) {
        Double value = player.getPersistentDataContainer().get(key, PersistentDataType.DOUBLE);
        return value == null ? 0.0 : Math.max(0.0, Math.min(100.0, value));
    }

    public void add(Player player, double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0) return;
        double next = Math.min(100.0, value(player) + amount);
        player.getPersistentDataContainer().set(key, PersistentDataType.DOUBLE, next);
        plugin.message(player, "<gray>Опьянение: <gradient:#E8B58A:#D77B46>" +
                String.format(java.util.Locale.US, "%.0f%%", next) + "</gradient>");
        applyThresholdEffects(player, next);
    }

    public void tick() {
        double decayPerMinute = Math.max(0.0,
                plugin.getConfig().getDouble("settings.intoxication-decay-per-minute", 3.0));
        double decay = decayPerMinute / 60.0; // scheduler invokes this once per second

        for (Player player : Bukkit.getOnlinePlayers()) {
            double current = value(player);
            if (current <= 0.0) continue;
            double next = Math.max(0.0, current - decay);
            if (next == 0.0) player.getPersistentDataContainer().remove(key);
            else player.getPersistentDataContainer().set(key, PersistentDataType.DOUBLE, next);
            applyThresholdEffects(player, next);
        }
    }

    private void applyThresholdEffects(Player player, double value) {
        double nauseaAt = plugin.getConfig().getDouble("settings.intoxication-effects.tipsy", 25.0);
        double slowAt = plugin.getConfig().getDouble("settings.intoxication-effects.drunk", 55.0);
        double severeAt = plugin.getConfig().getDouble("settings.intoxication-effects.wasted", 85.0);

        if (value >= nauseaAt) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 40, 0, true, false, false));
        }
        if (value >= slowAt) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0, true, false, false));
        }
        if (value >= severeAt) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40, 0, true, false, false));
        }
    }
}
