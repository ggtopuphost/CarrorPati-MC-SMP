package com.carorpati.smp.listener;

import com.carorpati.smp.model.JobType;
import com.carorpati.smp.security.AntiExploitTracker;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.SmithItemEvent;
import org.bukkit.event.player.PlayerFishEvent;

/**
 * Automatic job XP & payout listener with anti-exploit placed-block tracking.
 */
public final class JobActivityListener implements Listener {
    private final ServiceRegistry services;
    private final AsyncExecutor async;
    private final AntiExploitTracker tracker;

    public JobActivityListener(ServiceRegistry services, AsyncExecutor async, AntiExploitTracker tracker) {
        this.services = services;
        this.async = async;
        this.tracker = tracker;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        var b = event.getBlock();
        tracker.recordBlockPlaced(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        if (b.getType().isSolid()) {
            grant(event.getPlayer(), JobType.BUILDER);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        var b = event.getBlock();
        if (tracker.wasRecentlyPlaced(b.getWorld().getName(), b.getX(), b.getY(), b.getZ())) {
            return; // Block was placed by a player — prevent infinite XP farming
        }
        Material mat = b.getType();
        if (mat.name().endsWith("_ORE") || mat == Material.ANCIENT_DEBRIS) {
            grant(event.getPlayer(), JobType.MINER);
        } else if (mat.name().endsWith("_LOG") || mat.name().endsWith("_STEM")) {
            grant(event.getPlayer(), JobType.LUMBERJACK);
        } else if (b.getBlockData() instanceof Ageable ageable && ageable.getAge() >= ageable.getMaximumAge()) {
            grant(event.getPlayer(), JobType.FARMER);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer != null && event.getEntity() instanceof Monster) {
            grant(killer, JobType.HUNTER);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
            grant(event.getPlayer(), JobType.FISHERMAN);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        grant(event.getEnchanter(), JobType.ENCHANTER);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSmith(SmithItemEvent event) {
        if (event.getWhoClicked() instanceof Player player) {
            grant(player, JobType.BLACKSMITH);
        }
    }

    private void grant(Player player, JobType job) {
        double mult = services.events().activeJobMultiplier();
        async.supplyThenMain(
            () -> services.jobs().rewardAction(player.getUniqueId(), job, mult),
            opt -> opt.ifPresent(outcome -> {
                if (outcome.leveledUp()) {
                    player.sendMessage(TextUtil.mini(
                        "<gold>Level Up!</gold> <green>" + outcome.type().displayName()
                            + "</green> reached <white>Level " + outcome.level()
                            + "</white> (+" + TextUtil.formatMoney(outcome.levelBonus()) + ")!"
                    ));
                }
            }),
            null
        );
    }
}
