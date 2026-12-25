package com.carorpati.smp.integration;

import com.carorpati.smp.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Safely detects optional plugins at runtime without hard compile dependencies.
 */
public final class IntegrationManager {
    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final Map<String, IntegrationBridge> bridges = new LinkedHashMap<>();

    public IntegrationManager(JavaPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
    }

    public void detectAll() {
        bridges.clear();
        register("Vault", "integrations.vault");
        register("PlaceholderAPI", "integrations.placeholderapi");
        register("Citizens", "integrations.citizens");
        register("DecentHolograms", "integrations.decentholograms");
        register("LuckPerms", "integrations.luckperms");
        register("ProtocolLib", "integrations.protocollib");

        long active = bridges.values().stream().filter(IntegrationBridge::isAvailable).count();
        plugin.getLogger().info("Detected " + active + "/" + bridges.size() + " optional integrations.");
    }

    private void register(String pluginName, String configKey) {
        boolean enabledInConfig = config.main().getBoolean(configKey, true);
        Plugin found = Bukkit.getPluginManager().getPlugin(pluginName);
        boolean available = enabledInConfig && found != null && found.isEnabled();
        bridges.put(pluginName, new IntegrationBridge() {
            @Override public String pluginName() { return pluginName; }
            @Override public boolean isAvailable() { return available; }
            @Override public String statusSummary() {
                if (!enabledInConfig) return "Disabled in config";
                return available ? "Hooked (" + found.getPluginMeta().getVersion() + ")" : "Not installed (core fallback active)";
            }
        });
    }

    public boolean isHooked(String pluginName) {
        IntegrationBridge bridge = bridges.get(pluginName);
        return bridge != null && bridge.isAvailable();
    }

    public Map<String, IntegrationBridge> allBridges() {
        return Map.copyOf(bridges);
    }
}
