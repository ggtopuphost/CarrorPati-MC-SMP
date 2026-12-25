package com.carorpati.smp.command;

import com.carorpati.smp.gui.GuiManager;
import com.carorpati.smp.security.PermissionNodes;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class AdminCommand implements CommandExecutor {
    private final GuiManager guis;

    public AdminCommand(GuiManager guis) {
        this.guis = guis;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PermissionNodes.ADMIN)) {
            sender.sendMessage(TextUtil.mini("<red>Missing permission: " + PermissionNodes.ADMIN));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.mini("<yellow>Admin GUI requires an in-game player. Use /cpreload, /cpbackup, /cpdebug from console."));
            return true;
        }
        guis.openAdmin(player);
        return true;
    }
}
