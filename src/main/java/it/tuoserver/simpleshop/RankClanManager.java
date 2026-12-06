package it.tuoserver.simpleshop;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class RankClanManager implements Listener {

    public static class RankInfo {
        private final String id;
        private final String prefix;
        private final int priority;
        private final int maxHomes;
        private final double dailyBonus;

        public RankInfo(String id, String prefix, int priority, int maxHomes, double dailyBonus) {
            this.id = id;
            this.prefix = prefix;
            this.priority = priority;
            this.maxHomes = maxHomes;
            this.dailyBonus = dailyBonus;
        }

        public String getId() { return id; }
        public String getPrefix() { return prefix; }
        public int getPriority() { return priority; }
        public int getMaxHomes() { return maxHomes; }
        public double getDailyBonus() { return dailyBonus; }
    }

    private final SimpleShop plugin;
    private final EconomyManager economy;
    private AdminSmpManager adminSmpManager;

    private final File ranksFile;
    private FileConfiguration ranksConfig;

    private final File playersFile;
    private FileConfiguration playersConfig;

    private final File clansFile;
    private FileConfiguration clansConfig;

    private final Map<String, RankInfo> ranks = new LinkedHashMap<>();
    private final Map<UUID, String> pendingClanInvites = new HashMap<>();

    public RankClanManager(SimpleShop plugin, EconomyManager economy) {
        this.plugin = plugin;
        this.economy = economy;
        this.ranksFile = new File(plugin.getDataFolder(), "ranks.yml");
        this.playersFile = new File(plugin.getDataFolder(), "players.yml");
        this.clansFile = new File(plugin.getDataFolder(), "clans.yml");

        reload();
    }

    public void setAdminSmpManager(AdminSmpManager adminSmpManager) {
        this.adminSmpManager = adminSmpManager;
    }

    public void reload() {
        if (!ranksFile.exists()) {
            createDefaultRanks();
        }
        this.ranksConfig = YamlConfiguration.loadConfiguration(ranksFile);

        if (!playersFile.exists()) {
            try {
                playersFile.getParentFile().mkdirs();
                playersFile.createNewFile();
            } catch (IOException ignored) {}
        }
        this.playersConfig = YamlConfiguration.loadConfiguration(playersFile);

        if (!clansFile.exists()) {
            try {
                clansFile.getParentFile().mkdirs();
                clansFile.createNewFile();
            } catch (IOException ignored) {}
        }
        this.clansConfig = YamlConfiguration.loadConfiguration(clansFile);

        ranks.clear();
        ConfigurationSection sec = ranksConfig.getConfigurationSection("ranks");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                String prefix = sec.getString(key + ".prefix", "&7[" + key.toUpperCase() + "]");
                int priority = sec.getInt(key + ".priority", 1);
                int maxHomes = sec.getInt(key + ".max-homes", 1);
                double dailyBonus = sec.getDouble(key + ".daily-bonus", 100.0);
                ranks.put(key.toLowerCase(), new RankInfo(key.toLowerCase(), prefix, priority, maxHomes, dailyBonus));
            }
        }
    }

    private void createDefaultRanks() {
        try {
            ranksFile.getParentFile().mkdirs();
            ranksFile.createNewFile();
        } catch (IOException ignored) {}

        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("ranks.starter.prefix", "&7[Starter]");
        cfg.set("ranks.starter.priority", 1);
        cfg.set("ranks.starter.max-homes", 1);
        cfg.set("ranks.starter.daily-bonus", 100.0);

        cfg.set("ranks.vip.prefix", "&a&l[VIP]");
        cfg.set("ranks.vip.priority", 2);
        cfg.set("ranks.vip.max-homes", 3);
        cfg.set("ranks.vip.daily-bonus", 300.0);

        cfg.set("ranks.mvp.prefix", "&b&l[MVP]");
        cfg.set("ranks.mvp.priority", 3);
        cfg.set("ranks.mvp.max-homes", 5);
        cfg.set("ranks.mvp.daily-bonus", 600.0);

        cfg.set("ranks.elite.prefix", "&6&l[ELITE]");
        cfg.set("ranks.elite.priority", 4);
        cfg.set("ranks.elite.max-homes", 8);
        cfg.set("ranks.elite.daily-bonus", 1200.0);

        cfg.set("ranks.admin.prefix", "&c&l[ADMIN]");
        cfg.set("ranks.admin.priority", 9);
        cfg.set("ranks.admin.max-homes", 15);
        cfg.set("ranks.admin.daily-bonus", 2000.0);

        cfg.set("ranks.owner.prefix", "&4&l[OWNER]");
        cfg.set("ranks.owner.priority", 10);
        cfg.set("ranks.owner.max-homes", 20);
        cfg.set("ranks.owner.daily-bonus", 5000.0);

        try {
            cfg.save(ranksFile);
        } catch (IOException ignored) {}
    }

    public void saveAll() {
        try { playersConfig.save(playersFile); } catch (IOException ignored) {}
        try { clansConfig.save(clansFile); } catch (IOException ignored) {}
        try { ranksConfig.save(ranksFile); } catch (IOException ignored) {}
    }

    public FileConfiguration getPlayersConfig() {
        return playersConfig;
    }

    public void savePlayersConfig() {
        try { playersConfig.save(playersFile); } catch (IOException ignored) {}
    }

    public void ensurePlayerData(Player player) {
        String path = "players." + player.getUniqueId();
        if (!playersConfig.contains(path + ".rank")) {
            String defaultRank = plugin.getConfig().getString("rango-iniziale", "starter").toLowerCase();
            playersConfig.set(path + ".rank", defaultRank);
            playersConfig.set(path + ".name", player.getName());
            savePlayersConfig();
        }
    }

    public RankInfo getPlayerRank(UUID uuid) {
        String defaultRank = plugin.getConfig().getString("rango-iniziale", "starter").toLowerCase();
        String rankId = playersConfig.getString("players." + uuid + ".rank", defaultRank).toLowerCase();
        RankInfo info = ranks.get(rankId);
        if (info == null) {
            info = ranks.get(defaultRank);
        }
        if (info == null) {
            info = new RankInfo("starter", "&7[Starter]", 1, 1, 100.0);
        }
        return info;
    }

    public boolean rankExists(String rankId) {
        return ranks.containsKey(rankId.toLowerCase());
    }

    public Set<String> getRankIds() {
        return ranks.keySet();
    }

    public RankInfo getRank(String rankId) {
        return ranks.get(rankId.toLowerCase());
    }

    public void setPlayerRank(UUID uuid, String rankId) {
        playersConfig.set("players." + uuid + ".rank", rankId.toLowerCase());
        savePlayersConfig();
        updateAllPlayersVisuals();
    }

    public void createOrUpdateRank(String rankId, int priority, String prefix) {
        String id = rankId.toLowerCase();
        ranksConfig.set("ranks." + id + ".prefix", prefix);
        ranksConfig.set("ranks." + id + ".priority", priority);
        ranksConfig.set("ranks." + id + ".max-homes", Math.max(1, priority * 2));
        ranksConfig.set("ranks." + id + ".daily-bonus", priority * 150.0);
        try { ranksConfig.save(ranksFile); } catch (IOException ignored) {}
        reload();
        updateAllPlayersVisuals();
    }

    public String getCustomPrefix(UUID uuid) {
        return playersConfig.getString("players." + uuid + ".prefix", "");
    }

    public void setCustomPrefix(UUID uuid, String prefix) {
        playersConfig.set("players." + uuid + ".prefix", prefix);
        savePlayersConfig();
        updateAllPlayersVisuals();
    }

    public String getCustomSuffix(UUID uuid) {
        return playersConfig.getString("players." + uuid + ".suffix", "");
    }

    public void setCustomSuffix(UUID uuid, String suffix) {
        playersConfig.set("players." + uuid + ".suffix", suffix);
        savePlayersConfig();
        updateAllPlayersVisuals();
    }

    // ==================== CLAN SYSTEM ====================

    public String getPlayerClanId(UUID uuid) {
        return playersConfig.getString("players." + uuid + ".clan", "");
    }

    public boolean clanExists(String clanId) {
        return clansConfig.contains("clans." + clanId.toUpperCase());
    }

    public String getClanTag(String clanId) {
        if (clanId == null || clanId.isEmpty() || !clanExists(clanId)) return "";
        return clansConfig.getString("clans." + clanId.toUpperCase() + ".tag", clanId.toUpperCase());
    }

    public String getClanName(String clanId) {
        if (clanId == null || clanId.isEmpty() || !clanExists(clanId)) return "Nessuno";
        return clansConfig.getString("clans." + clanId.toUpperCase() + ".name", clanId.toUpperCase());
    }

    public String getClanOwner(String clanId) {
        return clansConfig.getString("clans." + clanId.toUpperCase() + ".owner", "");
    }

    public List<String> getClanMembers(String clanId) {
        return clansConfig.getStringList("clans." + clanId.toUpperCase() + ".members");
    }

    public boolean createClan(Player leader, String rawTag, String clanName) {
        String id = ChatColor.stripColor(color(rawTag)).toUpperCase();
        if (id.length() < 2 || id.length() > 5 || clanExists(id)) return false;

        clansConfig.set("clans." + id + ".tag", rawTag);
        clansConfig.set("clans." + id + ".name", clanName);
        clansConfig.set("clans." + id + ".owner", leader.getUniqueId().toString());
        clansConfig.set("clans." + id + ".members", Arrays.asList(leader.getUniqueId().toString()));
        try { clansConfig.save(clansFile); } catch (IOException ignored) {}

        playersConfig.set("players." + leader.getUniqueId() + ".clan", id);
        savePlayersConfig();
        updateAllPlayersVisuals();
        return true;
    }

    public void inviteToClan(UUID targetUuid, String clanId) {
        pendingClanInvites.put(targetUuid, clanId.toUpperCase());
    }

    public String getPendingInvite(UUID targetUuid) {
        return pendingClanInvites.get(targetUuid);
    }

    public boolean acceptClanInvite(Player player) {
        String clanId = pendingClanInvites.remove(player.getUniqueId());
        if (clanId == null || !clanExists(clanId)) return false;

        List<String> members = new ArrayList<>(getClanMembers(clanId));
        if (!members.contains(player.getUniqueId().toString())) {
            members.add(player.getUniqueId().toString());
        }
        clansConfig.set("clans." + clanId + ".members", members);
        try { clansConfig.save(clansFile); } catch (IOException ignored) {}

        playersConfig.set("players." + player.getUniqueId() + ".clan", clanId);
        savePlayersConfig();
        updateAllPlayersVisuals();
        return true;
    }

    public void removeMemberFromClan(UUID memberUuid, String clanId) {
        String id = clanId.toUpperCase();
        List<String> members = new ArrayList<>(getClanMembers(id));
        members.remove(memberUuid.toString());
        clansConfig.set("clans." + id + ".members", members);
        try { clansConfig.save(clansFile); } catch (IOException ignored) {}

        playersConfig.set("players." + memberUuid + ".clan", "");
        savePlayersConfig();
        updateAllPlayersVisuals();
    }

    public void disbandClan(String clanId) {
        String id = clanId.toUpperCase();
        for (String memberStr : getClanMembers(id)) {
            playersConfig.set("players." + memberStr + ".clan", "");
        }
        clansConfig.set("clans." + id, null);
        try { clansConfig.save(clansFile); } catch (IOException ignored) {}
        savePlayersConfig();
        updateAllPlayersVisuals();
    }

    // ==================== VISUALS: HEAD NAMETAG, TAB LIST & RIGHT INFO PANEL ====================

    public void updateAllPlayersVisuals() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            updatePlayerBoardAndNametags(viewer);
        }
    }

    public void updatePlayerBoardAndNametags(Player viewer) {
        Scoreboard board = viewer.getScoreboard();
        if (board == null || board == Bukkit.getScoreboardManager().getMainScoreboard()) {
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            viewer.setScoreboard(board);
        }

        // 1. Aggiorna Targhetta sopra la testa + ordinamento TAB per tutti i giocatori online
        for (Player target : Bukkit.getOnlinePlayers()) {
            RankInfo rank = getPlayerRank(target.getUniqueId());
            String customPref = getCustomPrefix(target.getUniqueId());
            String customSuff = getCustomSuffix(target.getUniqueId());
            String clanId = getPlayerClanId(target.getUniqueId());
            String clanTag = clanId.isEmpty() ? "" : "&8[&b" + getClanTag(clanId) + "&8] ";

            String fullPrefixRaw = clanTag + rank.getPrefix() + " " + (customPref.isEmpty() ? "" : customPref + " ");
            String fullSuffixRaw = customSuff.isEmpty() ? "" : " " + customSuff;

            String headPrefix = truncate(color(fullPrefixRaw), 64);
            String headSuffix = truncate(color(fullSuffixRaw), 64);

            // Ordina la TAB dal rango più alto al più basso
            int sortOrder = Math.max(0, 99 - rank.getPriority());
            String rawTeamName = String.format("%02d_%s", sortOrder, target.getName());
            String teamName = rawTeamName.substring(0, Math.min(16, rawTeamName.length()));

            Team team = board.getTeam(teamName);
            if (team == null) {
                team = board.registerNewTeam(teamName);
            }
            team.setPrefix(headPrefix);
            team.setSuffix(headSuffix);
            if (!team.hasEntry(target.getName())) {
                team.addEntry(target.getName());
            }

            if (viewer.equals(target)) {
                target.setPlayerListName(headPrefix + ChatColor.WHITE + target.getName() + headSuffix);
            }
        }

        // 2. Aggiorna Pannello Info laterale a destra (Scoreboard Sidebar)
        if (!plugin.getConfig().getBoolean("scoreboard.abilitata", true)) {
            Objective existing = board.getObjective(DisplaySlot.SIDEBAR);
            if (existing != null) existing.unregister();
            return;
        }

        Objective obj = board.getObjective("smpinfo");
        if (obj == null) {
            obj = board.registerNewObjective("smpinfo", "dummy", color(plugin.getConfig().getString("scoreboard.titolo", "&6&lSERVER SMP")));
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        } else {
            obj.setDisplayName(color(plugin.getConfig().getString("scoreboard.titolo", "&6&lSERVER SMP")));
        }

        RankInfo rank = getPlayerRank(viewer.getUniqueId());
        String clanId = getPlayerClanId(viewer.getUniqueId());
        String clanDisplay = clanId.isEmpty() ? "&7Nessuno" : color(getClanTag(clanId));
        String currency = plugin.getConfig().getString("valuta", "$");
        int kills = adminSmpManager != null ? adminSmpManager.getKills(viewer.getUniqueId()) : 0;
        int deaths = adminSmpManager != null ? adminSmpManager.getDeaths(viewer.getUniqueId()) : 0;

        List<String> templateLines = plugin.getConfig().getStringList("scoreboard.righe");
        int maxLines = Math.min(15, templateLines.size());

        // Rimuovi righe extra se la config è stata accorciata
        for (int i = maxLines; i < 15; i++) {
            String entry = ChatColor.values()[i].toString() + ChatColor.RESET;
            board.resetScores(entry);
        }

        for (int i = 0; i < maxLines; i++) {
            String line = templateLines.get(i)
                    .replace("{player}", viewer.getName())
                    .replace("{rank}", color(rank.getPrefix()))
                    .replace("{prefix}", color(getCustomPrefix(viewer.getUniqueId())))
                    .replace("{suffix}", color(getCustomSuffix(viewer.getUniqueId())))
                    .replace("{clan}", clanDisplay)
                    .replace("{money}", economy.format(economy.getBalance(viewer.getUniqueId())))
                    .replace("{valuta}", currency)
                    .replace("{kills}", String.valueOf(kills))
                    .replace("{deaths}", String.valueOf(deaths))
                    .replace("{online}", String.valueOf(Bukkit.getOnlinePlayers().size()));

            String coloredLine = color(line);
            String entry = ChatColor.values()[i].toString() + ChatColor.RESET;
            String lineTeamName = "sb_line_" + i;

            Team lineTeam = board.getTeam(lineTeamName);
            if (lineTeam == null) {
                lineTeam = board.registerNewTeam(lineTeamName);
            }
            if (!lineTeam.hasEntry(entry)) {
                lineTeam.addEntry(entry);
            }

            if (coloredLine.length() <= 64) {
                lineTeam.setPrefix(coloredLine);
                lineTeam.setSuffix("");
            } else {
                String p1 = coloredLine.substring(0, 64);
                String lastColors = ChatColor.getLastColors(p1);
                String p2 = truncate(lastColors + coloredLine.substring(64), 64);
                lineTeam.setPrefix(p1);
                lineTeam.setSuffix(p2);
            }

            obj.getScore(entry).setScore(maxLines - i);
        }
    }

    // ==================== CHAT FORMATTING ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        if (!plugin.getConfig().getBoolean("chat.abilitata", true)) return;

        Player player = event.getPlayer();
        RankInfo rank = getPlayerRank(player.getUniqueId());
        String customPref = getCustomPrefix(player.getUniqueId());
        String customSuff = getCustomSuffix(player.getUniqueId());
        String clanId = getPlayerClanId(player.getUniqueId());
        String clanFormatted = clanId.isEmpty() ? "" : "&8[&b" + getClanTag(clanId) + "&8] ";

        String format = plugin.getConfig().getString("chat.formato", "{clan}{rank} {prefix}&f{player}{suffix}&8: &f{message}")
                .replace("{clan}", clanFormatted)
                .replace("{rank}", rank.getPrefix())
                .replace("{prefix}", customPref.isEmpty() ? "" : customPref + " ")
                .replace("{suffix}", customSuff.isEmpty() ? "" : " " + customSuff)
                .replace("{player}", "%1$s")
                .replace("{message}", "%2$s");

        event.setFormat(color(format));
    }

    private String truncate(String text, int maxLen) {
        return text.length() <= maxLen ? text : text.substring(0, maxLen);
    }

    public String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }
}
