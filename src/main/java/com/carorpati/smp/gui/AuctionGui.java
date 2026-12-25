package com.carorpati.smp.gui;

import com.carorpati.smp.model.AuctionListing;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.ItemSerializer;
import com.carorpati.smp.util.TextUtil;
import com.carorpati.smp.util.TimeUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public final class AuctionGui {
    private final GuiManager manager;
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public AuctionGui(GuiManager manager, ServiceRegistry services, AsyncExecutor async) {
        this.manager = manager;
        this.services = services;
        this.async = async;
    }

    public void open(Player player, int page) {
        int safePage = Math.max(1, page);
        async.supplyThenMain(() -> services.auctions().browse(null, safePage, 45), list -> render(player, list, safePage),
            err -> player.sendMessage(TextUtil.mini("<red>Auction error: " + err.getMessage())));
    }

    private void render(Player player, List<AuctionListing> list, int page) {
        GuiHolder h = manager.create("auction", "<light_purple>Auction House · Page " + page, 54, null, Material.GRAY_STAINED_GLASS_PANE);
        long now = System.currentTimeMillis();
        int slot = 0;
        for (AuctionListing a : list) {
            if (slot >= 45) break;
            ItemStack preview;
            try {
                preview = ItemSerializer.deserializeItem(a.itemData());
            } catch (Exception ex) {
                preview = new ItemStack(Material.BARRIER);
            }
            ItemMeta meta = preview.getItemMeta();
            meta.lore(List.of(
                TextUtil.mini("<gray>Seller: <white>" + a.sellerName()),
                TextUtil.mini("<gray>Current Bid: <green>" + TextUtil.formatMoney(a.currentBid() > 0 ? a.currentBid() : a.startingBid())),
                TextUtil.mini(a.buyNowPrice() > 0 ? "<gray>Buy Now: <gold>" + TextUtil.formatMoney(a.buyNowPrice()) : "<gray>Bid only"),
                TextUtil.mini("<gray>Ends in: <aqua>" + TimeUtil.formatDuration(a.expiresAt() - now)),
                TextUtil.mini("<yellow>Click: Buy Now (or /ah bid " + a.id() + " <amount>)")
            ));
            preview.setItemMeta(meta);
            int curSlot = slot++;
            h.getInventory().setItem(curSlot, preview);
            h.setHandler(curSlot, e -> {
                e.setCancelled(true);
                if (a.buyNowPrice() > 0) {
                    manager.openConfirm(player, "Buy AH #" + a.id() + " for " + TextUtil.formatMoney(a.buyNowPrice()) + "?",
                        () -> async.supplyThenMain(() -> services.auctions().buyNow(player.getUniqueId(), a.id()),
                            r -> { player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())); open(player, page); }, null),
                        () -> open(player, page));
                } else {
                    player.sendMessage(TextUtil.mini("<yellow>Use <white>/ah bid " + a.id() + " <amount></white> to bid."));
                }
            });
        }
        if (page > 1) manager.setButton(h, 45, Material.ARROW, "<yellow>Previous Page", new String[]{}, p -> open(p, page - 1));
        manager.setButton(h, 48, Material.HOPPER, "<aqua>Claim Deliveries", new String[]{"<gray>Receive won/cancelled items."},
            p -> { p.closeInventory(); p.performCommand("cpauction claim"); });
        manager.setButton(h, 49, Material.BARRIER, "<gray>Back to Main Menu", new String[]{}, manager::openMainMenu);
        manager.setButton(h, 53, Material.ARROW, "<yellow>Next Page", new String[]{}, p -> open(p, page + 1));
        player.openInventory(h.getInventory());
    }
}
