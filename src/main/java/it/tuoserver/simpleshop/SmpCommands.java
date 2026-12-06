package it.tuoserver.simpleshop;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class SmpCommands implements CommandExecutor, TabCompleter {

    private final SimpleShop plugin;
    private final RankClanManager rankClan;
    private final KitDailyManager kitDaily;
    private final AuctionManager auction;
    private final AdminSmpManager adminSmp;

    public SmpCommands(SimpleShop plugin, RankClanManager rankClan, KitDailyManager kitDaily,
                       AuctionManager auction, AdminSmpManager adminSmp) {
        this.plugin = plugin;
        this.rankClan = rankClan;
        this.kitDaily = kitDaily;
        this.auction = auction;
        this.adminSmp = adminSmp;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase();

        switch (cmd) {
            case "setrank":
                if (!sender.hasPermission("simpleshop.admin")) {
                    sender.sendMessage(color("&cSolo gli OP possono usare questo comando."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(color("&cUso: /setrank <giocatore> <rango>"));
                    return true;
                }
                @SuppressWarnings("deprecation")
                OfflinePlayer rankTarget = Bukkit.getOfflinePlayer(args[0]);
                if (!rankTarget.hasPlayedBefore() && !rankTarget.isOnline()) {
                    sender.sendMessage(color("&cGiocatore non trovato."));
                    return true;
                }
                if (!rankClan.rankExists(args[1])) {
                    sender.sendMessage(color("&cRango inesistente! Disponibili: &e" + rankClan.getRankIds()));
                    return true;
                }
                rankClan.setPlayerRank(rankTarget.getUniqueId(), args[1]);
                sender.sendMessage(color("&aHai impostato il rango di &e" + rankTarget.getName() + " &aa &e" + args[1] + "&a."));
                return true;

            case "createrank":
                if (!sender.hasPermission("simpleshop.admin")) {
                    sender.sendMessage(color("&cSolo gli OP possono creare ranghi."));
                    return true;
                }
                if (args.length < 3) {
                    sender.sendMessage(color("&cUso: /createrank <nome> <priorita 1-10> <prefisso_colorato>"));
                    return true;
                }
                int priority;
                try {
                    priority = Integer.parseInt(args[1]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(color("&cLa priorità deve essere un numero (es. 5)."));
                    return true;
                }
                StringBuilder rankPref = new StringBuilder();
                for (int i = 2; i < args.length; i++) {
                    rankPref.append(args[i]).append(i < args.length - 1 ? " " : "");
                }
                rankClan.createOrUpdateRank(args[0], priority, rankPref.toString());
                sender.sendMessage(color("&aRango &e" + args[0] + " &acreato con prefisso " + rankPref + "&a!"));
                return true;

            case "prefix":
            case "suffix":
                if (!sender.hasPermission("simpleshop.admin")) {
                    sender.sendMessage(color("&cSolo gli OP possono modificare prefissi e suffissi."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(color("&cUso: /" + cmd + " <set|clear> <giocatore> [testo_colorato]"));
                    return true;
                }
                @SuppressWarnings("deprecation")
                OfflinePlayer psTarget = Bukkit.getOfflinePlayer(args[1]);
                if (!psTarget.hasPlayedBefore() && !psTarget.isOnline()) {
                    sender.sendMessage(color("&cGiocatore non trovato."));
                    return true;
                }
                if (args[0].equalsIgnoreCase("clear")) {
                    if (cmd.equals("prefix")) rankClan.setCustomPrefix(psTarget.getUniqueId(), "");
                    else rankClan.setCustomSuffix(psTarget.getUniqueId(), "");
                    sender.sendMessage(color("&aRimosso " + cmd + " di &e" + psTarget.getName() + "&a."));
                    return true;
                }
                if (args[0].equalsIgnoreCase("set") && args.length >= 3) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 2; i < args.length; i++) {
                        sb.append(args[i]).append(i < args.length - 1 ? " " : "");
                    }
                    if (cmd.equals("prefix")) rankClan.setCustomPrefix(psTarget.getUniqueId(), sb.toString());
                    else rankClan.setCustomSuffix(psTarget.getUniqueId(), sb.toString());
                    sender.sendMessage(color("&aImpostato " + cmd + " di &e" + psTarget.getName() + " &aa: " + sb));
                    return true;
                }
                sender.sendMessage(color("&cUso: /" + cmd + " <set|clear> <giocatore> [testo]"));
                return true;

            case "clan":
                if (!(sender instanceof Player)) return true;
                Player p = (Player) sender;
                if (args.length == 0) {
                    p.sendMessage(color("&6&lComandi Clan: &e/clan create <tag> <nome> &7| &e/clan invite <player> &7| &e/clan accept &7| &e/clan leave &7| &e/clan kick <player> &7| &e/clan info &7| &e/cc <msg>"));
                    return true;
                }
                String sub = args[0].toLowerCase();
                String currentClan = rankClan.getPlayerClanId(p.getUniqueId());

                if (sub.equals("create")) {
                    if (!currentClan.isEmpty()) {
                        p.sendMessage(color("&cFai già parte di un clan! Esci prima con /clan leave."));
                        return true;
                    }
                    if (args.length < 3) {
                        p.sendMessage(color("&cUso: /clan create <TAG_2-5_LETTERE> <NomeClan>"));
                        return true;
                    }
                    if (rankClan.createClan(p, args[1], args[2])) {
                        p.sendMessage(color("&aHai fondato il clan &b" + args[2] + " &8[&e" + args[1] + "&8]&a!"));
                    } else {
                        p.sendMessage(color("&cTag non valida (2-5 lettere) o già esistente!"));
                    }
                    return true;
                }

                if (sub.equals("invite")) {
                    if (currentClan.isEmpty() || !rankClan.getClanOwner(currentClan).equals(p.getUniqueId().toString())) {
                        p.sendMessage(color("&cSolo il capo di un clan può invitare giocatori."));
                        return true;
                    }
                    if (args.length < 2) {
                        p.sendMessage(color("&cUso: /clan invite <giocatore>"));
                        return true;
                    }
                    Player invited = Bukkit.getPlayerExact(args[1]);
                    if (invited == null) {
                        p.sendMessage(color("&cGiocatore non online."));
                        return true;
                    }
                    rankClan.inviteToClan(invited.getUniqueId(), currentClan);
                    p.sendMessage(color("&aHai invitato &e" + invited.getName() + " &anel clan!"));
                    invited.sendMessage(color("&b" + p.getName() + " &ati ha invitato nel clan &e" + rankClan.getClanName(currentClan) + "&a! Scrivi &e/clan accept &aper entrare."));
                    return true;
                }

                if (sub.equals("accept")) {
                    if (!currentClan.isEmpty()) {
                        p.sendMessage(color("&cFai già parte di un clan."));
                        return true;
                    }
                    if (rankClan.acceptClanInvite(p)) {
                        p.sendMessage(color("&aSei entrato nel clan &b" + rankClan.getClanName(rankClan.getPlayerClanId(p.getUniqueId())) + "&a!"));
                    } else {
                        p.sendMessage(color("&cNon hai nessun invito valido."));
                    }
                    return true;
                }

                if (sub.equals("leave")) {
                    if (currentClan.isEmpty()) {
                        p.sendMessage(color("&cNon sei in nessun clan."));
                        return true;
                    }
                    if (rankClan.getClanOwner(currentClan).equals(p.getUniqueId().toString())) {
                        rankClan.disbandClan(currentClan);
                        p.sendMessage(color("&cEssendo il capo, il clan è stato sciolto."));
                    } else {
                        rankClan.removeMemberFromClan(p.getUniqueId(), currentClan);
                        p.sendMessage(color("&eSei uscito dal clan."));
                    }
                    return true;
                }

                if (sub.equals("kick")) {
                    if (currentClan.isEmpty() || !rankClan.getClanOwner(currentClan).equals(p.getUniqueId().toString())) {
                        p.sendMessage(color("&cSolo il capo del clan può espellere membri."));
                        return true;
                    }
                    if (args.length < 2) {
                        p.sendMessage(color("&cUso: /clan kick <giocatore>"));
                        return true;
                    }
                    @SuppressWarnings("deprecation")
                    OfflinePlayer kickTarget = Bukkit.getOfflinePlayer(args[1]);
                    if (!rankClan.getClanMembers(currentClan).contains(kickTarget.getUniqueId().toString())) {
                        p.sendMessage(color("&cQuesto giocatore non è nel tuo clan."));
                        return true;
                    }
                    rankClan.removeMemberFromClan(kickTarget.getUniqueId(), currentClan);
                    p.sendMessage(color("&aHai espulso &e" + kickTarget.getName() + " &adal clan."));
                    return true;
                }

                if (sub.equals("info")) {
                    if (currentClan.isEmpty()) {
                        p.sendMessage(color("&cNon sei in nessun clan."));
                        return true;
                    }
                    p.sendMessage(color("&6&l=== CLAN: " + rankClan.getClanName(currentClan) + " [" + rankClan.getClanTag(currentClan) + "] ==="));
                    p.sendMessage(color("&7Membri totali: &e" + rankClan.getClanMembers(currentClan).size()));
                    return true;
                }
                return true;

            case "cc":
                if (!(sender instanceof Player)) return true;
                Player ccPlayer = (Player) sender;
                String ccClan = rankClan.getPlayerClanId(ccPlayer.getUniqueId());
                if (ccClan.isEmpty()) {
                    ccPlayer.sendMessage(color("&cNon fai parte di nessun clan."));
                    return true;
                }
                if (args.length == 0) {
                    ccPlayer.sendMessage(color("&cUso: /cc <messaggio>"));
                    return true;
                }
                StringBuilder ccMsg = new StringBuilder();
                for (int i = 0; i < args.length; i++) ccMsg.append(args[i]).append(" ");
                String formattedCc = color("&b&l[CLAN] &e" + ccPlayer.getName() + "&8: &f" + ccMsg.toString().trim());
                for (String memberUuidStr : rankClan.getClanMembers(ccClan)) {
                    Player m = Bukkit.getPlayer(UUID.fromString(memberUuidStr));
                    if (m != null) m.sendMessage(formattedCc);
                }
                return true;

            case "kit":
                if (!(sender instanceof Player)) return true;
                Player kitPlayer = (Player) sender;
                if (args.length == 0) kitDaily.openKitGui(kitPlayer);
                else kitDaily.claimKit(kitPlayer, args[0]);
                return true;

            case "daily":
                if (!(sender instanceof Player)) return true;
                kitDaily.openDailyGui((Player) sender);
                return true;

            case "ah":
                if (!(sender instanceof Player)) return true;
                Player ahPlayer = (Player) sender;
                if (args.length >= 2 && args[0].equalsIgnoreCase("sell")) {
                    try {
                        double price = Double.parseDouble(args[1]);
                        auction.listHandItem(ahPlayer, price);
                    } catch (NumberFormatException e) {
                        ahPlayer.sendMessage(color("&cInserisci un prezzo valido! Esempio: /ah sell 250"));
                    }
                } else {
                    auction.openAuctionGui(ahPlayer, 0);
                }
                return true;

            case "admin":
                if (!(sender instanceof Player)) return true;
                adminSmp.openAdminMain((Player) sender);
                return true;

            case "stats":
                OfflinePlayer statTarget;
                if (args.length == 0) {
                    if (!(sender instanceof Player)) return true;
                    statTarget = (Player) sender;
                } else {
                    @SuppressWarnings("deprecation")
                    OfflinePlayer off = Bukkit.getOfflinePlayer(args[0]);
                    statTarget = off;
                }
                UUID sUuid = statTarget.getUniqueId();
                int kills = adminSmp.getKills(sUuid);
                int deaths = adminSmp.getDeaths(sUuid);
                double kd = deaths == 0 ? kills : Math.round(((double) kills / deaths) * 100.0) / 100.0;
                sender.sendMessage(color("&6&l=== STATISTICHE DI " + (statTarget.getName() != null ? statTarget.getName().toUpperCase() : args[0]) + " ==="));
                sender.sendMessage(color("&7Rango: " + rankClan.getPlayerRank(sUuid).getPrefix()));
                sender.sendMessage(color("&7Uccisioni: &c" + kills + " &8| &7Morti: &f" + deaths + " &8| &7K/D: &e" + kd));
                sender.sendMessage(color("&7Blocchi scavati: &a" + adminSmp.getBlocksBroken(sUuid)));
                return true;

            case "rules":
                for (String line : plugin.getConfig().getStringList("regole")) {
                    sender.sendMessage(color(line));
                }
                return true;

            case "setspawn":
                if (!(sender instanceof Player) || !sender.hasPermission("simpleshop.admin")) return true;
                adminSmp.setSpawn(((Player) sender).getLocation());
                sender.sendMessage(color("&aSpawn del server impostato!"));
                return true;

            case "spawn":
                if (!(sender instanceof Player)) return true;
                Location spawn = adminSmp.getSpawn();
                if (spawn == null) {
                    sender.sendMessage(color("&cLo spawn non è ancora stato impostato."));
                } else {
                    ((Player) sender).teleport(spawn);
                    sender.sendMessage(color("&aTeletrasportato allo spawn!"));
                }
                return true;

            case "sethome":
                if (!(sender instanceof Player)) return true;
                Player hp = (Player) sender;
                String hName = args.length > 0 ? args[0].toLowerCase() : "home";
                int maxHomes = rankClan.getPlayerRank(hp.getUniqueId()).getMaxHomes();
                Set<String> currentHomes = adminSmp.getHomeNames(hp.getUniqueId());
                if (!currentHomes.contains(hName) && currentHomes.size() >= maxHomes) {
                    hp.sendMessage(color("&cIl tuo rango permette massimo &e" + maxHomes + " &ccase!"));
                    return true;
                }
                adminSmp.setHome(hp.getUniqueId(), hName, hp.getLocation());
                hp.sendMessage(color("&aCasa &e" + hName + " &aimpostata!"));
                return true;

            case "home":
                if (!(sender instanceof Player)) return true;
                Player homePlayer = (Player) sender;
                String targetHome = args.length > 0 ? args[0].toLowerCase() : "home";
                Location homeLoc = adminSmp.getHome(homePlayer.getUniqueId(), targetHome);
                if (homeLoc == null) {
                    homePlayer.sendMessage(color("&cCasa non trovata! Le tue case: &e" + adminSmp.getHomeNames(homePlayer.getUniqueId())));
                } else {
                    homePlayer.teleport(homeLoc);
                    homePlayer.sendMessage(color("&aTeletrasportato a casa &e" + targetHome + "&a!"));
                }
                return true;

            case "delhome":
                if (!(sender instanceof Player)) return true;
                Player dhPlayer = (Player) sender;
                String delName = args.length > 0 ? args[0].toLowerCase() : "home";
                if (adminSmp.deleteHome(dhPlayer.getUniqueId(), delName)) {
                    dhPlayer.sendMessage(color("&aCasa &e" + delName + " &aeliminata."));
                } else {
                    dhPlayer.sendMessage(color("&cCasa non trovata."));
                }
                return true;

            case "tpa":
                if (!(sender instanceof Player) || args.length < 1) return true;
                Player tpaSender = (Player) sender;
                Player tpaTarget = Bukkit.getPlayerExact(args[0]);
                if (tpaTarget == null || tpaTarget.equals(tpaSender)) {
                    tpaSender.sendMessage(color("&cGiocatore non valido."));
                    return true;
                }
                adminSmp.sendTpa(tpaSender, tpaTarget);
                tpaSender.sendMessage(color("&aRichiesta di teletrasporto inviata a &e" + tpaTarget.getName() + "&a."));
                tpaTarget.sendMessage(color("&e" + tpaSender.getName() + " &avuole teletrasportarsi da te! Scrivi &e/tpaccept &ao &e/tpdeny&a."));
                return true;

            case "tpaccept":
                if (!(sender instanceof Player)) return true;
                Player accPlayer = (Player) sender;
                UUID reqUuid = adminSmp.getTpaRequester(accPlayer.getUniqueId());
                Player requester = reqUuid != null ? Bukkit.getPlayer(reqUuid) : null;
                if (requester == null) {
                    accPlayer.sendMessage(color("&cNessuna richiesta di teletrasporto in sospeso."));
                } else {
                    requester.teleport(accPlayer.getLocation());
                    requester.sendMessage(color("&aTeletrasportato da &e" + accPlayer.getName() + "&a!"));
                    accPlayer.sendMessage(color("&aHai accettato la richiesta di &e" + requester.getName() + "&a."));
                }
                return true;

            case "tpdeny":
                if (!(sender instanceof Player)) return true;
                adminSmp.getTpaRequester(((Player) sender).getUniqueId());
                sender.sendMessage(color("&cRichiesta di teletrasporto rifiutata."));
                return true;
        }
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmd = command.getName().toLowerCase();
        List<String> list = new ArrayList<>();

        if (cmd.equals("setrank")) {
            if (args.length == 1) addOnlinePlayers(list, args[0]);
            else if (args.length == 2) list.addAll(rankClan.getRankIds());
        } else if (cmd.equals("prefix") || cmd.equals("suffix")) {
            if (args.length == 1) list.addAll(Arrays.asList("set", "clear"));
            else if (args.length == 2) addOnlinePlayers(list, args[1]);
        } else if (cmd.equals("clan") && args.length == 1) {
            list.addAll(Arrays.asList("create", "invite", "accept", "leave", "kick", "info"));
        } else if (cmd.equals("kit") && args.length == 1) {
            list.addAll(kitDaily.getKitIds());
        } else if (cmd.equals("ah") && args.length == 1) {
            list.add("sell");
        } else if ((cmd.equals("stats") || cmd.equals("tpa")) && args.length == 1) {
            addOnlinePlayers(list, args[0]);
        }
        return list;
    }

    private void addOnlinePlayers(List<String> list, String prefix) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().toLowerCase().startsWith(prefix.toLowerCase())) {
                list.add(p.getName());
            }
        }
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
