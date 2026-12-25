package com.carorpati.smp.gui;

import com.carorpati.smp.model.MarketItem;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class MarketGui {
    private final GuiManager manager;
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public MarketGui(GuiManager manager, ServiceRegistry services, AsyncExecutor async) {
        this.manager = manager;
        this.services = services;
        this.async = async;
    }

    public void open(Player player) {
        double spread = manager.config().market().getDouble("algorithm.spread-percent", 0.06);
        async.supplyThenMain(services.market()::allItems, items -> {
            GuiHolder h = manager.create("market", "<green>Dynamic Supply-Demand Market", 54, null, Material.GRAY_STAINED_GLASS_PANE);
            int slot = 0;
            for (MarketItem item : items) {
                if (slot >= 45) break;
                Material mat = Material.matchMaterial(item.material());
                if (mat == null) mat = Material.EMERALD;
                double buy = item.effectiveBuyPrice();
                double sell = item.effectiveSellPrice(spread);
                manager.setButton(h, slot++, mat, "<gold>" + item.material(),
                    new String[]{
                        "<gray>Category: <white>" + item.category(),
                        "<gray>Buy Price: <green>" + TextUtil.formatMoney(buy),
                        "<gray>Sell Price: <yellow>" + TextUtil.formatMoney(sell),
                        "<gray>Supply/Demand: <aqua>" + Math.round(item.supply()) + " / " + Math.round(item.demand()),
                        "<gray>Stock: <white>" + item.stock(),
                        "<yellow>Click to buy 1x (use /cpmarket sell for sales)."
                    }, p -> async.supplyThenMain(() -> services.market().buy(p.getUniqueId(), item.material(), 1),
                        r -> { p.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())); open(p); }, null));
            }
            manager.setButton(h, 49, Material.ARROW, "<gray>Back to Main Menu", new String[]{}, manager::openMainMenu);
            player.openInventory(h.getInventory());
        }, null);
    }
}
