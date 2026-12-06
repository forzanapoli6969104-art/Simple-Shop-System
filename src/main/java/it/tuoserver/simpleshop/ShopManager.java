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
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class ShopManager implements Listener {

    public static class ShopItem {
        private final Material material;
        private final String category;
        private final String displayName;
        private final double buyPrice;
        private final double sellPrice;

        public ShopItem(Material material, String category, String displayName, double buyPrice, double sellPrice) {
            this.material = material;
            this.category = category;
            this.displayName = displayName;
            this.buyPrice = buyPrice;
            this.sellPrice = sellPrice;
        }

        public Material getMaterial() {
            return material;
        }

        public String getCategory() {
            return category;
        }

        public String getDisplayName() {
            return displayName;
        }

        public double getBuyPrice() {
            return buyPrice;
        }

        public double getSellPrice() {
            return sellPrice;
        }
    }

    public static class CategoryInfo {
        public final String id;
        public final String name;
        public final Material icon;
        public final int slot;

        public CategoryInfo(String id, String name, Material icon, int slot) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.slot = slot;
        }
    }

    private final SimpleShop plugin;
    private final EconomyManager economy;
    private final File itemsFile;
    private FileConfiguration itemsConfig;

    private final Map<String, CategoryInfo> categories = new LinkedHashMap<>();
    private final Map<Material, ShopItem> itemsByMaterial = new HashMap<>();
    private final Map<String, List<ShopItem>> itemsByCategory = new HashMap<>();
    private final Map<UUID, List<ShopItem>> activePageItems = new HashMap<>();
    private final Set<UUID> searchingPlayers = new HashSet<>();

    public ShopManager(SimpleShop plugin, EconomyManager economy) {
        this.plugin = plugin;
        this.economy = economy;
        this.itemsFile = new File(plugin.getDataFolder(), "items.yml");

        registerCategories();
        loadOrGenerateItems();
    }

    private void registerCategories() {
        categories.clear();
        categories.put("blocchi", new CategoryInfo("blocchi", "&6&lBlocchi", Material.GRASS_BLOCK, 10));
        categories.put("minerali", new CategoryInfo("minerali", "&b&lMinerali e Gemme", Material.DIAMOND, 11));
        categories.put("cibo", new CategoryInfo("cibo", "&a&lCibo e Agricoltura", Material.COOKED_BEEF, 12));
        categories.put("combattimento", new CategoryInfo("combattimento", "&c&lCombattimento e Armature", Material.DIAMOND_SWORD, 13));
        categories.put("attrezzi", new CategoryInfo("attrezzi", "&e&lAttrezzi", Material.DIAMOND_PICKAXE, 14));
        categories.put("redstone", new CategoryInfo("redstone", "&4&lRedstone e Trasporti", Material.REDSTONE, 15));
        categories.put("nether_end", new CategoryInfo("nether_end", "&5&lNether ed End", Material.OBSIDIAN, 16));
        categories.put("varie", new CategoryInfo("varie", "&d&lDecorazioni e Varie", Material.PAINTING, 21));
    }

    public Collection<CategoryInfo> getCategories() {
        return categories.values();
    }

    public CategoryInfo getCategory(String id) {
        return categories.get(id);
    }

    public List<ShopItem> getItemsInCategory(String categoryId) {
        List<ShopItem> list = itemsByCategory.get(categoryId);
        return list != null ? list : Collections.<ShopItem>emptyList();
    }

    public List<ShopItem> searchItems(String query) {
        String lower = query.toLowerCase().trim();
        List<ShopItem> matches = new ArrayList<>();
        for (ShopItem item : itemsByMaterial.values()) {
            String strippedName = ChatColor.stripColor(color(item.getDisplayName())).toLowerCase();
            String matName = item.getMaterial().name().toLowerCase().replace("_", " ");
            if (strippedName.contains(lower) || matName.contains(lower)) {
                matches.add(item);
            }
        }
        Collections.sort(matches, new Comparator<ShopItem>() {
            @Override
            public int compare(ShopItem a, ShopItem b) {
                return a.getMaterial().name().compareTo(b.getMaterial().name());
            }
        });
        return matches;
    }

    public double getDiscountPercent() {
        double raw = plugin.getConfig().getDouble("shop.sconto", 0.0);
        return Math.max(0.0, Math.min(95.0, raw));
    }

    public double getEffectiveBuyPrice(ShopItem item) {
        if (item.getBuyPrice() < 0) return -1;
        double discount = getDiscountPercent();
        if (discount <= 0) return item.getBuyPrice();
        double mult = 1.0 - (discount / 100.0);
        return Math.max(0.01, Math.round(item.getBuyPrice() * mult * 100.0) / 100.0);
    }

    public double getEffectiveSellPrice(ShopItem item) {
        if (item.getSellPrice() < 0) return -1;
        double effBuy = getEffectiveBuyPrice(item);
        if (effBuy > 0 && item.getSellPrice() > effBuy) {
            return Math.max(0.01, Math.round(effBuy * 0.9 * 100.0) / 100.0);
        }
        return item.getSellPrice();
    }

    public void updateItemPrices(Material mat, double newBuyPrice, double newSellPrice) {
        String path = "items." + mat.name();
        itemsConfig.set(path + ".prezzo-acquisto", newBuyPrice);
        itemsConfig.set(path + ".prezzo-vendita", newSellPrice);
        try {
            itemsConfig.save(itemsFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Errore nel salvataggio del prezzo in items.yml!");
        }
        loadOrGenerateItems();
    }

    public void reloadItems() {
        loadOrGenerateItems();
    }

    private void loadOrGenerateItems() {
        if (!itemsFile.exists()) {
            generateDefaultItemsFile();
        }
        this.itemsConfig = YamlConfiguration.loadConfiguration(itemsFile);

        itemsByMaterial.clear();
        itemsByCategory.clear();
        for (String catId : categories.keySet()) {
            itemsByCategory.put(catId, new ArrayList<ShopItem>());
        }

        ConfigurationSection section = itemsConfig.getConfigurationSection("items");
        if (section == null) return;

        for (String key : section.getKeys(false)) {
            Material mat = Material.matchMaterial(key);
            if (mat == null || !mat.isItem()) continue;

            ConfigurationSection itemSec = section.getConfigurationSection(key);
            if (itemSec == null) continue;

            String cat = itemSec.getString("categoria", "varie");
            if (!categories.containsKey(cat)) cat = "varie";

            String name = itemSec.getString("nome", formatMaterialName(mat));
            double buy = itemSec.getDouble("prezzo-acquisto", -1);
            double sell = itemSec.getDouble("prezzo-vendita", -1);

            ShopItem shopItem = new ShopItem(mat, cat, name, buy, sell);
            itemsByMaterial.put(mat, shopItem);
            itemsByCategory.get(cat).add(shopItem);
        }

        for (List<ShopItem> list : itemsByCategory.values()) {
            Collections.sort(list, new Comparator<ShopItem>() {
                @Override
                public int compare(ShopItem a, ShopItem b) {
                    return a.getMaterial().name().compareTo(b.getMaterial().name());
                }
            });
        }
    }

    private void generateDefaultItemsFile() {
        try {
            itemsFile.getParentFile().mkdirs();
            itemsFile.createNewFile();
        } catch (IOException e) {
            plugin.getLogger().severe("Impossibile creare items.yml!");
            return;
        }

        YamlConfiguration cfg = new YamlConfiguration();
        Set<String> excluded = new HashSet<>(Arrays.asList(
                "AIR", "CAVE_AIR", "VOID_AIR", "BEDROCK", "BARRIER", "LIGHT",
                "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK",
                "COMMAND_BLOCK_MINECART", "STRUCTURE_BLOCK", "STRUCTURE_VOID",
                "JIGSAW", "DEBUG_STICK", "KNOWLEDGE_BOOK", "SPAWNER", "TRIAL_SPAWNER",
                "VAULT", "REINFORCED_DEEPSLATE", "BUDDING_AMETHYST", "FROGSPAWN",
                "END_PORTAL_FRAME", "PETRIFIED_OAK_SLAB", "FARMLAND",
                "GRASS_PATH", "DIRT_PATH", "CHORUS_PLANT", "DRAGON_EGG",
                "TEST_BLOCK", "TEST_INSTANCE_BLOCK",
                "POTION", "SPLASH_POTION", "LINGERING_POTION", "OMINOUS_BOTTLE",
                "TIPPED_ARROW", "FILLED_MAP", "WRITTEN_BOOK", "ENCHANTED_BOOK"
        ));

        for (Material mat : Material.values()) {
            if (!mat.isItem()) continue;
            String name = mat.name();
            if (name.startsWith("LEGACY_") || excluded.contains(name)) continue;
            if (name.endsWith("_SPAWN_EGG") || name.startsWith("INFESTED_")) continue;

            String category = categorizeMaterial(mat);
            double buyPrice = calculateDefaultBuyPrice(mat, category);
            double sellPrice = buyPrice > 0 ? Math.max(0.5, Math.round((buyPrice * 0.4) * 100.0) / 100.0) : -1;

            String path = "items." + name;
            cfg.set(path + ".categoria", category);
            cfg.set(path + ".nome", "&f" + formatMaterialName(mat));
            cfg.set(path + ".prezzo-acquisto", buyPrice);
            cfg.set(path + ".prezzo-vendita", sellPrice);
        }

        try {
            cfg.save(itemsFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Errore nel salvataggio di items.yml!");
        }
    }

    private String categorizeMaterial(Material mat) {
        String n = mat.name();

        if (n.endsWith("_SWORD") || n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE")
                || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS") || n.endsWith("_SPEAR")
                || n.equals("MACE") || n.equals("BOW") || n.equals("CROSSBOW")
                || n.equals("SHIELD") || n.equals("TRIDENT") || n.equals("ARROW")
                || n.equals("SPECTRAL_ARROW") || n.equals("TOTEM_OF_UNDYING")
                || n.equals("WIND_CHARGE") || n.equals("WOLF_ARMOR")
                || n.endsWith("_HORSE_ARMOR") || n.endsWith("_NAUTILUS_ARMOR")) {
            return "combattimento";
        }

        if (n.endsWith("_PICKAXE") || n.endsWith("_AXE") || n.endsWith("_SHOVEL")
                || n.endsWith("_HOE") || n.equals("FISHING_ROD") || n.equals("FLINT_AND_STEEL")
                || n.equals("SHEARS") || n.equals("COMPASS") || n.equals("RECOVERY_COMPASS")
                || n.equals("CLOCK") || n.equals("SPYGLASS") || n.equals("BRUSH")
                || n.equals("GOAT_HORN") || n.equals("LEAD") || n.equals("NAME_TAG")
                || n.equals("SADDLE") || n.equals("ELYTRA") || n.endsWith("BUCKET")
                || n.endsWith("_ON_A_STICK") || n.endsWith("BUNDLE") || n.endsWith("_HARNESS")) {
            return "attrezzi";
        }

        if (n.endsWith("_ORE") || n.startsWith("RAW_") || n.equals("DIAMOND") || n.equals("DIAMOND_BLOCK")
                || n.equals("EMERALD") || n.equals("EMERALD_BLOCK") || n.equals("IRON_INGOT")
                || n.equals("IRON_BLOCK") || n.equals("IRON_NUGGET") || n.equals("GOLD_INGOT")
                || n.equals("GOLD_BLOCK") || n.equals("GOLD_NUGGET") || n.equals("COPPER_INGOT")
                || n.equals("COPPER_NUGGET") || n.equals("COPPER_BLOCK") || n.equals("WAXED_COPPER_BLOCK")
                || n.equals("NETHERITE_INGOT") || n.equals("NETHERITE_BLOCK")
                || n.equals("NETHERITE_SCRAP") || n.equals("ANCIENT_DEBRIS")
                || n.equals("COAL") || n.equals("CHARCOAL") || n.equals("COAL_BLOCK")
                || n.equals("LAPIS_LAZULI") || n.equals("LAPIS_BLOCK") || n.equals("REDSTONE")
                || n.equals("REDSTONE_BLOCK") || n.equals("QUARTZ") || n.contains("QUARTZ_")
                || n.equals("AMETHYST_SHARD") || n.equals("AMETHYST_BLOCK") || n.equals("ECHO_SHARD")
                || n.equals("HEAVY_CORE") || n.equals("DISC_FRAGMENT_5") || n.equals("RESIN_CLUMP")
                || n.equals("RESIN_BRICK") || n.endsWith("_SMITHING_TEMPLATE")
                || n.equals("TRIAL_KEY") || n.equals("OMINOUS_TRIAL_KEY")
                || n.equals("HEART_OF_THE_SEA") || n.equals("NAUTILUS_SHELL")
                || n.equals("PRISMARINE_SHARD") || n.equals("PRISMARINE_CRYSTALS")
                || n.equals("PHANTOM_MEMBRANE") || n.endsWith("SCUTE")
                || n.equals("FLINT") || n.equals("CLAY_BALL") || n.equals("BRICK") || n.equals("NETHER_BRICK")) {
            return "minerali";
        }

        if (n.contains("REDSTONE") || n.contains("PISTON") || n.equals("REPEATER")
                || n.equals("COMPARATOR") || n.equals("OBSERVER") || n.equals("HOPPER")
                || n.equals("DROPPER") || n.equals("DISPENSER") || n.equals("CRAFTER")
                || n.contains("COPPER_BULB") || n.equals("LIGHTNING_ROD")
                || n.contains("SCULK_SENSOR") || n.equals("SCULK_SHRIEKER")
                || n.equals("LEVER") || n.equals("TRIPWIRE_HOOK") || n.equals("DAYLIGHT_DETECTOR")
                || n.equals("TARGET") || n.equals("LECTERN") || n.equals("NOTE_BLOCK")
                || n.equals("JUKEBOX") || n.equals("TNT") || n.endsWith("_BUTTON")
                || n.endsWith("_PRESSURE_PLATE") || n.endsWith("_DOOR") || n.endsWith("_TRAPDOOR")
                || n.endsWith("_FENCE_GATE") || n.endsWith("RAIL") || n.endsWith("_MINECART")
                || n.equals("MINECART") || n.endsWith("_BOAT") || n.endsWith("_CHEST_BOAT")
                || n.endsWith("_RAFT") || n.endsWith("_CHEST_RAFT")) {
            return "redstone";
        }

        if (mat.isEdible() || n.equals("WHEAT") || n.endsWith("_SEEDS") || n.equals("PITCHER_POD")
                || n.equals("COCOA_BEANS") || n.equals("SUGAR_CANE") || n.equals("CACTUS")
                || n.equals("BAMBOO") || n.equals("KELP") || n.equals("SEA_PICKLE")
                || n.equals("NETHER_WART") || n.equals("EGG") || n.equals("SUGAR")
                || n.equals("CAKE") || n.equals("HONEY_BOTTLE") || n.equals("HONEYCOMB")
                || n.equals("BONE_MEAL") || n.equals("HAY_BLOCK") || n.endsWith("_SAPLING")
                || n.endsWith("_PROPAGULE")) {
            return "cibo";
        }

        if (n.contains("NETHER") || n.contains("CRIMSON") || n.contains("WARPED")
                || n.contains("SOUL_") || n.contains("BLACKSTONE") || n.contains("BASALT")
                || n.contains("GLOWSTONE") || n.contains("MAGMA") || n.contains("BLAZE")
                || n.contains("GHAST") || n.contains("WITHER") || n.contains("ENDER")
                || n.contains("END_") || n.contains("PURPUR") || n.contains("CHORUS")
                || n.contains("SHULKER") || n.contains("OBSIDIAN") || n.equals("RESPAWN_ANCHOR")
                || n.equals("LODESTONE") || n.equals("SHROOMLIGHT") || n.equals("BREEZE_ROD")) {
            return "nether_end";
        }

        if (mat.isBlock()) {
            return "blocchi";
        }

        return "varie";
    }

    private double calculateDefaultBuyPrice(Material mat, String category) {
        String n = mat.name();

        if (n.equals("MACE")) return 6000.0;
        if (n.equals("HEAVY_CORE")) return 5000.0;
        if (n.equals("ELYTRA")) return 3000.0;
        if (n.equals("RECOVERY_COMPASS")) return 2600.0;
        if (n.equals("BEACON")) return 2500.0;
        if (n.equals("NETHER_STAR")) return 2000.0;
        if (n.equals("NETHERITE_UPGRADE_SMITHING_TEMPLATE")) return 1500.0;
        if (n.endsWith("_SMITHING_TEMPLATE")) return 500.0;
        if (n.equals("TOTEM_OF_UNDYING")) return 1000.0;
        if (n.equals("ENCHANTED_GOLDEN_APPLE")) return 800.0;
        if (n.equals("GOLDEN_APPLE")) return 80.0;
        if (n.equals("TRIDENT")) return 600.0;
        if (n.equals("HEART_OF_THE_SEA") || n.equals("CONDUIT")) return 750.0;
        if (n.equals("OMINOUS_TRIAL_KEY")) return 600.0;
        if (n.equals("TRIAL_KEY")) return 250.0;
        if (n.equals("ECHO_SHARD")) return 300.0;
        if (n.equals("NETHERITE_BLOCK")) return 7200.0;
        if (n.equals("NETHERITE_INGOT")) return 800.0;
        if (n.equals("ANCIENT_DEBRIS") || n.equals("NETHERITE_SCRAP")) return 200.0;
        if (n.equals("DIAMOND_BLOCK")) return 1350.0;
        if (n.equals("DIAMOND")) return 150.0;
        if (n.equals("EMERALD_BLOCK")) return 900.0;
        if (n.equals("EMERALD")) return 100.0;
        if (n.equals("GOLD_BLOCK")) return 225.0;
        if (n.equals("GOLD_INGOT") || n.equals("RAW_GOLD")) return 25.0;
        if (n.equals("IRON_BLOCK")) return 135.0;
        if (n.equals("IRON_INGOT") || n.equals("RAW_IRON")) return 15.0;
        if (n.equals("COPPER_BLOCK") || n.equals("WAXED_COPPER_BLOCK")) return 90.0;
        if (n.equals("COPPER_INGOT") || n.equals("RAW_COPPER")) return 10.0;
        if (n.equals("AMETHYST_BLOCK")) return 60.0;
        if (n.equals("AMETHYST_SHARD")) return 15.0;
        if (n.equals("COAL_BLOCK")) return 45.0;
        if (n.equals("COAL") || n.equals("CHARCOAL")) return 5.0;
        if (n.equals("LAPIS_BLOCK")) return 54.0;
        if (n.equals("LAPIS_LAZULI")) return 6.0;
        if (n.equals("REDSTONE_BLOCK")) return 45.0;
        if (n.equals("REDSTONE")) return 5.0;
        if (n.equals("QUARTZ_BLOCK")) return 32.0;
        if (n.equals("QUARTZ")) return 8.0;
        if (n.contains("SHULKER_BOX")) return 350.0;
        if (n.equals("SHULKER_SHELL")) return 150.0;
        if (n.equals("ENDER_PEARL")) return 60.0;
        if (n.equals("ENDER_EYE")) return 90.0;
        if (n.equals("BREEZE_ROD")) return 80.0;
        if (n.equals("WIND_CHARGE")) return 25.0;
        if (n.equals("BLAZE_ROD")) return 40.0;
        if (n.equals("BLAZE_POWDER")) return 22.0;
        if (n.contains("OBSIDIAN")) return 20.0;
        if (n.endsWith("BUNDLE")) return 50.0;
        if (n.equals("SPYGLASS") || n.equals("BRUSH")) return 40.0;
        if (n.equals("CRAFTER")) return 80.0;
        if (n.startsWith("MUSIC_DISC_")) return 120.0;

        if (category.equals("combattimento") || category.equals("attrezzi")) {
            if (n.startsWith("NETHERITE_")) return 1200.0;
            if (n.startsWith("DIAMOND_")) return 300.0;
            if (n.startsWith("GOLDEN_")) return 60.0;
            if (n.startsWith("CHAINMAIL_")) return 50.0;
            if (n.startsWith("IRON_")) return 45.0;
            if (n.startsWith("COPPER_")) return 25.0;
            if (n.startsWith("STONE_")) return 10.0;
            if (n.startsWith("WOODEN_") || n.startsWith("LEATHER_")) return 6.0;
            return 35.0;
        }

        if (category.equals("minerali")) return 20.0;
        if (category.equals("cibo")) return 5.0;
        if (category.equals("redstone")) return 12.0;
        if (category.equals("nether_end")) return 8.0;
        if (category.equals("blocchi")) return 2.0;
        return 10.0;
    }

    private String formatMaterialName(Material mat) {
        String[] parts = mat.name().toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            sb.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
            if (i < parts.length - 1) sb.append(" ");
        }
        return sb.toString();
    }

    public ShopItem getItemByMaterial(Material mat) {
        return itemsByMaterial.get(mat);
    }

    public void openCategoriesMenu(Player player) {
        String title = color(plugin.getConfig().getString("gui.titolo-categorie", "&8&lNegozio &8- &0Categorie"));
        Inventory gui = Bukkit.createInventory(new ShopHolder(ShopHolder.MenuType.CATEGORIES, null, 0, null), 27, title);

        ItemStack filler = makeIcon(Material.BLACK_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 0; i < 27; i++) {
            gui.setItem(i, filler);
        }

        for (CategoryInfo cat : categories.values()) {
            int count = itemsByCategory.get(cat.id).size();
            List<String> lore = Arrays.asList(
                    color("&7Oggetti disponibili: &e" + count),
                    "",
                    color("&aClick per aprire questa categoria")
            );
            gui.setItem(cat.slot, makeIcon(cat.icon, color(cat.name), lore));
        }

        double discount = getDiscountPercent();
        List<String> searchLore = new ArrayList<>();
        searchLore.add(color("&7Cerca tra tutti gli oggetti del server"));
        if (discount > 0) {
            searchLore.add(color("&6&lSCONTO ATTIVO: &a-" + economy.format(discount) + "% su tutto!"));
        }
        searchLore.add("");
        searchLore.add(color("&aClick per cercare in chat"));

        gui.setItem(22, makeIcon(Material.COMPASS, color("&e&lCerca Oggetto"), searchLore));

        player.openInventory(gui);
    }

    public void openCategoryPage(Player player, String categoryId, int page) {
        CategoryInfo cat = categories.get(categoryId);
        if (cat == null) {
            openCategoriesMenu(player);
            return;
        }

        List<ShopItem> allItems = itemsByCategory.get(categoryId);
        String rawTitle = plugin.getConfig().getString("gui.titolo-categoria", "&8&lNegozio &8- &0{categoria} &8(Pag. {pagina})")
                .replace("{categoria}", ChatColor.stripColor(color(cat.name)))
                .replace("{pagina}", String.valueOf(page + 1));

        openPaginatedList(player, allItems, ShopHolder.MenuType.ITEMS, categoryId, null, page, color(rawTitle));
    }

    public void openSearchResults(Player player, String query, int page) {
        List<ShopItem> matches = searchItems(query);
        if (matches.isEmpty()) {
            player.sendMessage(getMessage("cerca-nessun-risultato").replace("{ricerca}", query));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        String rawTitle = plugin.getConfig().getString("gui.titolo-ricerca", "&8&lRicerca: &0{ricerca} &8(Pag. {pagina})")
                .replace("{ricerca}", query)
                .replace("{pagina}", String.valueOf(page + 1));

        openPaginatedList(player, matches, ShopHolder.MenuType.SEARCH, null, query, page, color(rawTitle));
    }

    private void openPaginatedList(Player player, List<ShopItem> items, ShopHolder.MenuType type,
                                   String categoryId, String query, int page, String title) {
        int pageSize = 45;
        int totalPages = Math.max(1, (int) Math.ceil((double) items.size() / pageSize));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        Inventory gui = Bukkit.createInventory(new ShopHolder(type, categoryId, safePage, query), 54, title);
        String currency = plugin.getConfig().getString("valuta", "$");
        double discount = getDiscountPercent();

        int start = safePage * pageSize;
        int end = Math.min(start + pageSize, items.size());
        List<ShopItem> pageSlice = new ArrayList<>(items.subList(start, end));
        activePageItems.put(player.getUniqueId(), pageSlice);

        for (int i = 0; i < pageSlice.size(); i++) {
            ShopItem shopItem = pageSlice.get(i);
            ItemStack stack = new ItemStack(shopItem.getMaterial(), 1);
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(color(shopItem.getDisplayName()));
                List<String> lore = new ArrayList<>();
                int maxStack = shopItem.getMaterial().getMaxStackSize();
                double effBuy = getEffectiveBuyPrice(shopItem);
                double effSell = getEffectiveSellPrice(shopItem);

                if (effBuy >= 0) {
                    if (discount > 0 && effBuy < shopItem.getBuyPrice()) {
                        lore.add(color("&aClick Sinistro: &fCompra 1x per &8&m" + economy.format(shopItem.getBuyPrice()) + currency + "&r &e" + economy.format(effBuy) + currency + " &6(-" + economy.format(discount) + "%)"));
                    } else {
                        lore.add(color("&aClick Sinistro: &fCompra 1x per &e" + economy.format(effBuy) + currency));
                    }
                    if (maxStack > 1) {
                        lore.add(color("&aShift + Click Sinistro: &fCompra " + maxStack + "x per &e" + economy.format(effBuy * maxStack) + currency));
                    }
                } else {
                    lore.add(color("&8Acquisto disabilitato"));
                }

                if (effSell >= 0) {
                    lore.add(color("&cClick Destro: &fVendi 1x per &e" + economy.format(effSell) + currency));
                    if (maxStack > 1) {
                        lore.add(color("&cShift + Click Destro: &fVendi " + maxStack + "x per &e" + economy.format(effSell * maxStack) + currency));
                    }
                } else {
                    lore.add(color("&8Vendita disabilitata"));
                }

                meta.setLore(lore);
                stack.setItemMeta(meta);
            }
            gui.setItem(i, stack);
        }

        ItemStack barFiller = makeIcon(Material.GRAY_STAINED_GLASS_PANE, " ", Collections.<String>emptyList());
        for (int i = 45; i < 54; i++) {
            gui.setItem(i, barFiller);
        }

        if (safePage > 0) {
            gui.setItem(45, makeIcon(Material.ARROW, color("&e&l« Pagina Precedente"),
                    Collections.singletonList(color("&7Vai a pagina " + safePage))));
        }

        gui.setItem(48, makeIcon(Material.BARRIER, color("&c&lTorna alle Categorie"),
                Collections.singletonList(color("&7Torna al menu principale"))));

        gui.setItem(49, makeIcon(Material.COMPASS, color("&e&lCerca Oggetto"),
                Collections.singletonList(color("&7Cerca un altro oggetto in chat"))));

        if (safePage + 1 < totalPages) {
            gui.setItem(53, makeIcon(Material.ARROW, color("&e&lPagina Successiva »"),
                    Collections.singletonList(color("&7Vai a pagina " + (safePage + 2) + " di " + totalPages))));
        }

        player.openInventory(gui);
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

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ShopHolder)) return;
        event.setCancelled(true);

        if (event.getClickedInventory() == null || !(event.getClickedInventory().getHolder() instanceof ShopHolder)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player)) return;

        Player player = (Player) event.getWhoClicked();
        ShopHolder holder = (ShopHolder) event.getInventory().getHolder();
        int slot = event.getSlot();

        if (holder.getMenuType() == ShopHolder.MenuType.CATEGORIES) {
            if (slot == 22) {
                startChatSearch(player);
                return;
            }
            for (CategoryInfo cat : categories.values()) {
                if (cat.slot == slot) {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
                    openCategoryPage(player, cat.id, 0);
                    return;
                }
            }
            return;
        }

        if (slot == 45 && event.getCurrentItem() != null && event.getCurrentItem().getType() == Material.ARROW) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
            if (holder.getMenuType() == ShopHolder.MenuType.ITEMS) {
                openCategoryPage(player, holder.getCategoryId(), holder.getPage() - 1);
            } else {
                openSearchResults(player, holder.getSearchQuery(), holder.getPage() - 1);
            }
            return;
        }

        if (slot == 48) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
            openCategoriesMenu(player);
            return;
        }

        if (slot == 49) {
            startChatSearch(player);
            return;
        }

        if (slot == 53 && event.getCurrentItem() != null && event.getCurrentItem().getType() == Material.ARROW) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
            if (holder.getMenuType() == ShopHolder.MenuType.ITEMS) {
                openCategoryPage(player, holder.getCategoryId(), holder.getPage() + 1);
            } else {
                openSearchResults(player, holder.getSearchQuery(), holder.getPage() + 1);
            }
            return;
        }

        if (slot >= 0 && slot < 45) {
            List<ShopItem> pageItems = activePageItems.get(player.getUniqueId());
            if (pageItems == null || slot >= pageItems.size()) return;

            ShopItem shopItem = pageItems.get(slot);
            int amount = event.isShiftClick() ? shopItem.getMaterial().getMaxStackSize() : 1;
            String currency = plugin.getConfig().getString("valuta", "$");

            if (event.isLeftClick()) {
                handleBuy(player, shopItem, amount, currency);
            } else if (event.isRightClick()) {
                handleSell(player, shopItem, amount, currency);
            }
        }
    }

    private void startChatSearch(Player player) {
        player.closeInventory();
        searchingPlayers.add(player.getUniqueId());
        sendMessage(player, "cerca-prompt");
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
    }

    @EventHandler
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        final Player player = event.getPlayer();
        if (!searchingPlayers.remove(player.getUniqueId())) return;

        event.setCancelled(true);
        final String message = event.getMessage().trim();

        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                if (message.equalsIgnoreCase("annulla") || message.equalsIgnoreCase("cancel")) {
                    sendMessage(player, "cerca-annullata");
                    return;
                }
                openSearchResults(player, message, 0);
            }
        });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        searchingPlayers.remove(event.getPlayer().getUniqueId());
        activePageItems.remove(event.getPlayer().getUniqueId());
    }

    private void handleBuy(Player player, ShopItem shopItem, int amount, String currency) {
        double unitBuy = getEffectiveBuyPrice(shopItem);
        if (unitBuy < 0) {
            sendMessage(player, "acquisto-disabilitato");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        if (player.getInventory().firstEmpty() == -1) {
            sendMessage(player, "inventario-pieno");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        double totalCost = Math.round(unitBuy * amount * 100.0) / 100.0;
        if (!economy.removeBalance(player.getUniqueId(), totalCost)) {
            player.sendMessage(getMessage("soldi-insufficienti")
                    .replace("{prezzo}", economy.format(totalCost))
                    .replace("{valuta}", currency));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        player.getInventory().addItem(new ItemStack(shopItem.getMaterial(), amount));
        player.sendMessage(getMessage("acquisto-riuscito")
                .replace("{quantita}", String.valueOf(amount))
                .replace("{oggetto}", color(shopItem.getDisplayName()))
                .replace("{prezzo}", economy.format(totalCost))
                .replace("{valuta}", currency));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
    }

    private void handleSell(Player player, ShopItem shopItem, int amount, String currency) {
        double unitSell = getEffectiveSellPrice(shopItem);
        if (unitSell < 0) {
            sendMessage(player, "vendita-disabilitata");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        int available = countUnmodifiedItems(player.getInventory(), shopItem.getMaterial());
        if (available <= 0) {
            player.sendMessage(getMessage("oggetti-insufficienti")
                    .replace("{oggetto}", color(shopItem.getDisplayName())));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        int actualSellAmount = Math.min(amount, available);
        double totalGain = Math.round(unitSell * actualSellAmount * 100.0) / 100.0;

        removeUnmodifiedItems(player.getInventory(), shopItem.getMaterial(), actualSellAmount);
        economy.addBalance(player.getUniqueId(), totalGain);

        player.sendMessage(getMessage("vendita-riuscita")
                .replace("{quantita}", String.valueOf(actualSellAmount))
                .replace("{oggetto}", color(shopItem.getDisplayName()))
                .replace("{prezzo}", economy.format(totalGain))
                .replace("{valuta}", currency));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
    }

    private int countUnmodifiedItems(PlayerInventory inventory, Material type) {
        int count = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack item = inventory.getItem(i);
            if (item != null && item.getType() == type && !item.hasItemMeta()) {
                count += item.getAmount();
            }
        }
        return count;
    }

    private void removeUnmodifiedItems(PlayerInventory inventory, Material type, int amountToRemove) {
        int remaining = amountToRemove;
        for (int i = 0; i < 36; i++) {
            ItemStack item = inventory.getItem(i);
            if (item == null || item.getType() != type || item.hasItemMeta()) continue;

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

    public String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
