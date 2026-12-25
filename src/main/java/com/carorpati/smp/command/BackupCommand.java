package com.carorpati.smp.command;

import com.carorpati.smp.security.PermissionNodes;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;

public final class BackupCommand implements CommandExecutor, TabCompleter {
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public BackupCommand(ServiceRegistry services, AsyncExecutor async) {
        this.services = services;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PermissionNodes.ADMIN_DATABASE)) {
            sender.sendMessage(TextUtil.mini("<red>Missing permission: " + PermissionNodes.ADMIN_DATABASE));
            return true;
        }
        String sub = args.length >= 1 ? args[0].toLowerCase() : "create";
        switch (sub) {
            case "list" -> {
                var files = services.backups().listBackups();
                sender.sendMessage(TextUtil.mini("<aqua>Available Backups (" + files.size() + "):"));
                files.forEach(f -> sender.sendMessage(TextUtil.mini("<gray>- <white>" + f.getName() + " <dark_gray>(" + (f.length() / 1024) + " KB)")));
            }
            case "restore" -> {
                if (args.length < 2) { sender.sendMessage(TextUtil.mini("<yellow>Usage: /cpbackup restore <filename>")); return true; }
                async.supplyThenMain(() -> { services.backups().restoreSqliteBackup(args[1]); return true; },
                    ok -> sender.sendMessage(TextUtil.mini("<yellow>Backup restored! Restart the server immediately.")),
                    err -> sender.sendMessage(TextUtil.mini("<red>Restore failed: " + err.getMessage())));
            }
            default -> async.supplyThenMain(() -> services.backups().createBackup(),
                file -> sender.sendMessage(TextUtil.mini("<green>Backup saved: <white>" + file.getName())),
                err -> sender.sendMessage(TextUtil.mini("<red>Backup failed: " + err.getMessage())));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return List.of("create", "list", "restore");
        return List.of();
    }
}
