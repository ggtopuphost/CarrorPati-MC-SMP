package com.carorpati.smp.listener;

import com.carorpati.smp.gui.GuiManager;
import com.carorpati.smp.service.ServiceRegistry;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class NpcInteractListener implements Listener {
    private final ServiceRegistry services;
    private final GuiManager guis;
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();

    public NpcInteractListener(ServiceRegistry services, GuiManager guis) {
        this.services = services;
        this.guis = guis;
    }

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent event) {
        services.npcs().resolveEntity(event.getRightClicked()).ifPresent(npc -> {
            event.setCancelled(true);
            Player player = event.getPlayer();
            long now = System.currentTimeMillis();
            Long last = cooldowns.put(player.getUniqueId(), now);
            if (last != null && now - last < 500L) return;

            String action = npc.actionCommand();
            switch (action) {
                case "GUI:BANK" -> guis.openBank(player);
                case "GUI:MARKET" -> guis.openMarket(player);
                case "GUI:AUCTION" -> guis.openAuctions(player, 1);
                case "GUI:JOBS" -> guis.openJobs(player);
                case "GUI:BUSINESS" -> guis.openBusinesses(player);
                case "GUI:LOANS" -> guis.openLoans(player);
                default -> guis.openMainMenu(player);
            }
        });
    }
}
