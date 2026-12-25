package com.carorpati.smp.gui;

import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

public final class GuiHolder implements InventoryHolder {
    private final String guiId;
    private final String requiredPermission;
    private final Map<Integer, Consumer<InventoryClickEvent>> handlers = new HashMap<>();
    private Inventory inventory;

    public GuiHolder(String guiId, String requiredPermission) {
        this.guiId = guiId;
        this.requiredPermission = requiredPermission;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    public void setHandler(int slot, Consumer<InventoryClickEvent> handler) {
        handlers.put(slot, handler);
    }

    public Consumer<InventoryClickEvent> handlerFor(int slot) {
        return handlers.get(slot);
    }

    public String guiId() {
        return guiId;
    }

    public String requiredPermission() {
        return requiredPermission;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
