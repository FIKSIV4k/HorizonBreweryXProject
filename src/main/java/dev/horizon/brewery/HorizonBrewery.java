package dev.horizon.brewery;

import dev.horizon.brewery.api.BrewRecipeView;
import dev.horizon.brewery.api.HorizonBreweryApi;
import dev.horizon.brewery.command.BreweryCommand;
import dev.horizon.brewery.core.BreweryStore;
import dev.horizon.brewery.core.FermentationService;
import dev.horizon.brewery.core.IntoxicationService;
import dev.horizon.brewery.core.RecipeRegistry;
import dev.horizon.brewery.listener.BreweryListener;
import dev.horizon.brewery.listener.DrinkPouchListener;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Collection;
import java.util.Optional;
import java.util.logging.Level;

public final class HorizonBrewery extends JavaPlugin implements HorizonBreweryApi {
    private BreweryStore store;
    private RecipeRegistry recipes;
    private FermentationService fermentation;
    private IntoxicationService intoxication;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResourceIfMissing("recipes.yml");

        try {
            recipes = new RecipeRegistry(this);
            recipes.reload();
            store = new BreweryStore(new File(getDataFolder(), "vessels.db"));
            store.open();
            fermentation = new FermentationService(this, recipes, store);
            fermentation.load(store.loadAll());
            intoxication = new IntoxicationService(this);

            Bukkit.getPluginManager().registerEvents(new DrinkPouchListener(this), this);
            Bukkit.getPluginManager().registerEvents(new BreweryListener(this), this);

            var command = getCommand("hbrew");
            if (command == null) {
                throw new IllegalStateException("Command 'hbrew' is missing from plugin.yml");
            }
            BreweryCommand executor = new BreweryCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);

            Bukkit.getServicesManager().register(HorizonBreweryApi.class, this, this, ServicePriority.Normal);
            long interval = Math.max(1L, getConfig().getLong("settings.vessel-tick-seconds", 1L)) * 20L;
            Bukkit.getScheduler().runTaskTimer(this,
                    () -> fermentation.tick(System.currentTimeMillis()), interval, interval);
            Bukkit.getScheduler().runTaskTimer(this, intoxication::tick, 20L, 20L);

            getLogger().info("HorizonBrewery enabled: " + recipes.size() + " recipes, " +
                    fermentation.activeVesselCount() + " persisted vessels loaded.");
            if (Bukkit.getPluginManager().isPluginEnabled("BreweryRecipes")) {
                getLogger().info("BreweryRecipes detected. Install the matching Horizon provider patch to use " +
                        "HorizonBrewery recipes in its recipe book.");
            }
        } catch (Exception exception) {
            getLogger().log(Level.SEVERE, "HorizonBrewery could not initialize safely.", exception);
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }

    private void saveResourceIfMissing(String name) {
        File target = new File(getDataFolder(), name);
        if (!target.exists()) saveResource(name, false);
    }

    @Override
    public void onDisable() {
        Bukkit.getServicesManager().unregister(HorizonBreweryApi.class, this);
        if (store != null) {
            try {
                store.close();
            } catch (Exception exception) {
                getLogger().log(Level.SEVERE, "Could not close the brewery database cleanly.", exception);
            }
        }
        getLogger().info("HorizonBrewery disabled.");
    }

    public void reloadBrewery() {
        reloadConfig();
        recipes.reload();
        fermentation.reloadRecipes();
    }

    public BreweryStore store() { return store; }
    public RecipeRegistry recipeRegistry() { return recipes; }
    public FermentationService fermentation() { return fermentation; }
    public IntoxicationService intoxication() { return intoxication; }

    public MiniMessage miniMessage() { return MiniMessage.miniMessage(); }

    public String prefix() {
        return getConfig().getString("settings.messages-prefix",
                "<gradient:#e8b58a:#b8a7d9>HorizonBrewery</gradient> <dark_gray>»</dark_gray> ");
    }

    public void message(org.bukkit.command.CommandSender sender, String message) {
        sender.sendMessage(miniMessage().deserialize(prefix() + message));
    }

    @Override
    public Collection<BrewRecipeView> recipes() { return recipes.views(); }

    @Override
    public Optional<BrewRecipeView> recipe(String id) { return recipes.view(id); }

    @Override
    public Optional<org.bukkit.inventory.ItemStack> createDrink(String recipeId, double quality) {
        return recipes.get(recipeId).map(recipe -> {
            double safeQuality = Double.isFinite(quality) ? Math.max(0.1, Math.min(2.0, quality)) : 1.0;
            var state = new dev.horizon.brewery.core.VesselState(
                    java.util.UUID.randomUUID(), 0, 0, 0, recipe.ingredients(),
                    recipe.id(), null, dev.horizon.brewery.core.VesselState.Phase.READY,
                    System.currentTimeMillis(), 0L, safeQuality
            );
            return new dev.horizon.brewery.item.BreweryItems(this).brew(recipe, state);
        });
    }
}
