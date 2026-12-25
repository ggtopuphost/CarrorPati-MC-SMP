package com.carorpati.smp.gui;

import com.carorpati.smp.model.LoanRecord;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class LoanGui {
    private final GuiManager manager;
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public LoanGui(GuiManager manager, ServiceRegistry services, AsyncExecutor async) {
        this.manager = manager;
        this.services = services;
        this.async = async;
    }

    public void open(Player player) {
        async.supplyThenMain(() -> services.loans().playerLoans(player.getUniqueId()), list -> {
            GuiHolder h = manager.create("loans", "<red>Loans & Credit Bureau", 45, null, Material.GRAY_STAINED_GLASS_PANE);
            manager.setButton(h, 4, Material.PAPER, "<gold>Quick Apply: ₹5,000 (10 Days)",
                new String[]{"<gray>Auto-approved if credit score >= 600."},
                p -> async.supplyThenMain(() -> services.loans().applyForLoan(p.getUniqueId(), p.getName(), 5000.0, 10, null, 0.0),
                    r -> { p.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())); open(p); }, null));
            int slot = 18;
            for (LoanRecord l : list) {
                if (slot >= 36) break;
                manager.setButton(h, slot++, Material.WRITABLE_BOOK, "<yellow>Loan #" + l.id() + " · " + l.status(),
                    new String[]{
                        "<gray>Principal: <white>" + TextUtil.formatMoney(l.principal()),
                        "<gray>Remaining: <red>" + TextUtil.formatMoney(l.remainingBalance()),
                        "<gray>Rate: <aqua>" + Math.round(l.interestRate() * 100) + "%",
                        "<yellow>Click to pay ₹1,000 installment."
                    }, p -> async.supplyThenMain(() -> services.loans().repay(p.getUniqueId(), l.id(), 1000.0),
                        r -> { p.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())); open(p); }, null));
            }
            manager.setButton(h, 40, Material.ARROW, "<gray>Back to Main Menu", new String[]{}, manager::openMainMenu);
            player.openInventory(h.getInventory());
        }, null);
    }
}
