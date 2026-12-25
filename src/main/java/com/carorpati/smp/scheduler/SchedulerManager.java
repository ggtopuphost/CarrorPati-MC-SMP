package com.carorpati.smp.scheduler;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public final class SchedulerManager {
    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final ServiceRegistry services;
    private final AsyncExecutor async;
    private final List<BukkitTask> tasks = new ArrayList<>();

    public SchedulerManager(JavaPlugin plugin, ConfigManager config, ServiceRegistry services, AsyncExecutor async) {
        this.plugin = plugin;
        this.config = config;
        this.services = services;
        this.async = async;
    }

    public void startAll() {
        long auctionTicks = Math.max(10L, config.main().getLong("auction.settlement-interval-seconds", 30L)) * 20L;
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> async.runAsync(() -> {
            try {
                services.auctions().settleExpiredAuctions();
                services.events().cleanupExpired();
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Auction/event scheduler error", ex);
            }
        }), 100L, auctionTicks));

        long marketTicks = Math.max(30L, config.market().getLong("algorithm.recalculate-interval-seconds", 60L)) * 20L;
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> async.runAsync(() -> {
            try {
                services.market().runRebalanceCycle();
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Market rebalance error", ex);
            }
        }), 200L, marketTicks));

        long financeTicks = 1200L; // Every 60s check idempotent daily interest, FD maturities, loans, payroll
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> async.runAsync(() -> {
            try {
                services.banking().processDailyInterestAndMaturities();
                services.loans().processDueInstallments();
                services.businesses().runScheduledPayroll();
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Financial scheduler error", ex);
            }
        }), 300L, financeTicks));

        long statueTicks = Math.max(5L, config.statues().getLong("refresh-interval-minutes", 15L)) * 60L * 20L;
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> async.runAsync(() -> {
            try {
                services.statues().refreshAll();
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Statue refresh error", ex);
            }
        }), 400L, statueTicks));

        if (config.main().getBoolean("database.backups.enabled", true)) {
            long backupTicks = Math.max(60L, config.main().getLong("database.backups.interval-minutes", 360L)) * 60L * 20L;
            tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> async.runAsync(() -> {
                try {
                    services.backups().createBackup();
                } catch (Exception ex) {
                    plugin.getLogger().log(Level.WARNING, "Scheduled backup failed", ex);
                }
            }), backupTicks, backupTicks));
        }
    }

    public void stopAll() {
        for (BukkitTask task : tasks) {
            task.cancel();
        }
        tasks.clear();
    }
}
