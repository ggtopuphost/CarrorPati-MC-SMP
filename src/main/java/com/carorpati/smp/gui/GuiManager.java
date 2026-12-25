package com.carorpati.smp.gui;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.util.function.Consumer;

public final class GuiManager {
    private final ConfigManager config;
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public GuiManager(ConfigManager config, ServiceRegistry services, AsyncExecutor async) {
        this.config = config;
        this.services = services;
        this.async = async;
    }

    public GuiHolder create(String id, String titleMini, int size, String requiredPerm, Material filler) {
        GuiHolder holder = new GuiHolder(id, requiredPerm);
        Inventory inv = Bukkit.createInventory(holder, size, TextUtil.mini(titleMini));
        holder.setInventory(inv);
        if (filler != null) {
            var pane = GuiItemFactory.filler(filler);
            for (int i = 0; i < size; i++) {
                inv.setItem(i, pane);
            }
        }
        return holder;
    }

    public void setButton(GuiHolder holder, int slot, Material material, String name, String[] lore, Consumer<Player> onClick) {
        holder.getInventory().setItem(slot, GuiItemFactory.button(material, name, lore));
        holder.setHandler(slot, event -> {
            event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player) {
                if (holder.requiredPermission() != null && !player.hasPermission(holder.requiredPermission())) {
                    player.sendMessage(TextUtil.mini("<red>Access denied."));
                    player.closeInventory();
                    return;
                }
                onClick.accept(player);
            }
        });
    }

    public void openMainMenu(Player player) {
        new PlayerMenuGui(this, services, async).open(player);
    }

    public void openBank(Player player) {
        new EconomyGui(this, services, async).openBank(player);
    }

    public void openBusinesses(Player player) {
        new BusinessGui(this, services, async).open(player);
    }

    public void openAuctions(Player player, int page) {
        new AuctionGui(this, services, async).open(player, page);
    }

    public void openJobs(Player player) {
        new JobsGui(this, services, async).open(player);
    }

    public void openMarket(Player player) {
        new MarketGui(this, services, async).open(player);
    }

    public void openLoans(Player player) {
        new LoanGui(this, services, async).open(player);
    }

    public void openAdmin(Player player) {
        new AdminGui(this, services, async).open(player);
    }

    public void openConfirm(Player player, String prompt, Runnable onConfirm, Runnable onCancel) {
        new ConfirmGui(this).open(player, prompt, onConfirm, onCancel);
    }

    public ConfigManager config() {
        return config;
    }
}
