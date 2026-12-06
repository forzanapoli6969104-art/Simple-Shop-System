package it.tuoserver.simpleshop;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

public class SimpleShop extends JavaPlugin implements Listener {

    private EconomyManager economyManager;
    private ShopManager shopManager;
    private RankClanManager rankClanManager;
    private KitDailyManager kitDailyManager;
    private AuctionManager auctionManager;
    private AdminSmpManager adminSmpManager;
    private ConfigMenuManager configMenuManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.economyManager = new EconomyManager(this);
        this.shopManager = new ShopManager(this, economyManager);
        this.rankClanManager = new RankClanManager(this, economyManager);
        this.kitDailyManager = new KitDailyManager(this, economyManager, rankClanManager);
        this.auctionManager = new AuctionManager(this, economyManager);
        this.adminSmpManager = new AdminSmpManager(this, economyManager, rankClanManager);
        this.configMenuManager = new ConfigMenuManager(this, economyManager, shopManager, adminSmpManager);

        this.rankClanManager.setAdminSmpManager(adminSmpManager);

        ShopCommands shopCommands = new ShopCommands(this, economyManager, shopManager, rankClanManager, kitDailyManager);
        getCommand("shop").setExecutor(shopCommands);
        getCommand("sell").setExecutor(shopCommands);
        getCommand("sell").setTabCompleter(shopCommands);
        getCommand("shopreload").setExecutor(shopCommands);
        getCommand("soldi").setExecutor(shopCommands);
        getCommand("paga").setExecutor(shopCommands);
        getCommand("paga").setTabCompleter(shopCommands);
        getCommand("eco").setExecutor(shopCommands);
        getCommand("eco").setTabCompleter(shopCommands);

        SmpCommands smpCommands = new SmpCommands(this, rankClanManager, kitDailyManager, auctionManager, adminSmpManager, configMenuManager);
        String[] smpCmdNames = {
                "setrank", "createrank", "prefix", "suffix",
                "clan", "cc", "kit", "daily", "ah", "admin",
                "stats", "rules", "info", "shopconfig", "spawn", "setspawn",
                "home", "sethome", "delhome", "tpa", "tpaccept", "tpdeny"
        };
        for (String cmd : smpCmdNames) {
            if (getCommand(cmd) != null) {
                getCommand(cmd).setExecutor(smpCommands);
                getCommand(cmd).setTabCompleter(smpCommands);
            }
        }

        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(shopManager, this);
        Bukkit.getPluginManager().registerEvents(rankClanManager, this);
        Bukkit.getPluginManager().registerEvents(kitDailyManager, this);
        Bukkit.getPluginManager().registerEvents(auctionManager, this);
        Bukkit.getPluginManager().registerEvents(adminSmpManager, this);
        Bukkit.getPluginManager().registerEvents(configMenuManager, this);

        Bukkit.getScheduler().runTaskTimer(this, new Runnable() {
            @Override
            public void run() {
                rankClanManager.updateAllPlayersVisuals();
            }
        }, 20L, 40L);

        getLogger().info("SimpleShop SMP Core 2.1 abilitato con successo!");
    }

    @Override
    public void onDisable() {
        if (economyManager != null) economyManager.save();
        if (rankClanManager != null) rankClanManager.saveAll();
        if (auctionManager != null) auctionManager.save();
        if (adminSmpManager != null) adminSmpManager.save();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!economyManager.hasAccount(player.getUniqueId())) {
            double startingBalance = getConfig().getDouble("soldi-iniziali", 100.0);
            economyManager.setBalance(player.getUniqueId(), startingBalance);
        }
        rankClanManager.ensurePlayerData(player);
        rankClanManager.updateAllPlayersVisuals();
    }
}
