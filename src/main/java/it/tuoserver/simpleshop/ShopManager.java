package it.tuoserver.simpleshop;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class ShopManager implements Listener {

    private final SimpleShop plugin;
    private final EconomyManager economy;

    public ShopManager(SimpleShop plugin, EconomyManager economy) {
        this.plugin = plugin;
        this.economy = economy;
    }

    public void openShop(Player player) {
        int rows = plugin.getConfig().getInt("gui.righe", 3);
        rows = Math.max(1, Math.min(6, rows));
        String title = color(plugin.getConfig().getString("gui.titolo", "&8Negozio"));
        String currency = plugin.getConfig().getString("valuta", "$");

        Inventory gui = Bukkit.createInventory(new ShopHolder(), rows * 9, title);
        ConfigurationSection itemsSection = plugin.getConfig().getConfigurationSection("oggetti");

        if (itemsSection != null) {
            for (String key : itemsSection.getKeys(false)) {
                ConfigurationSection itemCfg = itemsSection.getConfigurationSection(key);
                if (itemCfg == null) continue;

                int slot = itemCfg.getInt("slot", 0);
                if (slot < 0 || slot >= gui.getSize()) continue;

                Material material = Material.matchMaterial(itemCfg.getString("materiale", "STONE"));
                if (material == null) material = Material.BARRIER;

                int amount = Math.max(1, itemCfg.getInt("quantita", 1));
                double buyPrice = itemCfg.getDouble("prezzo-acquisto", -1);
                double sellPrice = itemCfg.getDouble("prezzo-vendita", -1);
                String name = color(itemCfg.getString("nome", material.name()));

                ItemStack item = new ItemStack(material, Math.min(64, amount));
                ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName(name);
                    List<String> lore = new ArrayList<>();
                    for (String line : itemCfg.getStringList("lore")) {
                        line = line.replace("{prezzo_acquisto}", economy.format(buyPrice))
                                   .replace("{prezzo_vendita}", economy.format(sellPrice))
                                   .replace("{quantita}", String.valueOf(amount))
                                   .replace("{valuta}", currency);
                        lore.add(color(line));
                    }
                    meta.setLore(lore);
                    item.setItemMeta(meta);
                }

                gui.setItem(slot, item);
            }
        }

        player.openInventory(gui);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ShopHolder)) return;
        event.setCancelled(true);

        if (event.getClickedInventory() == null || !(event.getClickedInventory().getHolder() instanceof ShopHolder)) {
            return;
        }

        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        int clickedSlot = event.getSlot();

        ConfigurationSection itemsSection = plugin.getConfig().getConfigurationSection("oggetti");
        if (itemsSection == null) return;

        for (String key : itemsSection.getKeys(false)) {
            ConfigurationSection itemCfg = itemsSection.getConfigurationSection(key);
            if (itemCfg == null || itemCfg.getInt("slot", -1) != clickedSlot) continue;

            Material material = Material.matchMaterial(itemCfg.getString("materiale", "STONE"));
            if (material == null) return;

            int amount = Math.max(1, itemCfg.getInt("quantita", 1));
            double buyPrice = itemCfg.getDouble("prezzo-acquisto", -1);
            double sellPrice = itemCfg.getDouble("prezzo-vendita", -1);
            String displayName = color(itemCfg.getString("nome", material.name()));
            String currency = plugin.getConfig().getString("valuta", "$");

            if (event.isLeftClick()) {
                handleBuy(player, material, amount, buyPrice, displayName, currency);
            } else if (event.isRightClick()) {
                handleSell(player, material, amount, sellPrice, displayName, currency);
            }
            break;
        }
    }

    private void handleBuy(Player player, Material material, int amount, double price, String name, String currency) {
        if (price < 0) {
            sendMessage(player, "acquisto-disabilitato");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        if (player.getInventory().firstEmpty() == -1) {
            sendMessage(player, "inventario-pieno");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        if (!economy.removeBalance(player.getUniqueId(), price)) {
            String msg = getMessage("soldi-insufficienti")
                    .replace("{prezzo}", economy.format(price))
                    .replace("{valuta}", currency);
            player.sendMessage(msg);
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        player.getInventory().addItem(new ItemStack(material, amount));
        String msg = getMessage("acquisto-riuscito")
                .replace("{quantita}", String.valueOf(amount))
                .replace("{oggetto}", name)
                .replace("{prezzo}", economy.format(price))
                .replace("{valuta}", currency);
        player.sendMessage(msg);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
    }

    private void handleSell(Player player, Material material, int amount, double price, String name, String currency) {
        if (price < 0) {
            sendMessage(player, "vendita-disabilitata");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        if (!player.getInventory().contains(material, amount)) {
            String msg = getMessage("oggetti-insufficienti").replace("{oggetto}", name);
            player.sendMessage(msg);
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        removeItems(player.getInventory(), material, amount);
        economy.addBalance(player.getUniqueId(), price);

        String msg = getMessage("vendita-riuscita")
                .replace("{quantita}", String.valueOf(amount))
                .replace("{oggetto}", name)
                .replace("{prezzo}", economy.format(price))
                .replace("{valuta}", currency);
        player.sendMessage(msg);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
    }

    private void removeItems(PlayerInventory inventory, Material type, int amountToRemove) {
        int remaining = amountToRemove;
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack item = inventory.getItem(i);
            if (item == null || item.getType() != type) continue;

            int stackAmount = item.getAmount();
            if (stackAmount <= remaining) {
                remaining -= stackAmount;
                inventory.setItem(i, null);
            } else {
                item.setAmount(stackAmount - remaining);
                remaining = 0;
            }
            if (remaining <= 0) break;
        }
    }

    public String getMessage(String key) {
        String prefix = plugin.getConfig().getString("messaggi.prefisso", "");
        String msg = plugin.getConfig().getString("messaggi." + key, "");
        return color(prefix + msg);
    }

    public void sendMessage(Player player, String key) {
        player.sendMessage(getMessage(key));
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
