package com.carorpati.smp.gui;

import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class ConfirmGui {
    private final GuiManager manager;

    public ConfirmGui(GuiManager manager) {
        this.manager = manager;
    }

    public void open(Player player, String prompt, Runnable onConfirm, Runnable onCancel) {
        GuiHolder holder = manager.create("confirm", "<dark_red>Confirm Action", 27, null, Material.BLACK_STAINED_GLASS_PANE);
        manager.setButton(holder, 11, Material.LIME_CONCRETE, "<green>Confirm",
            new String[]{"<gray>" + prompt, "<green>Click to execute."}, p -> {
                p.closeInventory();
                onConfirm.run();
            });
        manager.setButton(holder, 13, Material.PAPER, "<yellow>Action Summary",
            new String[]{"<white>" + prompt}, p -> p.sendMessage(TextUtil.mini("<yellow>" + prompt)));
        manager.setButton(holder, 15, Material.RED_CONCRETE, "<red>Cancel",
            new String[]{"<gray>Abort without making changes."}, p -> {
                p.closeInventory();
                if (onCancel != null) onCancel.run();
            });
        player.openInventory(holder.getInventory());
    }
}
