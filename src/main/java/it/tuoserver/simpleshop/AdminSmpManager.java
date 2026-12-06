package it.tuoserver.simpleshop;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class AdminSmpManager implements Listener {

    private final SimpleShop plugin;
    private final EconomyManager economy;
    private final RankClanManager rankClanManager;

    private final File locationsFile;
    private FileConfiguration locationsConfig;
    private final Map<UUID, UUID> tpaRequests = new HashMap<>();

    public AdminSmpManager(SimpleShop plugin, EconomyManager economy, RankClanManager rankClanManager) {
        this.plugin = plugin;
        this.economy = economy;
        this.rankClanManager = rankClanManager;
        this.locationsFile = new File(plugin.getDataFolder(), "locations.yml");
        if (!locationsFile.exists()) {
            try {
                locationsFile.getParentFile().mkdirs();
                locationsFile.createNewFile();
            } catch (IOException ignored) {}
        }
        this.locationsConfig = YamlConfiguration.loadConfiguration(locationsFile);
    }

    public void save() {
        try {
            locationsConfig.save(locationsFile);
        } catch (IOException ignored) {}
    }

    public boolean isOwner(Player player) {
        List<String> owners = plugin.getConfig().getStringList("owners");
        for (String name : owners) {
            if (player.getName().equalsIgnoreCase(name.trim())) {
                return true;
            }
        }
        String singleOwner = plugin.getConfig().getString("owner", "");
        if (!singleOwner.isEmpty()) {
            for (String name : singleOwner.split(",")) {
                if (player.getName().equalsIgnoreCase(name.trim())) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean hasAdminFeaturePermission(Player player, String featureKey) {
        if (isOwner(player)) return true;
        return player.isOp() && plugin.getConfig().getBoolean("admin-panel.permessi-op." + featureKey, false);
    }

    // ==================== ADMIN GUI ====================

    public void openAdminMain(Player player) {
        if (!player.isOp() && !isOwner(player)) {
            player.sendMessage(color("&cSolo gli operatori (OP) possono aprire il Pannello Admin."));
            return;
        }

        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.ADMIN_MAIN, 0, null), 27, color("&4&lPannello Admin SMP"));
        ItemStack filler = makeIcon(Material.BLACK_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 27; i++) gui.setItem(i, filler);

        boolean canPlayers = hasAdminFeaturePermission(player, "gestisci-giocatori");
        boolean canWorld = hasAdminFeaturePermission(player, "gestisci-mondo");
        boolean canReload = hasAdminFeaturePermission(player, "ricarica-plugin");

        gui.setItem(10, makeIcon(Material.PLAYER_HEAD, color("&e&lGestione Giocatori"), Arrays.asList(
                color("&7Cura, teletrasporta, dai soldi o banna giocatori"),
                "",
                canPlayers ? color("&aAbilitato - Click per aprire") : color("&cDisabilitato dall'Owner")
        )));

        gui.setItem(12, makeIcon(Material.SUNFLOWER, color("&b&lImposta Giorno & Sereno"), Arrays.asList(
                color("&7Imposta l'orario a mattina e toglie la pioggia"),
                "",
                canWorld ? color("&aAbilitato - Click per attivare") : color("&cDisabilitato dall'Owner")
        )));

        gui.setItem(14, makeIcon(Material.COMPARATOR, color("&a&lRicarica Configurazioni"), Arrays.asList(
                color("&7Ricarica config.yml, ranks.yml, kits.yml e items.yml"),
                "",
                canReload ? color("&aAbilitato - Click per ricaricare") : color("&cDisabilitato dall'Owner")
        )));

        if (isOwner(player)) {
            gui.setItem(16, makeIcon(Material.NETHER_STAR, color("&4&lControlli Owner (Permessi OP)"), Arrays.asList(
                    color("&7Scegli cosa possono fare gli altri OP"),
                    color("&7all'interno di questo Pannello Admin."),
                    "",
                    color("&eSolo tu (Owner) puoi aprire questo menu")
            )));
        }

        player.openInventory(gui);
    }

    private void openAdminPlayersList(Player admin) {
        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.ADMIN_PLAYERS, 0, null), 54, color("&4&lAdmin - Giocatori Online"));
        int slot = 0;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (slot >= 45) break;
            ItemStack skull = new ItemStack(Material.PLAYER_HEAD, 1);
            SkullMeta meta = (SkullMeta) skull.getItemMeta();
            if (meta != null) {
                meta.setOwningPlayer(target);
                meta.setDisplayName(color("&e&l" + target.getName()));
                meta.setLore(Arrays.asList(
                        color("&7Rango: " + rankClanManager.getPlayerRank(target.getUniqueId()).getPrefix()),
                        color("&7Soldi: &a" + economy.format(economy.getBalance(target.getUniqueId()))),
                        "",
                        color("&aClick per gestire questo giocatore")
                ));
                skull.setItemMeta(meta);
            }
            gui.setItem(slot++, skull);
        }
        gui.setItem(49, makeIcon(Material.BARRIER, color("&c&lIndietro"), Collections.<String>emptyList()));
        admin.openInventory(gui);
    }

    private void openAdminPlayerDetail(Player admin, String targetName) {
        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.ADMIN_PLAYER_DETAIL, 0, targetName), 27,
                color("&4&lGestisci: &e" + targetName));
        ItemStack filler = makeIcon(Material.GRAY_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 27; i++) gui.setItem(i, filler);

        gui.setItem(10, makeIcon(Material.GOLDEN_APPLE, color("&a&lCura & Sazia"), Collections.singletonList(color("&7Ripristina vita e fame"))));
        gui.setItem(12, makeIcon(Material.ENDER_PEARL, color("&b&lTeletrasportati da lui"), Collections.singletonList(color("&7Vai alla sua posizione"))));
        gui.setItem(14, makeIcon(Material.EMERALD, color("&a&lRegala 1000$"), Collections.singletonList(color("&7Aggiunge 1000$ al suo saldo"))));
        gui.setItem(16, makeIcon(Material.TNT, color("&c&lEspelli (Kick)"), Collections.singletonList(color("&7Caccia il giocatore dal server"))));
        gui.setItem(22, makeIcon(Material.BARRIER, color("&c&lIndietro"), Collections.<String>emptyList()));

        admin.openInventory(gui);
    }

    private void openOwnerPermissionsGui(Player owner) {
        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.ADMIN_OWNER_PERMS, 0, null), 27, color("&4&lOwner - Permessi OP"));
        ItemStack filler = makeIcon(Material.BLACK_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 27; i++) gui.setItem(i, filler);

        addToggleIcon(gui, 11, "gestisci-giocatori", "Gestione Giocatori (Cura, TP, Soldi, Kick)");
        addToggleIcon(gui, 13, "gestisci-mondo", "Gestione Mondo (Giorno & Meteo)");
        addToggleIcon(gui, 15, "ricarica-plugin", "Ricarica Plugin (/shopreload)");
        gui.setItem(22, makeIcon(Material.BARRIER, color("&c&lIndietro"), Collections.<String>emptyList()));

        owner.openInventory(gui);
    }

    private void addToggleIcon(Inventory gui, int slot, String key, String label) {
        boolean enabled = plugin.getConfig().getBoolean("admin-panel.permessi-op." + key, false);
        Material mat = enabled ? Material.LIME_DYE : Material.GRAY_DYE;
        String status = enabled ? "&aATTIVO per gli OP" : "&cBLOCCATO per gli OP";
        gui.setItem(slot, makeIcon(mat, color("&e&l" + label), Arrays.asList(
                color("&7Stato attuale: " + status),
                "",
                color("&fClick per attivare/disattivare")
        )));
    }

    @EventHandler
    public void onAdminGuiClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof GuiHolder)) return;
        GuiHolder holder = (GuiHolder) event.getInventory().getHolder();
        GuiHolder.Type type = holder.getType();
        if (type != GuiHolder.Type.ADMIN_MAIN && type != GuiHolder.Type.ADMIN_PLAYERS
                && type != GuiHolder.Type.ADMIN_PLAYER_DETAIL && type != GuiHolder.Type.ADMIN_OWNER_PERMS) {
            return;
        }

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();

        if (type == GuiHolder.Type.ADMIN_MAIN) {
            if (slot == 10) {
                if (!hasAdminFeaturePermission(player, "gestisci-giocatori")) {
                    player.sendMessage(color("&cL'Owner ha disabilitato questa funzione per gli OP."));
                    return;
                }
                openAdminPlayersList(player);
            } else if (slot == 12) {
                if (!hasAdminFeaturePermission(player, "gestisci-mondo")) {
                    player.sendMessage(color("&cL'Owner ha disabilitato questa funzione per gli OP."));
                    return;
                }
                World world = player.getWorld();
                world.setTime(1000L);
                world.setStorm(false);
                world.setThundering(false);
                player.sendMessage(color("&aHai impostato giorno e cielo sereno!"));
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
            } else if (slot == 14) {
                if (!hasAdminFeaturePermission(player, "ricarica-plugin")) {
                    player.sendMessage(color("&cL'Owner ha disabilitato questa funzione per gli OP."));
                    return;
                }
                player.performCommand("shopreload");
                player.closeInventory();
            } else if (slot == 16 && isOwner(player)) {
                openOwnerPermissionsGui(player);
            }
        } else if (type == GuiHolder.Type.ADMIN_PLAYERS) {
            if (slot == 49) {
                openAdminMain(player);
                return;
            }
            if (event.getCurrentItem() != null && event.getCurrentItem().getType() == Material.PLAYER_HEAD && event.getCurrentItem().getItemMeta() != null) {
                String targetName = ChatColor.stripColor(event.getCurrentItem().getItemMeta().getDisplayName());
                openAdminPlayerDetail(player, targetName);
            }
        } else if (type == GuiHolder.Type.ADMIN_PLAYER_DETAIL) {
            if (slot == 22) {
                openAdminPlayersList(player);
                return;
            }
            Player target = Bukkit.getPlayerExact(holder.getExtra());
            if (target == null) {
                player.sendMessage(color("&cIl giocatore non è più online."));
                openAdminPlayersList(player);
                return;
            }
            if (slot == 10) {
                target.setHealth(20.0);
                target.setFoodLevel(20);
                player.sendMessage(color("&aHai curato e saziato &e" + target.getName() + "&a."));
            } else if (slot == 12) {
                player.teleport(target.getLocation());
                player.sendMessage(color("&aTeletrasportato da &e" + target.getName() + "&a."));
            } else if (slot == 14) {
                economy.addBalance(target.getUniqueId(), 1000.0);
                rankClanManager.updateAllPlayersVisuals();
                player.sendMessage(color("&aHai dato 1000$ a &e" + target.getName() + "&a."));
            } else if (slot == 16) {
                target.kickPlayer(color("&cSei stato espulso da un amministratore."));
                openAdminPlayersList(player);
            }
        } else if (type == GuiHolder.Type.ADMIN_OWNER_PERMS) {
            if (!isOwner(player)) return;
            if (slot == 22) {
                openAdminMain(player);
                return;
            }
            String key = null;
            if (slot == 11) key = "gestisci-giocatori";
            else if (slot == 13) key = "gestisci-mondo";
            else if (slot == 15) key = "ricarica-plugin";

            if (key != null) {
                boolean current = plugin.getConfig().getBoolean("admin-panel.permessi-op." + key, false);
                plugin.getConfig().set("admin-panel.permessi-op." + key, !current);
                plugin.saveConfig();
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
                openOwnerPermissionsGui(player);
            }
        }
    }

    // ==================== STATS (/stats) ====================

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        UUID vUuid = victim.getUniqueId();
        rankClanManager.getPlayersConfig().set("players." + vUuid + ".deaths", getDeaths(vUuid) + 1);

        Player killer = victim.getKiller();
        if (killer != null) {
            UUID kUuid = killer.getUniqueId();
            rankClanManager.getPlayersConfig().set("players." + kUuid + ".kills", getKills(kUuid) + 1);
        }
        rankClanManager.savePlayersConfig();
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        int broken = rankClanManager.getPlayersConfig().getInt("players." + uuid + ".blocks-broken", 0);
        rankClanManager.getPlayersConfig().set("players." + uuid + ".blocks-broken", broken + 1);
    }

    public int getKills(UUID uuid) {
        return rankClanManager.getPlayersConfig().getInt("players." + uuid + ".kills", 0);
    }

    public int getDeaths(UUID uuid) {
        return rankClanManager.getPlayersConfig().getInt("players." + uuid + ".deaths", 0);
    }

    public int getBlocksBroken(UUID uuid) {
        return rankClanManager.getPlayersConfig().getInt("players." + uuid + ".blocks-broken", 0);
    }

    // ==================== SPAWN, HOMES & TPA ====================

    public void setSpawn(Location loc) {
        locationsConfig.set("spawn", loc);
        save();
    }

    public Location getSpawn() {
        return locationsConfig.getLocation("spawn");
    }

    public void setHome(UUID uuid, String homeName, Location loc) {
        locationsConfig.set("homes." + uuid + "." + homeName.toLowerCase(), loc);
        save();
    }

    public Location getHome(UUID uuid, String homeName) {
        return locationsConfig.getLocation("homes." + uuid + "." + homeName.toLowerCase());
    }

    public boolean deleteHome(UUID uuid, String homeName) {
        String path = "homes." + uuid + "." + homeName.toLowerCase();
        if (!locationsConfig.contains(path)) return false;
        locationsConfig.set(path, null);
        save();
        return true;
    }

    public Set<String> getHomeNames(UUID uuid) {
        ConfigurationSection sec = locationsConfig.getConfigurationSection("homes." + uuid);
        return sec != null ? sec.getKeys(false) : Collections.<String>emptySet();
    }

    public void sendTpa(Player requester, Player target) {
        tpaRequests.put(target.getUniqueId(), requester.getUniqueId());
    }

    public UUID getTpaRequester(UUID targetUuid) {
        return tpaRequests.remove(targetUuid);
    }

    private ItemStack makeIcon(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
