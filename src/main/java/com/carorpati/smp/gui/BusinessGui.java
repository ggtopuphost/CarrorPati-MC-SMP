package com.carorpati.smp.gui;

import com.carorpati.smp.model.Business;
import com.carorpati.smp.model.BusinessProduct;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

public final class BusinessGui {
    private final GuiManager manager;
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public BusinessGui(GuiManager manager, ServiceRegistry services, AsyncExecutor async) {
        this.manager = manager;
        this.services = services;
        this.async = async;
    }

    public void open(Player player) {
        async.supplyThenMain(services.businesses()::listAll, list -> renderList(player, list),
            err -> player.sendMessage(TextUtil.mini("<red>Failed to load businesses: " + err.getMessage())));
    }

    private void renderList(Player player, List<Business> list) {
        GuiHolder h = manager.create("businesses", "<aqua>Business Directory", 54, null, Material.GRAY_STAINED_GLASS_PANE);
        int slot = 0;
        for (Business b : list) {
            if (slot >= 45) break;
            manager.setButton(h, slot++, Material.CHEST, "<gold>" + b.name(),
                new String[]{
                    "<gray>Category: <white>" + b.category().displayName(),
                    "<gray>Level: <aqua>" + b.level() + " · Rep: " + b.reputation(),
                    "<gray>Balance: <green>" + TextUtil.formatMoney(b.balance()),
                    "<gray>Net Profit: <green>" + TextUtil.formatMoney(b.netProfit()),
                    "<yellow>Click to browse storefront."
                }, p -> openProducts(p, b));
        }
        manager.setButton(h, 49, Material.ARROW, "<gray>Back to Main Menu", new String[]{}, manager::openMainMenu);
        player.openInventory(h.getInventory());
    }

    private void openProducts(Player player, Business b) {
        async.supplyThenMain(() -> services.businesses().listProducts(b.id()), products -> {
            GuiHolder h = manager.create("biz_products", "<gold>" + b.name() + " · Products", 54, null, Material.GRAY_STAINED_GLASS_PANE);
            int slot = 0;
            for (BusinessProduct prod : products) {
                if (slot >= 45) break;
                manager.setButton(h, slot++, Material.EMERALD, "<white>" + prod.itemLabel(),
                    new String[]{
                        "<gray>Price: <green>" + TextUtil.formatMoney(prod.unitPrice()),
                        "<gray>Stock: <aqua>" + prod.stockQty(),
                        "<gray>Sold: <white>" + prod.soldQty(),
                        "<yellow>Click to buy 1x (escrow delivered)."
                    }, p -> async.supplyThenMain(() -> services.businesses().purchaseProduct(p.getUniqueId(), prod.id(), 1),
                        r -> { p.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())); openProducts(p, b); }, null));
            }
            if (b.ownerUuid().equals(player.getUniqueId())) {
                manager.setButton(h, 52, Material.ANVIL, "<gold>Upgrade Business",
                    new String[]{"<gray>Current Level: " + b.level()},
                    p -> async.supplyThenMain(() -> services.businesses().upgradeBusiness(p.getUniqueId(), b.id()),
                        r -> p.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null));
            }
            manager.setButton(h, 49, Material.ARROW, "<gray>Back to Businesses", new String[]{}, this::open);
            player.openInventory(h.getInventory());
        }, null);
    }
}
