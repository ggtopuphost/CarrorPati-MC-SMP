package com.carorpati.smp.listener;

import com.carorpati.smp.security.AntiExploitTracker;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerLifecycleListener implements Listener {
    private final ServiceRegistry services;
    private final AsyncExecutor async;
    private final AntiExploitTracker tracker;

    public PlayerLifecycleListener(ServiceRegistry services, AsyncExecutor async, AntiExploitTracker tracker) {
        this.services = services;
        this.async = async;
        this.tracker = tracker;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        tracker.recordMovement(player.getUniqueId());
        async.runAsync(() -> {
            try {
                services.economy().ensureAccount(player.getUniqueId(), player.getName());
            } catch (Exception ignored) {
                // Logged by DB manager on failure
            }
        });
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.hasChangedBlock()) {
            tracker.recordMovement(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        tracker.clearPlayer(event.getPlayer().getUniqueId());
    }
}
