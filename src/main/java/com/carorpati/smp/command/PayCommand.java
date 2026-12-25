package com.carorpati.smp.command;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.security.InputValidator;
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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PayCommand implements CommandExecutor, TabCompleter {
    private final ServiceRegistry services;
    private final ConfigManager config;
    private final AsyncExecutor async;
    private final Map<UUID, PendingPay> confirmations = new ConcurrentHashMap<>();

    public PayCommand(ServiceRegistry services, ConfigManager config, AsyncExecutor async) {
        this.services = services;
        this.config = config;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.mini("<red>Player only."));
            return true;
        }
        if (args.length < 2) {
            player.sendMessage(TextUtil.mini("<yellow>Usage: /pay <player> <amount> [currency|confirm]"));
            return true;
        }
        String targetName = args[0];
        var parsed = InputValidator.parsePositiveAmount(args[1], config.main().getDouble("economy.max-balance", 1e12));
        if (parsed.isEmpty()) {
            player.sendMessage(TextUtil.mini("<red>Invalid positive amount."));
            return true;
        }
        double amount = parsed.getAsDouble();
        String currency = (args.length >= 3 && !"confirm".equalsIgnoreCase(args[2])) ? args[2].toLowerCase() : "cash";
        boolean confirmed = args.length >= 3 && "confirm".equalsIgnoreCase(args[2]);
        double threshold = config.main().getDouble("economy.confirm-payment-threshold", 10_000.0);

        if (amount >= threshold && !confirmed) {
            confirmations.put(player.getUniqueId(), new PendingPay(targetName, amount, currency, System.currentTimeMillis() + 30_000L));
            player.sendMessage(TextUtil.mini("<yellow>Large payment detected! Run <white>/pay " + targetName + " " + amount + " confirm</white> within 30s."));
            return true;
        }
        if (confirmed) {
            PendingPay p = confirmations.remove(player.getUniqueId());
            if (p == null || p.expiresAt < System.currentTimeMillis() || !p.target.equalsIgnoreCase(targetName)) {
                player.sendMessage(TextUtil.mini("<red>Confirmation expired or mismatch."));
                return true;
            }
        }

        async.supplyThenMain(() -> {
            var targetOpt = services.economy().getAccountByName(targetName);
            if (targetOpt.isEmpty()) return null;
            String idem = "pay-" + player.getUniqueId() + "-" + targetOpt.get().uuid() + "-" + (System.currentTimeMillis() / 1000L);
            return services.economy().transfer(player.getUniqueId(), targetOpt.get().uuid(), currency, amount, idem);
        }, res -> {
            if (res == null) {
                player.sendMessage(TextUtil.mini("<red>Player account not found: " + targetName));
                return;
            }
            if (!res.success()) {
                player.sendMessage(TextUtil.mini("<red>" + res.message()));
                return;
            }
            var tx = res.data();
            player.sendMessage(TextUtil.mini("<green>Sent <white>" + TextUtil.formatMoney(tx.amount())
                + "</white> to <white>" + targetName + "</white> <gray>(Fee: " + TextUtil.formatMoney(tx.fee())
                + ", Tax: " + TextUtil.formatMoney(tx.tax()) + ")"));
            Player online = Bukkit.getPlayer(targetName);
            if (online != null) {
                online.sendMessage(TextUtil.mini("<green>Received <white>" + TextUtil.formatMoney(tx.amount()) + "</white> from <white>" + player.getName()));
            }
        }, err -> player.sendMessage(TextUtil.mini("<red>Transfer error: " + err.getMessage())));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                .filter(n -> n.toLowerCase().startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 3) {
            return List.of("cash", "bank", "gems", "confirm");
        }
        return List.of();
    }

    private record PendingPay(String target, double amount, String currency, long expiresAt) {}
}
