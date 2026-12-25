package com.carorpati.smp.command;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.integration.IntegrationManager;
import com.carorpati.smp.security.PermissionNodes;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public final class ReloadCommand implements CommandExecutor {
    private final ConfigManager config;
    private final IntegrationManager integrations;

    public ReloadCommand(ConfigManager config, IntegrationManager integrations) {
        this.config = config;
        this.integrations = integrations;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PermissionNodes.ADMIN)) {
            sender.sendMessage(TextUtil.mini("<red>No permission."));
            return true;
        }
        long t0 = System.currentTimeMillis();
        config.loadAll();
        integrations.detectAll();
        sender.sendMessage(TextUtil.mini("<green>CarorPati SMP configuration reloaded in <white>" + (System.currentTimeMillis() - t0) + "ms</white>."));
        return true;
    }
}
