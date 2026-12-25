package com.carorpati.smp.command;

import com.carorpati.smp.gui.GuiManager;
import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;

public final class BankCommand implements CommandExecutor, TabCompleter {
    private final ServiceRegistry services;
    private final GuiManager guis;
    private final AsyncExecutor async;

    public BankCommand(ServiceRegistry services, GuiManager guis, AsyncExecutor async) {
        this.services = services;
        this.guis = guis;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.mini("<red>Player only."));
            return true;
        }
        if (args.length == 0) {
            guis.openBank(player);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "deposit" -> {
                var amt = args.length >= 2 ? InputValidator.parsePositiveAmount(args[1], 1e12) : java.util.OptionalDouble.empty();
                if (amt.isEmpty()) { player.sendMessage(TextUtil.mini("<yellow>Usage: /bank deposit <amount>")); return true; }
                async.supplyThenMain(() -> services.banking().deposit(player.getUniqueId(), amt.getAsDouble()),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "withdraw" -> {
                var amt = args.length >= 2 ? InputValidator.parsePositiveAmount(args[1], 1e12) : java.util.OptionalDouble.empty();
                if (amt.isEmpty()) { player.sendMessage(TextUtil.mini("<yellow>Usage: /bank withdraw <amount> [pin]")); return true; }
                String pin = args.length >= 3 ? args[2] : null;
                async.supplyThenMain(() -> services.banking().withdraw(player.getUniqueId(), amt.getAsDouble(), pin),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "pin" -> {
                if (args.length < 2) { player.sendMessage(TextUtil.mini("<yellow>Usage: /bank pin <4-6 digits>")); return true; }
                async.supplyThenMain(() -> services.banking().setPin(player.getUniqueId(), args[1]),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "fd" -> {
                if (args.length < 3) { player.sendMessage(TextUtil.mini("<yellow>Usage: /bank fd <amount> <7|14|30>")); return true; }
                var amt = InputValidator.parsePositiveAmount(args[1], 1e12);
                int days;
                try { days = Integer.parseInt(args[2]); } catch (NumberFormatException e) { days = -1; }
                if (amt.isEmpty() || days <= 0) { player.sendMessage(TextUtil.mini("<red>Invalid amount or term days.")); return true; }
                int d = days;
                async.supplyThenMain(() -> services.banking().openFixedDeposit(player.getUniqueId(), amt.getAsDouble(), d),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "banknote" -> {
                var amt = args.length >= 2 ? InputValidator.parsePositiveAmount(args[1], 1e7) : java.util.OptionalDouble.empty();
                if (amt.isEmpty()) { player.sendMessage(TextUtil.mini("<yellow>Usage: /bank banknote <amount>")); return true; }
                async.supplyThenMain(() -> services.banking().withdraw(player.getUniqueId(), amt.getAsDouble(), null), r -> {
                    if (!r.success()) { player.sendMessage(TextUtil.mini("<red>" + r.message())); return; }
                    var note = services.banking().createBanknoteItem(amt.getAsDouble());
                    player.getInventory().addItem(note).values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
                    player.sendMessage(TextUtil.mini("<green>Issued banknote for " + TextUtil.formatMoney(amt.getAsDouble())));
                }, null);
            }
            case "redeem" -> {
                var hand = player.getInventory().getItemInMainHand();
                double val = services.banking().extractBanknoteValue(hand);
                if (val <= 0) { player.sendMessage(TextUtil.mini("<red>Hold a valid CarorPati banknote.")); return true; }
                hand.setAmount(hand.getAmount() - 1);
                async.supplyThenMain(() -> services.economy().adminAdjust(null, "BANKNOTE", player.getUniqueId(), "cash", val, "Banknote redemption"),
                    r -> player.sendMessage(TextUtil.mini("<green>Redeemed banknote for " + TextUtil.formatMoney(val))), null);
            }
            default -> guis.openBank(player);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return List.of("deposit", "withdraw", "pin", "fd", "banknote", "redeem");
        }
        return List.of();
    }
}
