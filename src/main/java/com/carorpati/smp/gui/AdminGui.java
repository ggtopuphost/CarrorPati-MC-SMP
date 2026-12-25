package com.carorpati.smp.gui;

import com.carorpati.smp.model.EventType;
import com.carorpati.smp.security.PermissionNodes;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * Complete 18-section Admin Console GUI (/cpadmin) with permission validation
 * and confirmation prompts for dangerous actions.
 */
public final class AdminGui {
    private final GuiManager manager;
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public AdminGui(GuiManager manager, ServiceRegistry services, AsyncExecutor async) {
        this.manager = manager;
        this.services = services;
        this.async = async;
    }

    public void open(Player player) {
        if (!player.hasPermission(PermissionNodes.ADMIN)) {
            player.sendMessage(TextUtil.mini("<red>Missing permission: " + PermissionNodes.ADMIN));
            return;
        }
        async.supplyThenMain(() -> new DashboardStats(
            services.economy().totalAccounts(),
            services.economy().totalEconomySupply(),
            services.businesses().countBusinesses(),
            services.auctions().countActive(),
            services.loans().countActive(),
            services.market().totalVolume()
        ), stats -> render(player, stats), err -> player.sendMessage(TextUtil.mini("<red>Admin load failed: " + err.getMessage())));
    }

    private void render(Player player, DashboardStats s) {
        GuiHolder h = manager.create("admin", "<dark_red>CarorPati Admin Console (18 Sections)", 54,
            PermissionNodes.ADMIN, Material.BLACK_STAINED_GLASS_PANE);

        manager.setButton(h, 0, Material.EMERALD, "<green>1. Economy Management",
            new String[]{"<gray>Total Supply: <green>" + TextUtil.formatMoney(s.supply()), "<gray>Click to view top wealth."},
            p -> p.performCommand("baltop"));
        manager.setButton(h, 1, Material.PLAYER_HEAD, "<gold>2. Player Management",
            new String[]{"<gray>Registered Accounts: <white>" + s.players()},
            p -> p.performCommand("cpstats"));
        manager.setButton(h, 2, Material.CHEST, "<aqua>3. Business Management",
            new String[]{"<gray>Total Businesses: <white>" + s.businesses()},
            manager::openBusinesses);
        manager.setButton(h, 3, Material.NAME_TAG, "<yellow>4. Employee Management",
            new String[]{"<gray>Trigger scheduled payroll run."},
            p -> async.supplyThenMain(() -> services.businesses().runScheduledPayroll(),
                c -> p.sendMessage(TextUtil.mini("<green>Payroll processed for " + c + " employee(s).")), null));
        manager.setButton(h, 4, Material.ENDER_CHEST, "<light_purple>5. Auction Management",
            new String[]{"<gray>Active Auctions: <white>" + s.auctions()},
            p -> manager.openAuctions(p, 1));
        manager.setButton(h, 5, Material.HOPPER, "<aqua>6. Escrow Management",
            new String[]{"<gray>Force settle expired auctions now."},
            p -> async.supplyThenMain(services.auctions()::settleExpiredAuctions,
                c -> p.sendMessage(TextUtil.mini("<green>Settled " + c + " expired auction(s).")), null));
        manager.setButton(h, 6, Material.DIAMOND_PICKAXE, "<blue>7. Jobs Management",
            new String[]{"<gray>Inspect all 10 job definitions."},
            manager::openJobs);
        manager.setButton(h, 7, Material.COMPASS, "<green>8. Market Management",
            new String[]{"<gray>24h Volume: <white>" + s.marketVolume(), "<red>Click to trigger Market Crash (confirmed)."},
            p -> manager.openConfirm(p, "Trigger global Market Crash (-35% demand)?",
                () -> async.supplyThenMain(() -> { services.market().triggerCrash(0.35); return true; },
                    ok -> p.sendMessage(TextUtil.mini("<red>Market crash triggered.")), null), () -> open(p)));
        manager.setButton(h, 8, Material.GOLD_BLOCK, "<yellow>9. Banking Management",
            new String[]{"<gray>Run idempotent daily interest cycle."},
            p -> async.supplyThenMain(services.banking()::processDailyInterestAndMaturities,
                c -> p.sendMessage(TextUtil.mini("<green>Processed " + c + " interest/FD event(s).")), null));
        manager.setButton(h, 9, Material.WRITABLE_BOOK, "<red>10. Loan Management",
            new String[]{"<gray>Active Loans: <white>" + s.loans(), "<gray>Click to process due installments."},
            p -> async.supplyThenMain(services.loans()::processDueInstallments,
                c -> p.sendMessage(TextUtil.mini("<green>Processed " + c + " due loan installment(s).")), null));
        manager.setButton(h, 10, Material.VILLAGER_SPAWN_EGG, "<gold>11. NPC Management",
            new String[]{"<gray>Loaded NPCs: <white>" + services.npcs().listAll().size(), "<gray>Click to restore loaded chunks."},
            p -> { services.npcs().restoreInLoadedChunks(); p.sendMessage(TextUtil.mini("<green>NPCs restored.")); });
        manager.setButton(h, 11, Material.ARMOR_STAND, "<gold>12. Statue Management",
            new String[]{"<gray>Click to refresh Hall of Fame statues."},
            p -> async.supplyThenMain(() -> { services.statues().refreshAll(); return true; },
                ok -> p.sendMessage(TextUtil.mini("<green>Hall of Fame statues refreshed.")), null));
        manager.setButton(h, 12, Material.BEACON, "<light_purple>13. Event Management",
            new String[]{"<gray>Click to launch 2x Money Printer (2h)."},
            p -> async.supplyThenMain(() -> services.events().startEvent(EventType.MONEY_PRINTER, "Money Printer Rush", 2.0, 2),
                r -> p.sendMessage(TextUtil.mini("<green>" + r.message())), null));
        manager.setButton(h, 13, Material.GOLD_NUGGET, "<yellow>14. Tax Management",
            new String[]{"<gray>Transfer Tax: <white>" + manager.config().main().getDouble("economy.transfer-tax-percent") + "%", "<gray>Business Tax: <white>" + manager.config().businesses().getDouble("sales-tax-percent") + "%"},
            p -> p.sendMessage(TextUtil.mini("<yellow>Edit taxes in config.yml then run /cpreload.")));
        manager.setButton(h, 14, Material.COMPARATOR, "<white>15. Plugin Settings",
            new String[]{"<gray>Click to reload YAML configs safely."},
            p -> p.performCommand("cpreload"));
        manager.setButton(h, 15, Material.COMMAND_BLOCK, "<aqua>16. Database Management",
            new String[]{"<gray>Engine: <white>" + manager.config().databaseType(), "<gray>Click to create immediate backup."},
            p -> p.performCommand("cpbackup create"));
        manager.setButton(h, 16, Material.BOOK, "<gray>17. Audit Logs",
            new String[]{"<gray>Inspect recent admin actions."},
            p -> async.supplyThenMain(() -> {
                try (var c = ((com.carorpati.smp.CarorPatiSMP) org.bukkit.Bukkit.getPluginManager().getPlugin("CarorPatiSMP")).database().getConnection()) {
                    return services.audit().recent(c, 8);
                }
            }, entries -> entries.forEach(e -> p.sendMessage(TextUtil.mini("<gray>[" + e.action() + "] <white>" + e.actorName() + " -> " + e.target()))), null));
        manager.setButton(h, 17, Material.MAP, "<green>18. Analytics Overview",
            new String[]{
                "<gray>Players: <white>" + s.players(),
                "<gray>Supply: <green>" + TextUtil.formatMoney(s.supply()),
                "<gray>Businesses: <white>" + s.businesses(),
                "<gray>Active Auctions: <white>" + s.auctions(),
                "<gray>Active Loans: <white>" + s.loans(),
                "<gray>Market Vol: <white>" + s.marketVolume()
            }, p -> p.performCommand("cpdebug status"));

        manager.setButton(h, 49, Material.BARRIER, "<red>Close Admin Console", new String[]{}, Player::closeInventory);
        player.openInventory(h.getInventory());
    }

    private record DashboardStats(int players, double supply, int businesses, int auctions, int loans, long marketVolume) {}
}
