package com.carorpati.smp.gui;

import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class EconomyGui {
    private final GuiManager manager;
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public EconomyGui(GuiManager manager, ServiceRegistry services, AsyncExecutor async) {
        this.manager = manager;
        this.services = services;
        this.async = async;
    }

    public void openBank(Player player) {
        async.supplyThenMain(
            () -> services.economy().ensureAccount(player.getUniqueId(), player.getName()),
            acc -> {
                GuiHolder h = manager.create("bank", "<gold>Banking 2.0", 36, null, Material.GRAY_STAINED_GLASS_PANE);
                manager.setButton(h, 11, Material.LIME_DYE, "<green>Deposit ₹1,000",
                    new String[]{"<gray>Wallet: <green>" + TextUtil.formatMoney(acc.cash())},
                    p -> async.supplyThenMain(() -> services.banking().deposit(p.getUniqueId(), 1000.0),
                        r -> { p.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())); openBank(p); }, null));
                manager.setButton(h, 12, Material.EMERALD_BLOCK, "<green>Deposit ₹10,000",
                    new String[]{"<gray>Instant wallet-to-bank deposit."},
                    p -> async.supplyThenMain(() -> services.banking().deposit(p.getUniqueId(), 10000.0),
                        r -> { p.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())); openBank(p); }, null));
                manager.setButton(h, 14, Material.GOLD_INGOT, "<yellow>Withdraw ₹1,000",
                    new String[]{"<gray>Bank: <aqua>" + TextUtil.formatMoney(acc.bank()), "<gray>Requires PIN if configured."},
                    p -> async.supplyThenMain(() -> services.banking().withdraw(p.getUniqueId(), 1000.0, null),
                        r -> { p.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())); openBank(p); }, null));
                manager.setButton(h, 15, Material.DIAMOND, "<aqua>Open 7-Day FD (₹5,000)",
                    new String[]{"<gray>Fixed Deposit earning +4% at maturity."},
                    p -> async.supplyThenMain(() -> services.banking().openFixedDeposit(p.getUniqueId(), 5000.0, 7),
                        r -> { p.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())); openBank(p); }, null));
                manager.setButton(h, 31, Material.ARROW, "<gray>Back to Main Menu", new String[]{}, manager::openMainMenu);
                player.openInventory(h.getInventory());
            },
            err -> player.sendMessage(TextUtil.mini("<red>Bank error: " + err.getMessage()))
        );
    }
}
