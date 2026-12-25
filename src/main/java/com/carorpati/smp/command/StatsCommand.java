package com.carorpati.smp.command;

import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class StatsCommand implements CommandExecutor {
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public StatsCommand(ServiceRegistry services, AsyncExecutor async) {
        this.services = services;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.mini("<red>Player only."));
            return true;
        }
        String lookup = args.length >= 1 ? args[0] : player.getName();
        async.supplyThenMain(() -> services.economy().getAccountByName(lookup), opt -> {
            if (opt.isEmpty()) { sender.sendMessage(TextUtil.mini("<red>Account not found: " + lookup)); return; }
            var acc = opt.get();
            sender.sendMessage(TextUtil.mini("<gold>Economy Profile: <white>" + acc.username()));
            sender.sendMessage(TextUtil.mini("<gray>Total Wealth: <green>" + TextUtil.formatMoney(acc.totalWealth()) + " <gold>(" + TextUtil.wealthTier(acc.totalWealth()) + ")"));
            sender.sendMessage(TextUtil.mini("<gray>Wallet: <green>" + TextUtil.formatMoney(acc.cash()) + " <dark_gray>| <gray>Bank: <aqua>" + TextUtil.formatMoney(acc.bank())));
            sender.sendMessage(TextUtil.mini("<gray>Credit Score: <aqua>" + acc.creditScore() + " <dark_gray>| <gray>Prestige: <light_purple>" + acc.prestigeLevel()));
        }, null);
        return true;
    }
}
