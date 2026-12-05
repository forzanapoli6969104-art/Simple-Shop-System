package it.tuoserver.simpleshop;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;

public class EconomyManager {

    private final SimpleShop plugin;
    private final File file;
    private FileConfiguration data;

    public EconomyManager(SimpleShop plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "balances.yml");
        if (!file.exists()) {
            try {
                file.getParentFile().mkdirs();
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().severe("Impossibile creare balances.yml!");
            }
        }
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    public boolean hasAccount(UUID uuid) {
        return data.contains(uuid.toString());
    }

    public double getBalance(UUID uuid) {
        if (!hasAccount(uuid)) {
            return plugin.getConfig().getDouble("soldi-iniziali", 100.0);
        }
        return data.getDouble(uuid.toString());
    }

    public void setBalance(UUID uuid, double amount) {
        data.set(uuid.toString(), Math.max(0.0, amount));
        save();
    }

    public void addBalance(UUID uuid, double amount) {
        setBalance(uuid, getBalance(uuid) + amount);
    }

    public boolean removeBalance(UUID uuid, double amount) {
        double current = getBalance(uuid);
        if (current < amount) {
            return false;
        }
        setBalance(uuid, current - amount);
        return true;
    }

    public String format(double amount) {
        return String.format(Locale.US, "%.2f", amount);
    }

    public void save() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Errore nel salvataggio di balances.yml!");
        }
    }
}
