package it.tuoserver.simpleshop;

import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

public class SimpleShop extends JavaPlugin implements Listener {

    private EconomyManager economyManager;
    private ShopManager shopManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.economyManager = new EconomyManager(this);
        this.shopManager = new ShopManager(this, economyManager);

        ShopCommands commands = new ShopCommands(this, economyManager, shopManager);
        getCommand("shop").setExecutor(commands);
        getCommand("sell").setExecutor(commands);
        getCommand("sell").setTabCompleter(commands);
        getCommand("shopreload").setExecutor(commands);
        getCommand("soldi").setExecutor(commands);
        getCommand("paga").setExecutor(commands);
        getCommand("paga").setTabCompleter(commands);
        getCommand("eco").setExecutor(commands);
        getCommand("eco").setTabCompleter(commands);

        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(shopManager, this);

        getLogger().info("SimpleShop abilitato con successo! Catalogo 1.16.1 caricato.");
    }

    @Override
    public void onDisable() {
        if (economyManager != null) {
            economyManager.save();
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!economyManager.hasAccount(event.getPlayer().getUniqueId())) {
            double startingBalance = getConfig().getDouble("soldi-iniziali", 100.0);
            economyManager.setBalance(event.getPlayer().getUniqueId(), startingBalance);
        }
    }
}
