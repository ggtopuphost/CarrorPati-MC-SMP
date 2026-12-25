package com.carorpati.smp.command;

import com.carorpati.smp.config.MessageManager;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;

public final class EconomyCommand implements CommandExecutor, TabCompleter {
    private final ServiceRegistry services;
    private final AsyncExecutor async;
    private final MessageManager messages;

    public EconomyCommand(ServiceRegistry services, AsyncExecutor async, MessageManager messages) {
        this.services = services;
        this.async = async;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                messages.send(sender, "general.player-only");
                return true;
            }
            async.supplyThenMain(
                () -> services.economy().ensureAccount(player.getUniqueId(), player.getName()),
                acc -> messages.send(player, "economy.balance-self", Map.of(
                    "cash", TextUtil.formatMoney(acc.cash()),
                    "bank", TextUtil.formatMoney(acc.bank())
                )),
                err -> player.sendMessage(TextUtil.mini("<red>Balance error: " + err.getMessage()))
            );
            return true;
        }
        String targetName = args[0];
        async.supplyThenMain(
            () -> services.economy().getAccountByName(targetName),
            opt -> opt.ifPresentOrElse(
                acc -> messages.send(sender, "economy.balance-other", Map.of(
                    "player", acc.username(),
                    "cash", TextUtil.formatMoney(acc.cash()),
                    "bank", TextUtil.formatMoney(acc.bank())
                )),
                () -> messages.send(sender, "general.player-not-found", Map.of("player", targetName))
            ),
            null
        );
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                .filter(n -> n.toLowerCase().startsWith(args[0].toLowerCase())).toList();
        }
        return List.of();
    }
}
