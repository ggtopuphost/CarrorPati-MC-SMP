package com.carorpati.smp.listener;

import com.carorpati.smp.service.ServiceRegistry;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;

public final class ChunkRestoreListener implements Listener {
    private final ServiceRegistry services;

    public ChunkRestoreListener(ServiceRegistry services) {
        this.services = services;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        services.npcs().restoreForChunk(event.getChunk());
    }
}
