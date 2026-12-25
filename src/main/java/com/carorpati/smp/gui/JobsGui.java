package com.carorpati.smp.gui;

import com.carorpati.smp.model.JobType;
import com.carorpati.smp.model.PlayerJobProfile;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.stream.Collectors;

public final class JobsGui {
    private final GuiManager manager;
    private final ServiceRegistry services;
    private final AsyncExecutor async;

    public JobsGui(GuiManager manager, ServiceRegistry services, AsyncExecutor async) {
        this.manager = manager;
        this.services = services;
        this.async = async;
    }

    public void open(Player player) {
        async.supplyThenMain(() -> services.jobs().playerJobs(player.getUniqueId()), profiles -> {
            Map<JobType, PlayerJobProfile> map = profiles.stream()
                .collect(Collectors.toMap(PlayerJobProfile::jobType, p -> p));
            GuiHolder h = manager.create("jobs", "<blue>CarorPati Jobs (10 Professions)", 45, null, Material.GRAY_STAINED_GLASS_PANE);
            int[] slots = {10, 11, 12, 13, 14, 15, 16, 20, 22, 24};
            JobType[] types = JobType.values();
            for (int i = 0; i < types.length; i++) {
                JobType type = types[i];
                PlayerJobProfile p = map.get(type);
                boolean active = p != null && p.active();
                Material mat = switch (type) {
                    case MINER -> Material.DIAMOND_PICKAXE;
                    case FARMER -> Material.GOLDEN_HOE;
                    case HUNTER -> Material.IRON_SWORD;
                    case FISHERMAN -> Material.FISHING_ROD;
                    case LUMBERJACK -> Material.DIAMOND_AXE;
                    case BUILDER -> Material.BRICKS;
                    case MERCHANT -> Material.EMERALD;
                    case BLACKSMITH -> Material.ANVIL;
                    case EXPLORER -> Material.SPYGLASS;
                    case ENCHANTER -> Material.ENCHANTING_TABLE;
                };
                String status = active ? "<green>ACTIVE" : "<gray>Inactive";
                int level = p == null ? 1 : p.level();
                double xp = p == null ? 0.0 : p.xp();
                manager.setButton(h, slots[i], mat, (active ? "<green>" : "<white>") + type.displayName(),
                    new String[]{
                        "<gray>Status: " + status,
                        "<gray>Level: <aqua>" + level + " <dark_gray>(" + TextUtil.formatNumber(xp) + "/" + TextUtil.formatNumber(services.jobs().xpRequiredForLevel(level)) + " XP)",
                        "<yellow>Click to " + (active ? "Leave" : "Join") + " job."
                    }, pl -> async.supplyThenMain(
                        () -> active ? services.jobs().leaveJob(pl.getUniqueId(), type) : services.jobs().joinJob(pl.getUniqueId(), type),
                        r -> { pl.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())); open(pl); }, null
                    ));
            }
            manager.setButton(h, 40, Material.ARROW, "<gray>Back to Main Menu", new String[]{}, manager::openMainMenu);
            player.openInventory(h.getInventory());
        }, null);
    }
}
