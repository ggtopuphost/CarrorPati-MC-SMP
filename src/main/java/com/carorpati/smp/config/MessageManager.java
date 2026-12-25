package com.carorpati.smp.config;

import com.carorpati.smp.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

import java.util.Map;

public final class MessageManager {
    private final ConfigManager configManager;

    public MessageManager(ConfigManager configManager) {
        this.configManager = configManager;
    }

    public Component get(String path, Map<String, String> placeholders) {
        String prefix = configManager.messages().getString("prefix", "<gold>CarorPati</gold> <gray>»</gray> ");
        String template = configManager.messages().getString(path, "<red>Missing message: " + path);
        String resolved = template;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            resolved = resolved.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return TextUtil.mini(prefix + resolved);
    }

    public Component get(String path) {
        return get(path, Map.of());
    }

    public void send(CommandSender sender, String path, Map<String, String> placeholders) {
        sender.sendMessage(get(path, placeholders));
    }

    public void send(CommandSender sender, String path) {
        sender.sendMessage(get(path));
    }
}
