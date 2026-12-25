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

public final class LoanCommand implements CommandExecutor, TabCompleter {
    private final ServiceRegistry services;
    private final GuiManager guis;
    private final AsyncExecutor async;

    public LoanCommand(ServiceRegistry services, GuiManager guis, AsyncExecutor async) {
        this.services = services;
        this.guis = guis;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.mini("<red>Player only.")); return true; }
        if (args.length == 0) { guis.openLoans(player); return true; }

        switch (args[0].toLowerCase()) {
            case "apply" -> {
                if (args.length < 3) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cploan apply <amount> <termDays>")); return true; }
                var amt = InputValidator.parsePositiveAmount(args[1], 500_000.0);
                int days;
                try { days = Integer.parseInt(args[2]); } catch (NumberFormatException e) { days = -1; }
                if (amt.isEmpty() || days <= 0) { player.sendMessage(TextUtil.mini("<red>Invalid loan amount or term.")); return true; }
                int term = days;
                async.supplyThenMain(() -> services.loans().applyForLoan(player.getUniqueId(), player.getName(), amt.getAsDouble(), term, null, 0.0),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "repay" -> {
                if (args.length < 3) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cploan repay <loanId> <amount>")); return true; }
                long loanId;
                try { loanId = Long.parseLong(args[1]); } catch (NumberFormatException e) { loanId = -1; }
                var amt = InputValidator.parsePositiveAmount(args[2], 1e9);
                if (loanId <= 0 || amt.isEmpty()) { player.sendMessage(TextUtil.mini("<red>Invalid loan ID or payment.")); return true; }
                long id = loanId;
                async.supplyThenMain(() -> services.loans().repay(player.getUniqueId(), id, amt.getAsDouble()),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "score" -> async.supplyThenMain(() -> services.economy().ensureAccount(player.getUniqueId(), player.getName()), acc -> {
                double rate = services.loans().rateForCreditScore(acc.creditScore());
                player.sendMessage(TextUtil.mini("<aqua>Credit Score: <white>" + acc.creditScore()
                    + " <gray>(Estimated Interest: <gold>" + Math.round(rate * 100) + "%<gray>)"));
            }, null);
            case "list" -> guis.openLoans(player);
            default -> guis.openLoans(player);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return List.of("apply", "repay", "list", "score");
        return List.of();
    }
}
