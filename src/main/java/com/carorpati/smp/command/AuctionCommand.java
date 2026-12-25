package com.carorpati.smp.command;

import com.carorpati.smp.gui.GuiManager;
import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.ItemSerializer;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;

public final class AuctionCommand implements CommandExecutor, TabCompleter {
    private final ServiceRegistry services;
    private final GuiManager guis;
    private final AsyncExecutor async;

    public AuctionCommand(ServiceRegistry services, GuiManager guis, AsyncExecutor async) {
        this.services = services;
        this.guis = guis;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.mini("<red>Player only.")); return true; }
        if (args.length == 0) { guis.openAuctions(player, 1); return true; }

        switch (args[0].toLowerCase()) {
            case "sell" -> {
                if (args.length < 2) { player.sendMessage(TextUtil.mini("<yellow>Usage: /ah sell <startBid> [buyNow] [hours]")); return true; }
                var hand = player.getInventory().getItemInMainHand();
                if (hand.getType().isAir()) { player.sendMessage(TextUtil.mini("<red>Hold an item to auction.")); return true; }
                var startOpt = InputValidator.parsePositiveAmount(args[1], 1e10);
                if (startOpt.isEmpty()) { player.sendMessage(TextUtil.mini("<red>Invalid starting bid.")); return true; }
                double buyNow = args.length >= 3 ? InputValidator.parsePositiveAmount(args[2], 1e10).orElse(0.0) : 0.0;
                int hours = args.length >= 4 ? (int) parseLong(args[3], 48) : 48;

                byte[] bytes = ItemSerializer.serializeItem(hand.clone());
                String desc = ItemSerializer.describe(hand);
                hand.setAmount(0);
                async.supplyThenMain(
                    () -> services.auctions().createListing(player.getUniqueId(), player.getName(), "GENERAL", desc, bytes, startOpt.getAsDouble(), buyNow, hours),
                    r -> {
                        if (!r.success()) {
                            player.getInventory().addItem(ItemSerializer.deserializeItem(bytes));
                        }
                        player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message()));
                    }, null
                );
            }
            case "bid" -> {
                if (args.length < 3) { player.sendMessage(TextUtil.mini("<yellow>Usage: /ah bid <id> <amount>")); return true; }
                long id = parseLong(args[1], -1);
                var amt = InputValidator.parsePositiveAmount(args[2], 1e10);
                if (id <= 0 || amt.isEmpty()) { player.sendMessage(TextUtil.mini("<red>Invalid listing ID or bid amount.")); return true; }
                async.supplyThenMain(() -> services.auctions().placeBid(player.getUniqueId(), player.getName(), id, amt.getAsDouble()),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "buy" -> {
                if (args.length < 2) { player.sendMessage(TextUtil.mini("<yellow>Usage: /ah buy <id>")); return true; }
                long id = parseLong(args[1], -1);
                async.supplyThenMain(() -> services.auctions().buyNow(player.getUniqueId(), id),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "cancel" -> {
                if (args.length < 2) { player.sendMessage(TextUtil.mini("<yellow>Usage: /ah cancel <id>")); return true; }
                long id = parseLong(args[1], -1);
                async.supplyThenMain(() -> services.auctions().cancelListing(player.getUniqueId(), player.hasPermission("carorpati.admin.auction"), id),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null);
            }
            case "history" -> async.supplyThenMain(() -> services.auctions().history(player.getUniqueId()), bids -> {
                player.sendMessage(TextUtil.mini("<light_purple>Your Recent Auction Bids:"));
                if (bids.isEmpty()) { player.sendMessage(TextUtil.mini("<gray>No bids yet.")); return; }
                for (var b : bids) {
                    player.sendMessage(TextUtil.mini("<gray>AH #" + b.auctionId() + " · <green>" + TextUtil.formatMoney(b.amount())));
                }
            }, null);
            case "claim" -> async.supplyThenMain(() -> services.auctions().unclaimedDeliveries(player.getUniqueId()), items -> {
                if (items.isEmpty()) { player.sendMessage(TextUtil.mini("<gray>No items waiting in escrow delivery queue.")); return; }
                int delivered = 0;
                for (var d : items) {
                    if (player.getInventory().firstEmpty() == -1) {
                        player.sendMessage(TextUtil.mini("<yellow>Inventory full! Remaining items stay safely in escrow."));
                        break;
                    }
                    long deliveryId = d.id();
                    async.supplyThenMain(() -> services.auctions().claimDeliveryRecord(deliveryId), ok -> {
                        if (Boolean.TRUE.equals(ok)) {
                            player.getInventory().addItem(ItemSerializer.deserializeItem(d.itemData()));
                        }
                    }, null);
                    delivered++;
                }
                player.sendMessage(TextUtil.mini("<green>Claiming " + delivered + " item(s) from escrow queue."));
            }, null);
            default -> guis.openAuctions(player, 1);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return List.of("sell", "bid", "buy", "cancel", "history", "claim");
        return List.of();
    }

    private static long parseLong(String s, long fallback) {
        try { return Long.parseLong(s); } catch (NumberFormatException ex) { return fallback; }
    }
}
