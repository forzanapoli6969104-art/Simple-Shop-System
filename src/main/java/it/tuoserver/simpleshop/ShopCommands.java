package it.tuoserver.simpleshop;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ShopCommands implements CommandExecutor, TabCompleter {

    private final SimpleShop plugin;
    private final EconomyManager economy;
    private final ShopManager shop;
    private final RankClanManager rankClanManager;
    private final KitDailyManager kitDailyManager;

    public ShopCommands(SimpleShop plugin, EconomyManager economy, ShopManager shop,
                        RankClanManager rankClanManager, KitDailyManager kitDailyManager) {
        this.plugin = plugin;
        this.economy = economy;
        this.shop = shop;
        this.rankClanManager = rankClanManager;
        this.kitDailyManager = kitDailyManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase();
        String currency = plugin.getConfig().getString("valuta", "$");

        switch (cmd) {
            case "shop":
                if (!(sender instanceof Player)) {
                    sender.sendMessage(shop.getMessage("solo-giocatori"));
                    return true;
                }
                Player shopPlayer = (Player) sender;
                if (args.length > 0) {
                    StringBuilder query = new StringBuilder();
                    for (int i = 0; i < args.length; i++) {
                        query.append(args[i]);
                        if (i < args.length - 1) query.append(" ");
                    }
                    shop.openSearchResults(shopPlayer, query.toString(), 0);
                } else {
                    shop.openCategoriesMenu(shopPlayer);
                }
                return true;

            case "sell":
                if (!(sender instanceof Player)) {
                    sender.sendMessage(shop.getMessage("solo-giocatori"));
                    return true;
                }
                Player seller = (Player) sender;

                if (args.length > 0 && args[0].equalsIgnoreCase("hand")) {
                    ItemStack handItem = seller.getInventory().getItemInMainHand();
                    if (handItem == null || handItem.getType().isAir()) {
                        seller.sendMessage(shop.getMessage("sell-mano-vuota"));
                        return true;
                    }
                    if (handItem.hasItemMeta()) {
                        seller.sendMessage(shop.getMessage("sell-custom-bloccato"));
                        return true;
                    }
                    ShopManager.ShopItem itemInfo = shop.getItemByMaterial(handItem.getType());
                    double unitSell = itemInfo != null ? shop.getEffectiveSellPrice(itemInfo) : -1;
                    if (itemInfo == null || unitSell <= 0) {
                        seller.sendMessage(shop.getMessage("vendita-disabilitata"));
                        return true;
                    }
                    int qty = handItem.getAmount();
                    double gain = Math.round(unitSell * qty * 100.0) / 100.0;
                    seller.getInventory().setItemInMainHand(null);
                    economy.addBalance(seller.getUniqueId(), gain);
                    rankClanManager.updateAllPlayersVisuals();

                    seller.sendMessage(shop.getMessage("vendita-riuscita")
                            .replace("{quantita}", String.valueOf(qty))
                            .replace("{oggetto}", shop.color(itemInfo.getDisplayName()))
                            .replace("{prezzo}", economy.format(gain))
                            .replace("{valuta}", currency));
                    seller.playSound(seller.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
                    return true;
                }

                int totalSold = 0;
                double totalEarned = 0.0;

                for (int i = 0; i < 36; i++) {
                    ItemStack invItem = seller.getInventory().getItem(i);
                    if (invItem == null || invItem.getType().isAir() || invItem.hasItemMeta()) continue;

                    ShopManager.ShopItem itemInfo = shop.getItemByMaterial(invItem.getType());
                    double unitSell = itemInfo != null ? shop.getEffectiveSellPrice(itemInfo) : -1;
                    if (itemInfo == null || unitSell <= 0) continue;

                    int amt = invItem.getAmount();
                    totalSold += amt;
                    totalEarned += unitSell * amt;
                    seller.getInventory().setItem(i, null);
                }

                if (totalSold == 0) {
                    seller.sendMessage(shop.getMessage("sell-vuoto"));
                    seller.playSound(seller.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                    return true;
                }

                totalEarned = Math.round(totalEarned * 100.0) / 100.0;
                economy.addBalance(seller.getUniqueId(), totalEarned);
                rankClanManager.updateAllPlayersVisuals();
                seller.sendMessage(shop.getMessage("sell-riuscito")
                        .replace("{quantita}", String.valueOf(totalSold))
                        .replace("{prezzo}", economy.format(totalEarned))
                        .replace("{valuta}", currency));
                seller.playSound(seller.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
                return true;

            case "shopreload":
                if (!sender.hasPermission("simpleshop.admin")) {
                    sender.sendMessage(shop.getMessage("nessun-permesso"));
                    return true;
                }
                plugin.reloadConfig();
                shop.reloadItems();
                rankClanManager.reload();
                kitDailyManager.reload();
                rankClanManager.updateAllPlayersVisuals();
                sender.sendMessage(shop.getMessage("reload"));
                return true;

            case "soldi":
                if (args.length == 0) {
                    if (!(sender instanceof Player)) {
                        sender.sendMessage(shop.getMessage("solo-giocatori"));
                        return true;
                    }
                    Player player = (Player) sender;
                    double bal = economy.getBalance(player.getUniqueId());
                    sender.sendMessage(shop.getMessage("saldo-personale")
                            .replace("{soldi}", economy.format(bal))
                            .replace("{valuta}", currency));
                    return true;
                }

                @SuppressWarnings("deprecation")
                OfflinePlayer targetBal = Bukkit.getOfflinePlayer(args[0]);
                if (!targetBal.hasPlayedBefore() && !targetBal.isOnline()) {
                    sender.sendMessage(shop.getMessage("giocatore-non-trovato"));
                    return true;
                }
                double bal = economy.getBalance(targetBal.getUniqueId());
                sender.sendMessage(shop.getMessage("saldo-altro")
                        .replace("{giocatore}", targetBal.getName() != null ? targetBal.getName() : args[0])
                        .replace("{soldi}", economy.format(bal))
                        .replace("{valuta}", currency));
                return true;

            case "paga":
                if (!(sender instanceof Player)) {
                    sender.sendMessage(shop.getMessage("solo-giocatori"));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage("§cUso corretto: /paga <giocatore> <importo>");
                    return true;
                }
                Player payer = (Player) sender;
                Player receiver = Bukkit.getPlayerExact(args[0]);
                if (receiver == null) {
                    payer.sendMessage(shop.getMessage("giocatore-non-trovato"));
                    return true;
                }
                if (receiver.getUniqueId().equals(payer.getUniqueId())) {
                    payer.sendMessage(shop.getMessage("pagamento-se-stesso"));
                    return true;
                }

                double payAmount;
                try {
                    payAmount = Double.parseDouble(args[1]);
                } catch (NumberFormatException e) {
                    payer.sendMessage(shop.getMessage("importo-non-valido"));
                    return true;
                }
                if (payAmount <= 0) {
                    payer.sendMessage(shop.getMessage("importo-non-valido"));
                    return true;
                }

                if (!economy.removeBalance(payer.getUniqueId(), payAmount)) {
                    payer.sendMessage(shop.getMessage("soldi-insufficienti")
                            .replace("{prezzo}", economy.format(payAmount))
                            .replace("{valuta}", currency));
                    return true;
                }

                economy.addBalance(receiver.getUniqueId(), payAmount);
                rankClanManager.updateAllPlayersVisuals();
                payer.sendMessage(shop.getMessage("pagamento-inviato")
                        .replace("{importo}", economy.format(payAmount))
                        .replace("{valuta}", currency)
                        .replace("{giocatore}", receiver.getName()));
                receiver.sendMessage(shop.getMessage("pagamento-ricevuto")
                        .replace("{importo}", economy.format(payAmount))
                        .replace("{valuta}", currency)
                        .replace("{giocatore}", payer.getName()));
                return true;

            case "eco":
                if (!sender.hasPermission("simpleshop.admin")) {
                    sender.sendMessage(shop.getMessage("nessun-permesso"));
                    return true;
                }
                if (args.length < 3) {
                    sender.sendMessage("§cUso corretto: /eco <give|take|set> <giocatore> <importo>");
                    return true;
                }

                String action = args[0].toLowerCase();
                @SuppressWarnings("deprecation")
                OfflinePlayer targetEco = Bukkit.getOfflinePlayer(args[1]);
                if (!targetEco.hasPlayedBefore() && !targetEco.isOnline()) {
                    sender.sendMessage(shop.getMessage("giocatore-non-trovato"));
                    return true;
                }

                double ecoAmount;
                try {
                    ecoAmount = Double.parseDouble(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(shop.getMessage("importo-non-valido"));
                    return true;
                }
                if (ecoAmount < 0) {
                    sender.sendMessage(shop.getMessage("importo-non-valido"));
                    return true;
                }

                switch (action) {
                    case "give":
                        economy.addBalance(targetEco.getUniqueId(), ecoAmount);
                        break;
                    case "take":
                        economy.setBalance(targetEco.getUniqueId(), economy.getBalance(targetEco.getUniqueId()) - ecoAmount);
                        break;
                    case "set":
                        economy.setBalance(targetEco.getUniqueId(), ecoAmount);
                        break;
                    default:
                        sender.sendMessage("§cAzione non valida! Usa: give, take oppure set.");
                        return true;
                }

                rankClanManager.updateAllPlayersVisuals();
                double updated = economy.getBalance(targetEco.getUniqueId());
                sender.sendMessage(shop.getMessage("eco-aggiornato")
                        .replace("{giocatore}", targetEco.getName() != null ? targetEco.getName() : args[1])
                        .replace("{soldi}", economy.format(updated))
                        .replace("{valuta}", currency));
                return true;
        }
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> suggestions = new ArrayList<>();
        String cmd = command.getName().toLowerCase();

        if (cmd.equals("sell") && args.length == 1) {
            for (String sub : Arrays.asList("all", "hand")) {
                if (sub.startsWith(args[0].toLowerCase())) suggestions.add(sub);
            }
        } else if (cmd.equals("eco")) {
            if (args.length == 1) {
                for (String sub : Arrays.asList("give", "take", "set")) {
                    if (sub.startsWith(args[0].toLowerCase())) suggestions.add(sub);
                }
            } else if (args.length == 2) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getName().toLowerCase().startsWith(args[1].toLowerCase())) suggestions.add(p.getName());
                }
            }
        } else if (cmd.equals("paga") && args.length == 1) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase().startsWith(args[0].toLowerCase())) suggestions.add(p.getName());
            }
        }
        return suggestions;
    }
}
