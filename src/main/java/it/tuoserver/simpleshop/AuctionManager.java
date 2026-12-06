package it.tuoserver.simpleshop;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class AuctionManager implements Listener {

    public static class AuctionListing {
        final String id;
        final UUID sellerUuid;
        final String sellerName;
        final double price;
        final ItemStack item;

        AuctionListing(String id, UUID sellerUuid, String sellerName, double price, ItemStack item) {
            this.id = id;
            this.sellerUuid = sellerUuid;
            this.sellerName = sellerName;
            this.price = price;
            this.item = item;
        }
    }

    private final SimpleShop plugin;
    private final EconomyManager economy;
    private final File auctionsFile;
    private FileConfiguration auctionsConfig;
    private final List<AuctionListing> listings = new ArrayList<>();
    private final Map<UUID, List<AuctionListing>> activePageListings = new HashMap<>();

    public AuctionManager(SimpleShop plugin, EconomyManager economy) {
        this.plugin = plugin;
        this.economy = economy;
        this.auctionsFile = new File(plugin.getDataFolder(), "auctions.yml");
        load();
    }

    public void load() {
        if (!auctionsFile.exists()) {
            try {
                auctionsFile.getParentFile().mkdirs();
                auctionsFile.createNewFile();
            } catch (IOException ignored) {}
        }
        this.auctionsConfig = YamlConfiguration.loadConfiguration(auctionsFile);
        listings.clear();

        ConfigurationSection sec = auctionsConfig.getConfigurationSection("auctions");
        if (sec == null) return;

        for (String id : sec.getKeys(false)) {
            String sellerStr = sec.getString(id + ".seller-uuid");
            String sellerName = sec.getString(id + ".seller-name", "Sconosciuto");
            double price = sec.getDouble(id + ".price", 10.0);
            ItemStack item = sec.getItemStack(id + ".item");
            if (sellerStr != null && item != null) {
                listings.add(new AuctionListing(id, UUID.fromString(sellerStr), sellerName, price, item));
            }
        }
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (AuctionListing l : listings) {
            String path = "auctions." + l.id;
            cfg.set(path + ".seller-uuid", l.sellerUuid.toString());
            cfg.set(path + ".seller-name", l.sellerName);
            cfg.set(path + ".price", l.price);
            cfg.set(path + ".item", l.item);
        }
        try {
            cfg.save(auctionsFile);
        } catch (IOException ignored) {}
    }

    public void listHandItem(Player player, double price) {
        double min = plugin.getConfig().getDouble("aste.prezzo-minimo", 1.0);
        double max = plugin.getConfig().getDouble("aste.prezzo-massimo", 1000000.0);
        int maxAllowed = plugin.getConfig().getInt("aste.massimo-aste-giocatore", 10);

        if (price < min || price > max) {
            player.sendMessage(color("&cIl prezzo deve essere compreso tra &e" + economy.format(min) + " &ce &e" + economy.format(max) + "&c."));
            return;
        }

        int currentCount = 0;
        for (AuctionListing l : listings) {
            if (l.sellerUuid.equals(player.getUniqueId())) currentCount++;
        }
        if (currentCount >= maxAllowed) {
            player.sendMessage(color("&cHai raggiunto il limite massimo di &e" + maxAllowed + " &caste attive!"));
            return;
        }

        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            player.sendMessage(color("&cTieni in mano l'oggetto che vuoi mettere all'asta!"));
            return;
        }

        ItemStack copy = hand.clone();
        player.getInventory().setItemInMainHand(null);

        String id = String.valueOf(System.currentTimeMillis());
        listings.add(new AuctionListing(id, player.getUniqueId(), player.getName(), price, copy));
        save();

        String currency = plugin.getConfig().getString("valuta", "$");
        player.sendMessage(color("&aHai messo all'asta &e" + copy.getAmount() + "x " + copy.getType().name() + " &aper &e" + economy.format(price) + currency + "&a!"));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
    }

    public void openAuctionGui(Player player, int page) {
        int pageSize = 45;
        int totalPages = Math.max(1, (int) Math.ceil((double) listings.size() / pageSize));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.AUCTION_HOUSE, safePage, null), 54,
                color("&8&lCasa d'Aste &8(Pag. " + (safePage + 1) + "/" + totalPages + ")"));

        int start = safePage * pageSize;
        int end = Math.min(start + pageSize, listings.size());
        List<AuctionListing> slice = new ArrayList<>(listings.subList(start, end));
        activePageListings.put(player.getUniqueId(), slice);

        String currency = plugin.getConfig().getString("valuta", "$");

        for (int i = 0; i < slice.size(); i++) {
            AuctionListing listing = slice.get(i);
            ItemStack display = listing.item.clone();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() && meta.getLore() != null ? new ArrayList<>(meta.getLore()) : new ArrayList<String>();
                lore.add("");
                lore.add(color("&7Venditore: &e" + listing.sellerName));
                lore.add(color("&7Prezzo: &a" + economy.format(listing.price) + currency));
                lore.add("");
                if (listing.sellerUuid.equals(player.getUniqueId())) {
                    lore.add(color("&cClick per ritirare la tua asta"));
                } else {
                    lore.add(color("&aClick per acquistare"));
                }
                meta.setLore(lore);
                display.setItemMeta(meta);
            }
            gui.setItem(i, display);
        }

        ItemStack bar = makeIcon(Material.GRAY_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 45; i < 54; i++) gui.setItem(i, bar);

        if (safePage > 0) {
            gui.setItem(45, makeIcon(Material.ARROW, color("&e&l« Pagina Precedente"), Collections.<String>emptyList()));
        }
        gui.setItem(49, makeIcon(Material.BOOK, color("&6&lCome vendere?"), Arrays.asList(
                color("&7Tieni un oggetto in mano e scrivi:"),
                color("&e/ah sell <prezzo>")
        )));
        if (safePage + 1 < totalPages) {
            gui.setItem(53, makeIcon(Material.ARROW, color("&e&lPagina Successiva »"), Collections.<String>emptyList()));
        }

        player.openInventory(gui);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof GuiHolder)) return;
        GuiHolder holder = (GuiHolder) event.getInventory().getHolder();
        if (holder.getType() != GuiHolder.Type.AUCTION_HOUSE) return;

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();

        if (slot == 45 && event.getCurrentItem() != null && event.getCurrentItem().getType() == Material.ARROW) {
            openAuctionGui(player, holder.getPage() - 1);
            return;
        }
        if (slot == 53 && event.getCurrentItem() != null && event.getCurrentItem().getType() == Material.ARROW) {
            openAuctionGui(player, holder.getPage() + 1);
            return;
        }

        if (slot >= 0 && slot < 45) {
            List<AuctionListing> slice = activePageListings.get(player.getUniqueId());
            if (slice == null || slot >= slice.size()) return;

            AuctionListing target = slice.get(slot);
            if (!listings.contains(target)) {
                player.sendMessage(color("&cQuesto oggetto è già stato venduto o ritirato!"));
                openAuctionGui(player, holder.getPage());
                return;
            }

            if (player.getInventory().firstEmpty() == -1) {
                player.sendMessage(color("&cIl tuo inventario è pieno!"));
                return;
            }

            // Il venditore ritira la propria asta
            if (target.sellerUuid.equals(player.getUniqueId())) {
                listings.remove(target);
                save();
                player.getInventory().addItem(target.item);
                player.sendMessage(color("&eHai ritirato il tuo oggetto dall'asta."));
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1f);
                openAuctionGui(player, holder.getPage());
                return;
            }

            String currency = plugin.getConfig().getString("valuta", "$");
            if (!economy.removeBalance(player.getUniqueId(), target.price)) {
                player.sendMessage(color("&cNon hai abbastanza soldi! Ti servono &e" + economy.format(target.price) + currency + "&c."));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }

            listings.remove(target);
            save();
            economy.addBalance(target.sellerUuid, target.price);
            player.getInventory().addItem(target.item);

            player.sendMessage(color("&aHai acquistato l'asta di &e" + target.sellerName + " &aper &e" + economy.format(target.price) + currency + "&a!"));
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);

            Player sellerOnline = Bukkit.getPlayer(target.sellerUuid);
            if (sellerOnline != null) {
                sellerOnline.sendMessage(color("&a" + player.getName() + " ha acquistato la tua asta per &e" + economy.format(target.price) + currency + "&a!"));
            }

            openAuctionGui(player, holder.getPage());
        }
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
