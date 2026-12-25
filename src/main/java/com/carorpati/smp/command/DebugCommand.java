package com.carorpati.smp.command;

import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.integration.IntegrationManager;
import com.carorpati.smp.security.PermissionNodes;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public final class DebugCommand implements CommandExecutor {
    private final DatabaseManager db;
    private final AsyncExecutor async;
    private final IntegrationManager integrations;
    private final ServiceRegistry services;

    public DebugCommand(DatabaseManager db, AsyncExecutor async, IntegrationManager integrations, ServiceRegistry services) {
        this.db = db;
        this.async = async;
        this.integrations = integrations;
        this.services = services;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PermissionNodes.ADMIN)) {
            sender.sendMessage(TextUtil.mini("<red>No permission."));
            return true;
        }
        sender.sendMessage(TextUtil.mini("<gold>CarorPati SMP Diagnostics"));
        sender.sendMessage(TextUtil.mini("<gray>Java Runtime: <white>" + Runtime.version()));
        sender.sendMessage(TextUtil.mini("<gray>Database: <white>" + db.getType() + " <dark_gray>(" + (db.isHealthy() ? "<green>Healthy" : "<red>Unhealthy") + "<dark_gray>)"));
        sender.sendMessage(TextUtil.mini("<gray>Async Queue Depth: <white>" + async.pendingCount()));
        sender.sendMessage(TextUtil.mini("<gray>Cached NPCs: <white>" + services.npcs().listAll().size()));
        integrations.allBridges().forEach((name, bridge) ->
            sender.sendMessage(TextUtil.mini("<gray>Hook " + name + ": <white>" + bridge.statusSummary())));
        return true;
    }
}
