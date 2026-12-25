package com.carorpati.smp.gui;

import com.carorpati.smp.model.PlayerAccount;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class PlayerMenuGui {
    private final GuiManager manager;
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public PlayerMenuGui(GuiManager manager, ServiceRegistry services, AsyncExecutor async) {
        this.manager = manager;
        this.services = services;
        this.async = async;
    }

    public void open(Player player) {
        async.supplyThenMain(
            () -> services.economy().ensureAccount(player.getUniqueId(), player.getName()),
            acc -> render(player, acc),
            err -> player.sendMessage(TextUtil.mini("<red>Failed to load menu: " + err.getMessage()))
        );
    }

    private void render(Player player, PlayerAccount acc) {
        GuiHolder h = manager.create("main_menu", "<dark_gray>CarorPati SMP · Main Menu", 54, null, Material.GRAY_STAINED_GLASS_PANE);
        manager.setButton(h, 10, Material.PLAYER_HEAD, "<gold>Profile: " + player.getName(),
            new String[]{"<gray>Tier: <gold>" + TextUtil.wealthTier(acc.totalWealth()), "<gray>Credit Score: <aqua>" + acc.creditScore(), "<gray>Prestige: <light_purple>" + acc.prestigeLevel()},
            p -> p.performCommand("cpstats"));
        manager.setButton(h, 12, Material.EMERALD, "<green>Wallet & Currencies",
            new String[]{"<gray>Cash: <green>" + TextUtil.formatMoney(acc.cash()), "<gray>Gems: <aqua>" + acc.gems(), "<gray>Tokens: <gold>" + acc.tokens(), "<yellow>Click to claim Daily Reward."},
            p -> async.supplyThenMain(() -> services.economy().claimReward(p.getUniqueId(), false),
                res -> p.sendMessage(TextUtil.mini((res.success() ? "<green>" : "<yellow>") + res.message())), null));
        manager.setButton(h, 14, Material.GOLD_BLOCK, "<yellow>Banking 2.0",
            new String[]{"<gray>Bank Balance: <aqua>" + TextUtil.formatMoney(acc.bank()), "<yellow>Click to open Bank."},
            manager::openBank);
        manager.setButton(h, 16, Material.CHEST, "<aqua>Businesses",
            new String[]{"<gray>Manage companies, staff & products."},
            manager::openBusinesses);
        manager.setButton(h, 28, Material.ENDER_CHEST, "<light_purple>Auction House",
            new String[]{"<gray>Browse escrow-protected auctions."},
            p -> manager.openAuctions(p, 1));
        manager.setButton(h, 30, Material.DIAMOND_PICKAXE, "<blue>Jobs & Progression",
            new String[]{"<gray>10 jobs with missions & perks."},
            manager::openJobs);
        manager.setButton(h, 32, Material.COMPASS, "<green>Dynamic Market",
            new String[]{"<gray>Supply-demand real-time trading."},
            manager::openMarket);
        manager.setButton(h, 34, Material.WRITABLE_BOOK, "<red>Loans & Credit",
            new String[]{"<gray>Borrow, repay & lock collateral."},
            manager::openLoans);
        manager.setButton(h, 40, Material.NETHER_STAR, "<gold>Millionaire Leaderboard",
            new String[]{"<gray>View the top richest players."},
            p -> { p.closeInventory(); p.performCommand("baltop"); });
        manager.setButton(h, 41, Material.EXPERIENCE_BOTTLE, "<aqua>Achievements",
            new String[]{"<gray>View unlocked wealth milestones."},
            p -> { p.closeInventory(); p.performCommand("cpstats"); });
        manager.setButton(h, 42, Material.PAPER, "<white>Transaction History",
            new String[]{"<gray>Inspect recent atomic ledger entries."},
            p -> { p.closeInventory(); p.performCommand("transactions"); });
        manager.setButton(h, 49, Material.COMPARATOR, "<gray>Close Menu",
            new String[]{"<gray>Return to world."}, Player::closeInventory);
        player.openInventory(h.getInventory());
    }
}
