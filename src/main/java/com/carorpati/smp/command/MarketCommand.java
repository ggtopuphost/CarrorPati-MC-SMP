package com.carorpati.smp.command;

import com.carorpati.smp.gui.GuiManager;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class MarketCommand implements CommandExecutor, TabCompleter {
    private final ServiceRegistry services;
    private final GuiManager guis;
    private final AsyncExecutor async;

    public MarketCommand(ServiceRegistry services, GuiManager guis, AsyncExecutor async) {
        this.services = services;
        this.guis = guis;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.mini("<red>Player only.")); return true; }
        if (args.length == 0) { guis.openMarket(player); return true; }

        switch (args[0].toLowerCase()) {
            case "buy" -> {
                if (args.length < 3) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cpmarket buy <material> <qty>")); return true; }
                String matName = args[1].toUpperCase();
                int qty = parseInt(args[2], -1);
                Material mat = Material.matchMaterial(matName);
                if (mat == null || qty <= 0) { player.sendMessage(TextUtil.mini("<red>Invalid material or quantity.")); return true; }
                async.supplyThenMain(() -> services.market().buy(player.getUniqueId(), matName, qty), r -> {
                    if (r.success()) {
                        player.getInventory().addItem(new ItemStack(mat, qty)).values()
                            .forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
                    }
                    player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message()));
                }, null);
            }
            case "sell" -> {
                if (args.length < 3) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cpmarket sell <material> <qty>")); return true; }
                String matName = args[1].toUpperCase();
                int qty = parseInt(args[2], -1);
                Material mat = Material.matchMaterial(matName);
                if (mat == null || qty <= 0) { player.sendMessage(TextUtil.mini("<red>Invalid material or quantity.")); return true; }
                if (!player.getInventory().containsAtLeast(new ItemStack(mat), qty)) {
                    player.sendMessage(TextUtil.mini("<red>You do not have " + qty + "x " + matName + " in your inventory."));
                    return true;
                }
                player.getInventory().removeItem(new ItemStack(mat, qty));
                async.supplyThenMain(() -> services.market().sell(player.getUniqueId(), matName, qty),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "price" -> {
                if (args.length < 2) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cpmarket price <material>")); return true; }
                async.supplyThenMain(() -> services.market().getItem(args[1]), opt -> {
                    if (opt.isEmpty()) { player.sendMessage(TextUtil.mini("<red>Material not listed.")); return; }
                    var it = opt.get();
                    player.sendMessage(TextUtil.mini("<gold>" + it.material() + " <gray>Buy: <green>" + TextUtil.formatMoney(it.effectiveBuyPrice())
                        + " <dark_gray>| <gray>Range: [" + it.minPrice() + "–" + it.maxPrice() + "] Stock: " + it.stock()));
                }, null);
            }
            case "report" -> async.supplyThenMain(services.market()::allItems, items -> {
                player.sendMessage(TextUtil.mini("<green>Daily Market Snapshot (" + items.size() + " commodities):"));
                items.stream().limit(8).forEach(it ->
                    player.sendMessage(TextUtil.mini("<gray>" + it.material() + ": <green>" + TextUtil.formatMoney(it.effectiveBuyPrice()) + " <dark_gray>(Vol: " + it.volume24h() + ")")));
            }, null);
            default -> guis.openMarket(player);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return List.of("buy", "sell", "price", "report");
        return List.of();
    }

    private static int parseInt(String s, int fallback) {
        try { return Integer.parseInt(s); } catch (NumberFormatException ex) { return fallback; }
    }
}
