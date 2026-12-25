package com.carorpati.smp.command;

import com.carorpati.smp.model.PlayerAccount;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.util.List;

public final class BaltopCommand implements CommandExecutor {
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public BaltopCommand(ServiceRegistry services, AsyncExecutor async) {
        this.services = services;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        int page = 1;
        if (args.length >= 1) {
            try { page = Math.max(1, Integer.parseInt(args[0])); } catch (NumberFormatException ignored) {}
        }
        int finalPage = page;
        async.supplyThenMain(() -> services.economy().topBalances(finalPage, 10), (List<PlayerAccount> list) -> {
            sender.sendMessage(TextUtil.mini("<gold>CarorPati Millionaire Leaderboard · Page " + finalPage));
            int rank = (finalPage - 1) * 10 + 1;
            for (PlayerAccount acc : list) {
                sender.sendMessage(TextUtil.mini("<gray>#" + (rank++) + " <white>" + acc.username()
                    + " <dark_gray>— <green>" + TextUtil.formatMoney(acc.totalWealth())
                    + " <dark_gray>(" + TextUtil.wealthTier(acc.totalWealth()) + ")"));
            }
            if (list.isEmpty()) sender.sendMessage(TextUtil.mini("<gray>No accounts on this page."));
        }, err -> sender.sendMessage(TextUtil.mini("<red>Leaderboard error: " + err.getMessage())));
        return true;
    }
}
