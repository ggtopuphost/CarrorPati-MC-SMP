package com.carorpati.smp.command;

import com.carorpati.smp.gui.GuiManager;
import com.carorpati.smp.model.BusinessCategory;
import com.carorpati.smp.model.BusinessRank;
import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.ItemSerializer;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;

public final class BusinessCommand implements CommandExecutor, TabCompleter {
    private final ServiceRegistry services;
    private final GuiManager guis;
    private final AsyncExecutor async;

    public BusinessCommand(ServiceRegistry services, GuiManager guis, AsyncExecutor async) {
        this.services = services;
        this.guis = guis;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.mini("<red>Player only.")); return true; }
        if (args.length == 0 || "list".equalsIgnoreCase(args[0])) { guis.openBusinesses(player); return true; }

        switch (args[0].toLowerCase()) {
            case "create" -> {
                if (args.length < 3) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cpbusiness create <category> <name>")); return true; }
                BusinessCategory cat;
                try { cat = BusinessCategory.valueOf(args[1].toUpperCase()); } catch (IllegalArgumentException e) {
                    player.sendMessage(TextUtil.mini("<red>Invalid category.")); return true;
                }
                String name = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                async.supplyThenMain(() -> services.businesses().createBusiness(player.getUniqueId(), name, cat),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "stock" -> {
                if (args.length < 3) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cpbusiness stock <bizId> <unitPrice>")); return true; }
                long bizId = parseLong(args[1]);
                var price = InputValidator.parsePositiveAmount(args[2], 1e9);
                var hand = player.getInventory().getItemInMainHand();
                if (bizId <= 0 || price.isEmpty() || hand.getType().isAir()) {
                    player.sendMessage(TextUtil.mini("<red>Hold an item and provide valid bizId & price.")); return true;
                }
                int qty = hand.getAmount();
                var single = hand.clone();
                single.setAmount(1);
                byte[] bytes = ItemSerializer.serializeItem(single);
                String desc = ItemSerializer.describe(single);
                hand.setAmount(0);
                async.supplyThenMain(() -> services.businesses().addProduct(player.getUniqueId(), bizId, bytes, desc, price.getAsDouble(), qty),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "hire" -> {
                if (args.length < 5) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cpbusiness hire <bizId> <player> <rank> <salary>")); return true; }
                long bizId = parseLong(args[1]);
                var target = Bukkit.getOfflinePlayer(args[2]);
                BusinessRank rank;
                try { rank = BusinessRank.valueOf(args[3].toUpperCase()); } catch (IllegalArgumentException e) {
                    player.sendMessage(TextUtil.mini("<red>Ranks: TRAINEE, CLERK, SUPERVISOR, MANAGER")); return true;
                }
                double salary = InputValidator.parsePositiveAmount(args[4], 1e7).orElse(0.0);
                async.supplyThenMain(() -> services.businesses().hireEmployee(player.getUniqueId(), bizId, target.getUniqueId(), args[2], rank, salary),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "fire" -> {
                if (args.length < 3) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cpbusiness fire <bizId> <player>")); return true; }
                long bizId = parseLong(args[1]);
                var target = Bukkit.getOfflinePlayer(args[2]);
                async.supplyThenMain(() -> services.businesses().fireEmployee(player.getUniqueId(), bizId, target.getUniqueId()),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "upgrade" -> {
                if (args.length < 2) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cpbusiness upgrade <bizId>")); return true; }
                async.supplyThenMain(() -> services.businesses().upgradeBusiness(player.getUniqueId(), parseLong(args[1])),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "delete" -> {
                if (args.length < 2) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cpbusiness delete <bizId>")); return true; }
                long id = parseLong(args[1]);
                guis.openConfirm(player, "Permanently delete business #" + id + "?",
                    () -> async.supplyThenMain(() -> services.businesses().deleteBusiness(player.getUniqueId(), player.hasPermission("carorpati.admin.business"), id),
                        r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null), null);
            }
            default -> guis.openBusinesses(player);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return List.of("create", "list", "stock", "hire", "fire", "upgrade", "delete");
        if (args.length == 2 && "create".equalsIgnoreCase(args[0])) {
            return Arrays.stream(BusinessCategory.values()).map(Enum::name).toList();
        }
        return List.of();
    }

    private static long parseLong(String s) {
        try { return Long.parseLong(s); } catch (NumberFormatException ex) { return -1L; }
    }
}
