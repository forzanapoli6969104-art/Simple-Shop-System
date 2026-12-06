package it.tuoserver.simpleshop;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class KitDailyManager implements Listener {

    public static class KitInfo {
        final String id;
        final String displayName;
        final String requiredRank;
        final Material icon;
        final int slot;
        final List<String> itemSpecs;

        KitInfo(String id, String displayName, String requiredRank, Material icon, int slot, List<String> itemSpecs) {
            this.id = id;
            this.displayName = displayName;
            this.requiredRank = requiredRank;
            this.icon = icon;
            this.slot = slot;
            this.itemSpecs = itemSpecs;
        }
    }

    private static final long DAY_MILLIS = 24L * 60L * 60L * 1000L;

    private final SimpleShop plugin;
    private final EconomyManager economy;
    private final RankClanManager rankClanManager;
    private final File kitsFile;
    private FileConfiguration kitsConfig;
    private final Map<String, KitInfo> kits = new LinkedHashMap<>();

    public KitDailyManager(SimpleShop plugin, EconomyManager economy, RankClanManager rankClanManager) {
        this.plugin = plugin;
        this.economy = economy;
        this.rankClanManager = rankClanManager;
        this.kitsFile = new File(plugin.getDataFolder(), "kits.yml");
        reload();
    }

    public void reload() {
        if (!kitsFile.exists()) {
            createDefaultKits();
        }
        this.kitsConfig = YamlConfiguration.loadConfiguration(kitsFile);
        kits.clear();

        ConfigurationSection sec = kitsConfig.getConfigurationSection("kits");
        if (sec == null) return;

        for (String key : sec.getKeys(false)) {
            String name = sec.getString(key + ".nome", "&eKit " + key);
            String reqRank = sec.getString(key + ".rango-richiesto", "starter").toLowerCase();
            Material icon = Material.matchMaterial(sec.getString(key + ".icona", "CHEST"));
            if (icon == null) icon = Material.CHEST;
            int slot = sec.getInt(key + ".slot", 10);
            List<String> items = sec.getStringList(key + ".oggetti");
            kits.put(key.toLowerCase(), new KitInfo(key.toLowerCase(), name, reqRank, icon, slot, items));
        }
    }

    private void createDefaultKits() {
        try {
            kitsFile.getParentFile().mkdirs();
            kitsFile.createNewFile();
        } catch (IOException ignored) {}

        YamlConfiguration cfg = new YamlConfiguration();

        cfg.set("kits.starter.nome", "&7&lKit Starter");
        cfg.set("kits.starter.rango-richiesto", "starter");
        cfg.set("kits.starter.icona", "STONE_SWORD");
        cfg.set("kits.starter.slot", 11);
        cfg.set("kits.starter.oggetti", Arrays.asList(
                "STONE_SWORD:1", "STONE_PICKAXE:1", "STONE_AXE:1",
                "LEATHER_CHESTPLATE:1", "BREAD:16", "TORCH:16"
        ));

        cfg.set("kits.vip.nome", "&a&lKit VIP");
        cfg.set("kits.vip.rango-richiesto", "vip");
        cfg.set("kits.vip.icona", "IRON_SWORD");
        cfg.set("kits.vip.slot", 12);
        cfg.set("kits.vip.oggetti", Arrays.asList(
                "IRON_SWORD:1:DAMAGE_ALL:1", "IRON_PICKAXE:1:DIG_SPEED:1",
                "IRON_HELMET:1", "IRON_CHESTPLATE:1", "IRON_LEGGINGS:1", "IRON_BOOTS:1",
                "COOKED_BEEF:32", "GOLDEN_APPLE:2"
        ));

        cfg.set("kits.mvp.nome", "&b&lKit MVP");
        cfg.set("kits.mvp.rango-richiesto", "mvp");
        cfg.set("kits.mvp.icona", "DIAMOND_SWORD");
        cfg.set("kits.mvp.slot", 14);
        cfg.set("kits.mvp.oggetti", Arrays.asList(
                "DIAMOND_SWORD:1:DAMAGE_ALL:2", "DIAMOND_PICKAXE:1:DIG_SPEED:2",
                "DIAMOND_HELMET:1:PROTECTION_ENVIRONMENTAL:1", "DIAMOND_CHESTPLATE:1:PROTECTION_ENVIRONMENTAL:1",
                "DIAMOND_LEGGINGS:1:PROTECTION_ENVIRONMENTAL:1", "DIAMOND_BOOTS:1:PROTECTION_ENVIRONMENTAL:1",
                "GOLDEN_APPLE:5", "ENDER_PEARL:4"
        ));

        cfg.set("kits.elite.nome", "&6&lKit ELITE");
        cfg.set("kits.elite.rango-richiesto", "elite");
        cfg.set("kits.elite.icona", "NETHERITE_SWORD");
        cfg.set("kits.elite.slot", 15);
        cfg.set("kits.elite.oggetti", Arrays.asList(
                "NETHERITE_SWORD:1:DAMAGE_ALL:3", "NETHERITE_PICKAXE:1:DIG_SPEED:3",
                "NETHERITE_HELMET:1:PROTECTION_ENVIRONMENTAL:2", "NETHERITE_CHESTPLATE:1:PROTECTION_ENVIRONMENTAL:2",
                "NETHERITE_LEGGINGS:1:PROTECTION_ENVIRONMENTAL:2", "NETHERITE_BOOTS:1:PROTECTION_ENVIRONMENTAL:2",
                "GOLDEN_APPLE:12", "TOTEM_OF_UNDYING:1"
        ));

        try { cfg.save(kitsFile); } catch (IOException ignored) {}
    }

    public Set<String> getKitIds() {
        return kits.keySet();
    }

    public void openKitGui(Player player) {
        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.KITS, 0, null), 27, color("&8&lKit Giornalieri per Rango"));
        ItemStack filler = makeIcon(Material.BLACK_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 27; i++) gui.setItem(i, filler);

        RankClanManager.RankInfo playerRank = rankClanManager.getPlayerRank(player.getUniqueId());

        for (KitInfo kit : kits.values()) {
            RankClanManager.RankInfo reqRank = rankClanManager.getRank(kit.requiredRank);
            int reqPriority = reqRank != null ? reqRank.getPriority() : 1;
            boolean hasRank = playerRank.getPriority() >= reqPriority;

            long remaining = getRemainingCooldown("players." + player.getUniqueId() + ".kit-cd." + kit.id);
            List<String> lore = new ArrayList<>();
            lore.add(color("&7Rango richiesto: " + (reqRank != null ? reqRank.getPrefix() : kit.requiredRank)));
            lore.add("");
            if (!hasRank) {
                lore.add(color("&cNon hai un rango abbastanza alto!"));
            } else if (remaining > 0) {
                lore.add(color("&eIn ricarica: &f" + formatTime(remaining)));
            } else {
                lore.add(color("&aPronto! Click per riscattare (ogni 24h)"));
            }

            gui.setItem(kit.slot, makeIcon(kit.icon, color(kit.displayName), lore));
        }

        player.openInventory(gui);
    }

    public void claimKit(Player player, String kitId) {
        KitInfo kit = kits.get(kitId.toLowerCase());
        if (kit == null) {
            player.sendMessage(color("&cKit non trovato!"));
            return;
        }

        RankClanManager.RankInfo playerRank = rankClanManager.getPlayerRank(player.getUniqueId());
        RankClanManager.RankInfo reqRank = rankClanManager.getRank(kit.requiredRank);
        int reqPriority = reqRank != null ? reqRank.getPriority() : 1;

        if (playerRank.getPriority() < reqPriority) {
            player.sendMessage(color("&cDevi avere almeno il rango " + (reqRank != null ? reqRank.getPrefix() : kit.requiredRank) + " &cper riscattare questo kit!"));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        String cdPath = "players." + player.getUniqueId() + ".kit-cd." + kit.id;
        long remaining = getRemainingCooldown(cdPath);
        if (remaining > 0) {
            player.sendMessage(color("&cPotrai riscattare di nuovo questo kit tra &e" + formatTime(remaining) + "&c."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        for (String spec : kit.itemSpecs) {
            ItemStack item = parseItemSpec(spec);
            if (item != null) {
                Map<Integer, ItemStack> overflow = player.getInventory().addItem(item);
                for (ItemStack drop : overflow.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
            }
        }

        rankClanManager.getPlayersConfig().set(cdPath, System.currentTimeMillis());
        rankClanManager.savePlayersConfig();

        player.sendMessage(color("&aHai riscattato il " + kit.displayName + "&a! Torna tra 24 ore."));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
    }

    // ==================== DAILY REWARDS (/daily) ====================

    public void openDailyGui(Player player) {
        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.DAILY, 0, null), 27, color("&8&lRicompense Giornaliere"));
        ItemStack filler = makeIcon(Material.GRAY_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 27; i++) gui.setItem(i, filler);

        String currency = plugin.getConfig().getString("valuta", "$");
        double everyoneMoney = plugin.getConfig().getDouble("daily.soldi-tutti", 150.0);
        long remEveryone = getRemainingCooldown("players." + player.getUniqueId() + ".daily-everyone");

        List<String> loreAll = new ArrayList<>();
        loreAll.add(color("&7Ricompensa giornaliera per tutti i giocatori:"));
        loreAll.add(color("&8- &a+" + economy.format(everyoneMoney) + currency));
        loreAll.add(color("&8- &eOggetti bonus giornalieri"));
        loreAll.add("");
        loreAll.add(remEveryone > 0 ? color("&eDisponibile tra: &f" + formatTime(remEveryone)) : color("&aClick per riscattare!"));
        gui.setItem(11, makeIcon(Material.CHEST, color("&a&lRicompensa Giornaliera (Tutti)"), loreAll));

        RankClanManager.RankInfo rank = rankClanManager.getPlayerRank(player.getUniqueId());
        long remRank = getRemainingCooldown("players." + player.getUniqueId() + ".daily-rank");

        List<String> loreRank = new ArrayList<>();
        loreRank.add(color("&7Bonus giornaliero del tuo rango: " + rank.getPrefix()));
        loreRank.add(color("&8- &a+" + economy.format(rank.getDailyBonus()) + currency));
        loreRank.add("");
        loreRank.add(remRank > 0 ? color("&eDisponibile tra: &f" + formatTime(remRank)) : color("&aClick per riscattare!"));
        gui.setItem(15, makeIcon(Material.ENDER_CHEST, color("&6&lRicompensa Giornaliera Rango"), loreRank));

        player.openInventory(gui);
    }

    private void claimDailyEveryone(Player player) {
        String cdPath = "players." + player.getUniqueId() + ".daily-everyone";
        long rem = getRemainingCooldown(cdPath);
        if (rem > 0) {
            player.sendMessage(color("&cHai già riscattato la ricompensa giornaliera! Torna tra &e" + formatTime(rem) + "&c."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        double money = plugin.getConfig().getDouble("daily.soldi-tutti", 150.0);
        String currency = plugin.getConfig().getString("valuta", "$");
        economy.addBalance(player.getUniqueId(), money);

        for (String spec : plugin.getConfig().getStringList("daily.oggetti-tutti")) {
            ItemStack item = parseItemSpec(spec);
            if (item != null) {
                player.getInventory().addItem(item);
            }
        }

        rankClanManager.getPlayersConfig().set(cdPath, System.currentTimeMillis());
        rankClanManager.savePlayersConfig();
        rankClanManager.updateAllPlayersVisuals();

        player.sendMessage(color("&aHai riscattato la ricompensa giornaliera: &e+" + economy.format(money) + currency + "&a!"));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.3f);
    }

    private void claimDailyRank(Player player) {
        String cdPath = "players." + player.getUniqueId() + ".daily-rank";
        long rem = getRemainingCooldown(cdPath);
        if (rem > 0) {
            player.sendMessage(color("&cHai già riscattato la ricompensa del tuo rango! Torna tra &e" + formatTime(rem) + "&c."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        RankClanManager.RankInfo rank = rankClanManager.getPlayerRank(player.getUniqueId());
        double bonus = rank.getDailyBonus();
        String currency = plugin.getConfig().getString("valuta", "$");
        economy.addBalance(player.getUniqueId(), bonus);

        rankClanManager.getPlayersConfig().set(cdPath, System.currentTimeMillis());
        rankClanManager.savePlayersConfig();
        rankClanManager.updateAllPlayersVisuals();

        player.sendMessage(color("&aHai riscattato il bonus giornaliero " + rank.getPrefix() + "&a: &e+" + economy.format(bonus) + currency + "&a!"));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.3f);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof GuiHolder)) return;
        GuiHolder holder = (GuiHolder) event.getInventory().getHolder();
        if (holder.getType() != GuiHolder.Type.KITS && holder.getType() != GuiHolder.Type.DAILY) return;

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();

        if (holder.getType() == GuiHolder.Type.KITS) {
            for (KitInfo kit : kits.values()) {
                if (kit.slot == slot) {
                    player.closeInventory();
                    claimKit(player, kit.id);
                    return;
                }
            }
        } else if (holder.getType() == GuiHolder.Type.DAILY) {
            if (slot == 11) {
                player.closeInventory();
                claimDailyEveryone(player);
            } else if (slot == 15) {
                player.closeInventory();
                claimDailyRank(player);
            }
        }
    }

    private ItemStack parseItemSpec(String spec) {
        String[] parts = spec.split(":");
        Material mat = Material.matchMaterial(parts[0]);
        if (mat == null) return null;
        int amount = parts.length >= 2 ? Integer.parseInt(parts[1]) : 1;
        ItemStack item = new ItemStack(mat, amount);
        if (parts.length >= 4) {
            @SuppressWarnings("deprecation")
            Enchantment ench = Enchantment.getByName(parts[2].toUpperCase());
            if (ench != null) {
                item.addUnsafeEnchantment(ench, Integer.parseInt(parts[3]));
            }
        }
        return item;
    }

    private long getRemainingCooldown(String path) {
        long lastClaim = rankClanManager.getPlayersConfig().getLong(path, 0L);
        long elapsed = System.currentTimeMillis() - lastClaim;
        return elapsed >= DAY_MILLIS ? 0L : (DAY_MILLIS - elapsed);
    }

    private String formatTime(long millis) {
        long totalSec = millis / 1000L;
        long hours = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        return hours + "h " + mins + "m";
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
