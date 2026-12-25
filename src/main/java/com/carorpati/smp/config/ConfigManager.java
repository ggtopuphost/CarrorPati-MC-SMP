package com.carorpati.smp.config;

import com.carorpati.smp.database.DatabaseType;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Logger;

public final class ConfigManager {
    private final JavaPlugin plugin;
    private final Logger logger;
    private final Map<String, FileConfiguration> files = new HashMap<>();

    private static final String[] CONFIG_FILES = {
        "config.yml",
        "messages.yml",
        "menus.yml",
        "businesses.yml",
        "jobs.yml",
        "market.yml",
        "loans.yml",
        "npcs.yml",
        "statues.yml"
    };

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
    }

    public void loadAll() {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            logger.warning("Could not create plugin data folder: " + plugin.getDataFolder().getAbsolutePath());
        }
        files.clear();
        for (String name : CONFIG_FILES) {
            File target = new File(plugin.getDataFolder(), name);
            if (!target.exists()) {
                plugin.saveResource(name, false);
            }
            FileConfiguration cfg = YamlConfiguration.loadConfiguration(target);
            files.put(name, cfg);
        }
        validate();
    }

    private void validate() {
        FileConfiguration main = get("config.yml");
        double startingCash = main.getDouble("economy.starting-cash", 1000.0);
        if (startingCash < 0) {
            logger.warning("Invalid economy.starting-cash (<0); defaulting to 0.0");
            main.set("economy.starting-cash", 0.0);
        }
        double fee = main.getDouble("economy.transfer-fee-percent", 1.5);
        if (fee < 0 || fee > 50) {
            logger.warning("Invalid economy.transfer-fee-percent; clamping to [0, 50]");
            main.set("economy.transfer-fee-percent", Math.max(0.0, Math.min(50.0, fee)));
        }
        int threads = main.getInt("performance.async-worker-threads", 4);
        if (threads < 1 || threads > 16) {
            main.set("performance.async-worker-threads", Math.max(1, Math.min(16, threads)));
        }
    }

    public FileConfiguration get(String fileName) {
        return files.getOrDefault(fileName, plugin.getConfig());
    }

    public FileConfiguration main() {
        return get("config.yml");
    }

    public FileConfiguration messages() {
        return get("messages.yml");
    }

    public FileConfiguration menus() {
        return get("menus.yml");
    }

    public FileConfiguration businesses() {
        return get("businesses.yml");
    }

    public FileConfiguration jobs() {
        return get("jobs.yml");
    }

    public FileConfiguration market() {
        return get("market.yml");
    }

    public FileConfiguration loans() {
        return get("loans.yml");
    }

    public FileConfiguration npcs() {
        return get("npcs.yml");
    }

    public FileConfiguration statues() {
        return get("statues.yml");
    }

    public boolean isModuleEnabled(String key) {
        return main().getBoolean("modules." + key, true);
    }

    public DatabaseType databaseType() {
        String raw = main().getString("database.type", "SQLITE");
        return DatabaseType.fromString(raw);
    }
}
