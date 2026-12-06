package it.tuoserver.simpleshop;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ConfigMenuManager implements Listener {

    private static class ChatPrompt {
        final String type; // ADD_OWNER, SEARCH_ITEM, SET_BUY_PRICE, SET_SELL_PRICE
        final Material targetMaterial;

        ChatPrompt(String type, Material targetMaterial) {
            this.type = type;
            this.targetMaterial = targetMaterial;
        }
    }

    private final SimpleShop plugin;
    private final EconomyManager economy;
    private final ShopManager shop;
    private final AdminSmpManager adminSmp;

    private final Map<UUID, ChatPrompt> pendingPrompts = new HashMap<>();
    private final Map<UUID, List<ShopManager.ShopItem>> activeConfigItems = new HashMap<>();

    public ConfigMenuManager(SimpleShop plugin, EconomyManager economy, ShopManager shop, AdminSmpManager adminSmp) {
        this.plugin = plugin;
        this.economy = economy;
        this.shop = shop;
        this.adminSmp = adminSmp;
    }

    public void openMainConfigMenu(Player player) {
        if (!player.isOp() && !adminSmp.isOwner(player)) {
            player.sendMessage(color("&cSolo gli OP e gli Owner possono aprire il menu di configurazione."));
            return;
        }

        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.CONFIG_MAIN, 0, null), 27,
                color("&4&lConfigurazione Server & Shop"));
        ItemStack filler = makeIcon(Material.BLACK_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 27; i++) gui.setItem(i, filler);

        boolean isOwner = adminSmp.isOwner(player);
        double discount = shop.getDiscountPercent();

        gui.setItem(11, makeIcon(Material.NETHER_STAR, color("&4&lGestione Owners"), Arrays.asList(
                color("&7Aggiungi o rimuovi gli Owner del server"),
                color("&7Owners attuali: &e" + getOwnerList().size()),
                "",
                isOwner ? color("&aClick per gestire gli Owners") : color("&cRiservato solo agli Owners")
        )));

        gui.setItem(13, makeIcon(Material.GOLD_INGOT, color("&6&lSconto Globale Shop"), Arrays.asList(
                color("&7Applica uno sconto percentuale su tutti gli"),
                color("&7oggetti acquistabili nello /shop."),
                color("&7Sconto attuale: &a" + economy.format(discount) + "%"),
                "",
                color("&aClick per modificare lo sconto")
        )));

        gui.setItem(15, makeIcon(Material.EMERALD, color("&a&lModifica Prezzi Oggetti"), Arrays.asList(
                color("&7Cambia il prezzo di acquisto e vendita"),
                color("&7di qualsiasi oggetto nello shop e salvalo"),
                color("&7automaticamente in items.yml."),
                "",
                color("&aClick per scegliere un oggetto")
        )));

        player.openInventory(gui);
    }

    // ==================== 1. GESTIONE OWNERS ====================

    private List<String> getOwnerList() {
        List<String> list = new ArrayList<>(plugin.getConfig().getStringList("owners"));
        String single = plugin.getConfig().getString("owner", "");
        if (!single.isEmpty()) {
            for (String s : single.split(",")) {
                String trimmed = s.trim();
                if (!trimmed.isEmpty() && !containsIgnoreCase(list, trimmed)) {
                    list.add(trimmed);
                }
            }
        }
        return list;
    }

    private boolean containsIgnoreCase(List<String> list, String target) {
        for (String s : list) {
            if (s.equalsIgnoreCase(target)) return true;
        }
        return false;
    }

    private void saveOwnerList(List<String> list) {
        plugin.getConfig().set("owners", list);
        plugin.getConfig().set("owner", null);
        plugin.saveConfig();
    }

    private void openOwnersMenu(Player player) {
        if (!adminSmp.isOwner(player)) {
            player.sendMessage(color("&cSolo gli Owner possono gestire la lista degli Owner."));
            return;
        }

        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.CONFIG_OWNERS, 0, null), 27,
                color("&4&lGestione Owners del Server"));
        ItemStack filler = makeIcon(Material.GRAY_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 27; i++) gui.setItem(i, filler);

        List<String> owners = getOwnerList();
        int slot = 10;
        for (String ownerName : owners) {
            if (slot > 16) break;
            ItemStack skull = new ItemStack(Material.PLAYER_HEAD, 1);
            SkullMeta meta = (SkullMeta) skull.getItemMeta();
            if (meta != null) {
                meta.setOwner(ownerName);
                meta.setDisplayName(color("&4&l" + ownerName));
                meta.setLore(Arrays.asList(
                        color("&7Ruolo: &cOwner del Server"),
                        "",
                        color("&cClick per rimuovere questo Owner")
                ));
                skull.setItemMeta(meta);
            }
            gui.setItem(slot++, skull);
        }

        gui.setItem(21, makeIcon(Material.EMERALD_BLOCK, color("&a&l+ Aggiungi Nuovo Owner"), Arrays.asList(
                color("&7Aggiunge un giocatore alla lista Owners"),
                "",
                color("&aClick per scrivere il nome in chat")
        )));

        gui.setItem(23, makeIcon(Material.BARRIER, color("&c&lIndietro"), Collections.<String>emptyList()));
        player.openInventory(gui);
    }

    // ==================== 2. SCONTO GLOBALE SHOP ====================

    private void openDiscountMenu(Player player) {
        double current = shop.getDiscountPercent();
        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.CONFIG_DISCOUNT, 0, null), 27,
                color("&6&lSconto Shop: &a" + economy.format(current) + "%"));
        ItemStack filler = makeIcon(Material.BLACK_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 27; i++) gui.setItem(i, filler);

        gui.setItem(10, makeIcon(Material.BARRIER, color("&c&l0% (Nessuno Sconto)"),
                Collections.singletonList(color("&7Ripristina i prezzi normali"))));
        gui.setItem(11, makeIcon(Material.COAL, color("&e&lSconto 10%"),
                Collections.singletonList(color("&7Imposta sconto al 10%"))));
        gui.setItem(12, makeIcon(Material.IRON_INGOT, color("&e&lSconto 20%"),
                Collections.singletonList(color("&7Imposta sconto al 20%"))));
        gui.setItem(13, makeIcon(Material.GOLD_INGOT, color("&6&lSconto 25%"),
                Collections.singletonList(color("&7Imposta sconto al 25%"))));
        gui.setItem(14, makeIcon(Material.DIAMOND, color("&b&lSconto 50%"),
                Collections.singletonList(color("&7Imposta sconto al 50% (Metà prezzo!)"))));
        gui.setItem(15, makeIcon(Material.NETHERITE_INGOT, color("&d&lSconto 75%"),
                Collections.singletonList(color("&7Imposta sconto al 75%"))));

        gui.setItem(20, makeIcon(Material.RED_DYE, color("&c&l-5%"),
                Collections.singletonList(color("&7Riduci lo sconto del 5%"))));
        gui.setItem(22, makeIcon(Material.PAPER, color("&fSconto Attuale: &a" + economy.format(current) + "%"),
                Collections.singletonList(color("&7Attivo su tutto lo /shop"))));
        gui.setItem(24, makeIcon(Material.LIME_DYE, color("&a&l+5%"),
                Collections.singletonList(color("&7Aumenta lo sconto del 5%"))));

        gui.setItem(26, makeIcon(Material.ARROW, color("&c&lIndietro"), Collections.<String>emptyList()));
        player.openInventory(gui);
    }

    private void setGlobalDiscount(Player player, double percent) {
        double clamped = Math.max(0.0, Math.min(90.0, Math.round(percent * 10.0) / 10.0));
        plugin.getConfig().set("shop.sconto", clamped);
        plugin.saveConfig();
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
        openDiscountMenu(player);
    }

    // ==================== 3. MODIFICA PREZZI OGGETTI ====================

    private void openItemCategoriesMenu(Player player) {
        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.CONFIG_ITEMS_CATS, 0, null), 27,
                color("&a&lModifica Prezzi - Categorie"));
        ItemStack filler = makeIcon(Material.BLACK_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 27; i++) gui.setItem(i, filler);

        for (ShopManager.CategoryInfo cat : shop.getCategories()) {
            gui.setItem(cat.slot, makeIcon(cat.icon, color(cat.name),
                    Collections.singletonList(color("&aClick per modificare i prezzi di questa categoria"))));
        }

        gui.setItem(22, makeIcon(Material.COMPASS, color("&e&lCerca Oggetto da Modificare"),
                Collections.singletonList(color("&7Scrivi in chat il nome dell'oggetto"))));
        gui.setItem(26, makeIcon(Material.BARRIER, color("&c&lIndietro"), Collections.<String>emptyList()));
        player.openInventory(gui);
    }

    private void openItemListForEdit(Player player, String categoryId, int page) {
        ShopManager.CategoryInfo cat = shop.getCategory(categoryId);
        if (cat == null) {
            openItemCategoriesMenu(player);
            return;
        }
        List<ShopManager.ShopItem> items = shop.getItemsInCategory(categoryId);
        int pageSize = 45;
        int totalPages = Math.max(1, (int) Math.ceil((double) items.size() / pageSize));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.CONFIG_ITEMS_LIST, safePage, categoryId), 54,
                color("&a&lPrezzi: " + ChatColor.stripColor(color(cat.name)) + " (" + (safePage + 1) + "/" + totalPages + ")"));

        int start = safePage * pageSize;
        int end = Math.min(start + pageSize, items.size());
        List<ShopManager.ShopItem> slice = new ArrayList<>(items.subList(start, end));
        activeConfigItems.put(player.getUniqueId(), slice);
        String currency = plugin.getConfig().getString("valuta", "$");

        for (int i = 0; i < slice.size(); i++) {
            ShopManager.ShopItem item = slice.get(i);
            gui.setItem(i, makeIcon(item.getMaterial(), color(item.getDisplayName()), Arrays.asList(
                    color("&7Acquisto: &a" + (item.getBuyPrice() >= 0 ? economy.format(item.getBuyPrice()) + currency : "Disabilitato")),
                    color("&7Vendita: &c" + (item.getSellPrice() >= 0 ? economy.format(item.getSellPrice()) + currency : "Disabilitato")),
                    "",
                    color("&eClick per modificare i prezzi")
            )));
        }

        ItemStack bar = makeIcon(Material.GRAY_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 45; i < 54; i++) gui.setItem(i, bar);

        if (safePage > 0) {
            gui.setItem(45, makeIcon(Material.ARROW, color("&e&l« Pagina Precedente"), Collections.<String>emptyList()));
        }
        gui.setItem(48, makeIcon(Material.BARRIER, color("&c&lCategorie"), Collections.<String>emptyList()));
        gui.setItem(49, makeIcon(Material.COMPASS, color("&e&lCerca Oggetto"), Collections.<String>emptyList()));
        if (safePage + 1 < totalPages) {
            gui.setItem(53, makeIcon(Material.ARROW, color("&e&lPagina Successiva »"), Collections.<String>emptyList()));
        }

        player.openInventory(gui);
    }

    public void openSingleItemEditor(Player player, Material mat) {
        ShopManager.ShopItem item = shop.getItemByMaterial(mat);
        if (item == null) {
            player.sendMessage(color("&cOggetto non trovato nel catalogo dello shop."));
            return;
        }

        Inventory gui = Bukkit.createInventory(new GuiHolder(GuiHolder.Type.CONFIG_ITEM_EDIT, 0, mat.name()), 36,
                color("&8&lModifica: &0" + mat.name()));
        ItemStack filler = makeIcon(Material.BLACK_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 36; i++) gui.setItem(i, filler);

        String currency = plugin.getConfig().getString("valuta", "$");

        // Riga 1: Prezzo Acquisto (Slots 10-16)
        gui.setItem(10, makeIcon(Material.RED_CONCRETE, color("&c&lAcquisto -10" + currency), Collections.<String>emptyList()));
        gui.setItem(11, makeIcon(Material.ORANGE_CONCRETE, color("&c&lAcquisto -1" + currency), Collections.<String>emptyList()));
        gui.setItem(13, makeIcon(mat, color(item.getDisplayName()), Arrays.asList(
                color("&7Prezzo Acquisto: &a" + (item.getBuyPrice() >= 0 ? economy.format(item.getBuyPrice()) + currency : "Disabilitato")),
                color("&7Prezzo Vendita: &c" + (item.getSellPrice() >= 0 ? economy.format(item.getSellPrice()) + currency : "Disabilitato"))
        )));
        gui.setItem(15, makeIcon(Material.LIME_CONCRETE, color("&a&lAcquisto +1" + currency), Collections.<String>emptyList()));
        gui.setItem(16, makeIcon(Material.GREEN_CONCRETE, color("&a&lAcquisto +10" + currency), Collections.<String>emptyList()));

        // Riga 2: Prezzo Vendita (Slots 19-25)
        gui.setItem(19, makeIcon(Material.RED_CONCRETE, color("&c&lVendita -10" + currency), Collections.<String>emptyList()));
        gui.setItem(20, makeIcon(Material.ORANGE_CONCRETE, color("&c&lVendita -1" + currency), Collections.<String>emptyList()));
        gui.setItem(22, makeIcon(Material.NAME_TAG, color("&e&lScrivi Prezzi in Chat"), Arrays.asList(
                color("&aClick Sinistro: &fScrivi nuovo prezzo ACQUISTO"),
                color("&cClick Destro: &fScrivi nuovo prezzo VENDITA"),
                color("&7(Scrivi &e-1 &7per disabilitare)")
        )));
        gui.setItem(24, makeIcon(Material.LIME_CONCRETE, color("&a&lVendita +1" + currency), Collections.<String>emptyList()));
        gui.setItem(25, makeIcon(Material.GREEN_CONCRETE, color("&a&lVendita +10" + currency), Collections.<String>emptyList()));

        gui.setItem(31, makeIcon(Material.BARRIER, color("&c&lTorna alle Categorie"), Collections.<String>emptyList()));
        player.openInventory(gui);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof GuiHolder)) return;
        GuiHolder holder = (GuiHolder) event.getInventory().getHolder();
        GuiHolder.Type type = holder.getType();

        if (type != GuiHolder.Type.CONFIG_MAIN && type != GuiHolder.Type.CONFIG_OWNERS
                && type != GuiHolder.Type.CONFIG_DISCOUNT && type != GuiHolder.Type.CONFIG_ITEMS_CATS
                && type != GuiHolder.Type.CONFIG_ITEMS_LIST && type != GuiHolder.Type.CONFIG_ITEM_EDIT) {
            return;
        }

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();

        if (type == GuiHolder.Type.CONFIG_MAIN) {
            if (slot == 11) openOwnersMenu(player);
            else if (slot == 13) openDiscountMenu(player);
            else if (slot == 15) openItemCategoriesMenu(player);
            return;
        }

        if (type == GuiHolder.Type.CONFIG_OWNERS) {
            if (slot == 23) {
                openMainConfigMenu(player);
                return;
            }
            if (slot == 21) {
                player.closeInventory();
                pendingPrompts.put(player.getUniqueId(), new ChatPrompt("ADD_OWNER", null));
                player.sendMessage(color("&eScrivi in chat il nome esatto del giocatore da aggiungere come &4Owner &7(oppure &cannulla&7):"));
                return;
            }
            if (slot >= 10 && slot <= 16 && event.getCurrentItem() != null && event.getCurrentItem().getType() == Material.PLAYER_HEAD && event.getCurrentItem().getItemMeta() != null) {
                String targetOwner = ChatColor.stripColor(event.getCurrentItem().getItemMeta().getDisplayName());
                List<String> owners = getOwnerList();
                if (owners.size() <= 1) {
                    player.sendMessage(color("&cNon puoi rimuovere l'ultimo Owner rimasto!"));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                    return;
                }
                for (int i = 0; i < owners.size(); i++) {
                    if (owners.get(i).equalsIgnoreCase(targetOwner)) {
                        owners.remove(i);
                        break;
                    }
                }
                saveOwnerList(owners);
                player.sendMessage(color("&cHai rimosso &e" + targetOwner + " &cdalla lista Owners."));
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                openOwnersMenu(player);
            }
            return;
        }

        if (type == GuiHolder.Type.CONFIG_DISCOUNT) {
            double current = shop.getDiscountPercent();
            if (slot == 10) setGlobalDiscount(player, 0.0);
            else if (slot == 11) setGlobalDiscount(player, 10.0);
            else if (slot == 12) setGlobalDiscount(player, 20.0);
            else if (slot == 13) setGlobalDiscount(player, 25.0);
            else if (slot == 14) setGlobalDiscount(player, 50.0);
            else if (slot == 15) setGlobalDiscount(player, 75.0);
            else if (slot == 20) setGlobalDiscount(player, current - 5.0);
            else if (slot == 24) setGlobalDiscount(player, current + 5.0);
            else if (slot == 26) openMainConfigMenu(player);
            return;
        }

        if (type == GuiHolder.Type.CONFIG_ITEMS_CATS) {
            if (slot == 26) {
                openMainConfigMenu(player);
                return;
            }
            if (slot == 22) {
                player.closeInventory();
                pendingPrompts.put(player.getUniqueId(), new ChatPrompt("SEARCH_ITEM", null));
                player.sendMessage(color("&eScrivi in chat il nome dell'oggetto di cui vuoi modificare il prezzo &7(oppure &cannulla&7):"));
                return;
            }
            for (ShopManager.CategoryInfo cat : shop.getCategories()) {
                if (cat.slot == slot) {
                    openItemListForEdit(player, cat.id, 0);
                    return;
                }
            }
            return;
        }

        if (type == GuiHolder.Type.CONFIG_ITEMS_LIST) {
            if (slot == 45 && event.getCurrentItem() != null && event.getCurrentItem().getType() == Material.ARROW) {
                openItemListForEdit(player, holder.getExtra(), holder.getPage() - 1);
                return;
            }
            if (slot == 48) {
                openItemCategoriesMenu(player);
                return;
            }
            if (slot == 49) {
                player.closeInventory();
                pendingPrompts.put(player.getUniqueId(), new ChatPrompt("SEARCH_ITEM", null));
                player.sendMessage(color("&eScrivi in chat il nome dell'oggetto di cui vuoi modificare il prezzo &7(oppure &cannulla&7):"));
                return;
            }
            if (slot == 53 && event.getCurrentItem() != null && event.getCurrentItem().getType() == Material.ARROW) {
                openItemListForEdit(player, holder.getExtra(), holder.getPage() + 1);
                return;
            }
            if (slot >= 0 && slot < 45) {
                List<ShopManager.ShopItem> slice = activeConfigItems.get(player.getUniqueId());
                if (slice != null && slot < slice.size()) {
                    openSingleItemEditor(player, slice.get(slot).getMaterial());
                }
            }
            return;
        }

        if (type == GuiHolder.Type.CONFIG_ITEM_EDIT) {
            if (slot == 31) {
                openItemCategoriesMenu(player);
                return;
            }
            Material mat = Material.matchMaterial(holder.getExtra());
            if (mat == null) return;
            ShopManager.ShopItem item = shop.getItemByMaterial(mat);
            if (item == null) return;

            double buy = item.getBuyPrice();
            double sell = item.getSellPrice();

            if (slot == 10) shop.updateItemPrices(mat, Math.max(0.0, buy - 10.0), sell);
            else if (slot == 11) shop.updateItemPrices(mat, Math.max(0.0, buy - 1.0), sell);
            else if (slot == 15) shop.updateItemPrices(mat, Math.max(0.0, buy) + 1.0, sell);
            else if (slot == 16) shop.updateItemPrices(mat, Math.max(0.0, buy) + 10.0, sell);
            else if (slot == 19) shop.updateItemPrices(mat, buy, Math.max(0.0, sell - 10.0));
            else if (slot == 20) shop.updateItemPrices(mat, buy, Math.max(0.0, sell - 1.0));
            else if (slot == 24) shop.updateItemPrices(mat, buy, Math.max(0.0, sell) + 1.0);
            else if (slot == 25) shop.updateItemPrices(mat, buy, Math.max(0.0, sell) + 10.0);
            else if (slot == 22) {
                player.closeInventory();
                if (event.isRightClick()) {
                    pendingPrompts.put(player.getUniqueId(), new ChatPrompt("SET_SELL_PRICE", mat));
                    player.sendMessage(color("&eScrivi in chat il nuovo prezzo di &cVENDITA &eper &b" + mat.name() + " &7(oppure &e-1 &7per disabilitare):"));
                } else {
                    pendingPrompts.put(player.getUniqueId(), new ChatPrompt("SET_BUY_PRICE", mat));
                    player.sendMessage(color("&eScrivi in chat il nuovo prezzo di &aACQUISTO &eper &b" + mat.name() + " &7(oppure &e-1 &7per disabilitare):"));
                }
                return;
            } else {
                return;
            }

            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.3f);
            openSingleItemEditor(player, mat);
        }
    }

    @EventHandler
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        final Player player = event.getPlayer();
        final ChatPrompt prompt = pendingPrompts.remove(player.getUniqueId());
        if (prompt == null) return;

        event.setCancelled(true);
        final String msg = event.getMessage().trim();

        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                if (msg.equalsIgnoreCase("annulla") || msg.equalsIgnoreCase("cancel")) {
                    player.sendMessage(color("&cOperazione annullata."));
                    return;
                }

                if (prompt.type.equals("ADD_OWNER")) {
                    List<String> owners = getOwnerList();
                    if (containsIgnoreCase(owners, msg)) {
                        player.sendMessage(color("&cQuesto giocatore è già nella lista Owners!"));
                    } else {
                        owners.add(msg);
                        saveOwnerList(owners);
                        player.sendMessage(color("&aHai aggiunto &e" + msg + " &acome Owner del server!"));
                    }
                    openOwnersMenu(player);
                } else if (prompt.type.equals("SEARCH_ITEM")) {
                    List<ShopManager.ShopItem> results = shop.searchItems(msg);
                    if (results.isEmpty()) {
                        player.sendMessage(color("&cNessun oggetto trovato per &e" + msg + "&c."));
                    } else {
                        openSingleItemEditor(player, results.get(0).getMaterial());
                    }
                } else if (prompt.type.equals("SET_BUY_PRICE") || prompt.type.equals("SET_SELL_PRICE")) {
                    double val;
                    try {
                        val = Double.parseDouble(msg);
                    } catch (NumberFormatException e) {
                        player.sendMessage(color("&cInserisci un numero valido (es. 25.5 oppure -1)."));
                        return;
                    }
                    ShopManager.ShopItem item = shop.getItemByMaterial(prompt.targetMaterial);
                    if (item == null) return;
                    if (prompt.type.equals("SET_BUY_PRICE")) {
                        shop.updateItemPrices(prompt.targetMaterial, val, item.getSellPrice());
                    } else {
                        shop.updateItemPrices(prompt.targetMaterial, item.getBuyPrice(), val);
                    }
                    player.sendMessage(color("&aPrezzo aggiornato con successo per &e" + prompt.targetMaterial.name() + "&a!"));
                    openSingleItemEditor(player, prompt.targetMaterial);
                }
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingPrompts.remove(event.getPlayer().getUniqueId());
        activeConfigItems.remove(event.getPlayer().getUniqueId());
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
