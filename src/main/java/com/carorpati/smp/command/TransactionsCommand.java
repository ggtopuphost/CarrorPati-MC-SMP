package com.carorpati.smp.command;

import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import com.carorpati.smp.util.TimeUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class TransactionsCommand implements CommandExecutor {
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public TransactionsCommand(ServiceRegistry services, AsyncExecutor async) {
        this.services = services;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.mini("<red>Player only."));
            return true;
        }
        int page = args.length >= 1 ? Math.max(1, parseSafe(args[0], 1)) : 1;
        async.supplyThenMain(() -> services.economy().recentTransactions(player.getUniqueId(), page, 10), list -> {
            player.sendMessage(TextUtil.mini("<gold>Recent Transactions · Page " + page));
            if (list.isEmpty()) { player.sendMessage(TextUtil.mini("<gray>No transactions recorded yet.")); return; }
            for (var tx : list) {
                player.sendMessage(TextUtil.mini("<dark_gray>[" + TimeUtil.formatTimestamp(tx.createdAt()) + "] <white>"
                    + tx.txType() + " <green>" + TextUtil.formatMoney(tx.amount()) + " <gray>" + tx.currency()));
            }
        }, null);
        return true;
    }

    private static int parseSafe(String s, int fallback) {
        try { return Integer.parseInt(s); } catch (NumberFormatException ex) { return fallback; }
    }
}
