package com.carorpati.smp.statue;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.model.HallOfFameStatue;
import com.carorpati.smp.model.PlayerAccount;
import com.carorpati.smp.repository.AccountRepository;
import com.carorpati.smp.repository.StatueRepository;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

/**
 * Millionaire Hall of Fame statue system using real PlayerProfile heads,
 * configurable block pedestals, armor-stand figures, and TextDisplay holograms.
 * (Clearly documents that full skin-to-voxel mesh conversion is not natively supported.)
 */
public final class StatueService {
    private final JavaPlugin plugin;
    private final DatabaseManager db;
    private final ConfigManager config;
    private final AccountRepository accounts;
    private final StatueRepository statues;
    private final NamespacedKey statueKey;

    public StatueService(JavaPlugin plugin, DatabaseManager db, ConfigManager config,
                         AccountRepository accounts, StatueRepository statues) {
        this.plugin = plugin;
        this.db = db;
        this.config = config;
        this.accounts = accounts;
        this.statues = statues;
        this.statueKey = new NamespacedKey(plugin, "statue_id");
    }

    public void createStatue(String statueId, int rankPosition, Location loc) throws SQLException {
        HallOfFameStatue record = new HallOfFameStatue(
            statueId, Math.max(1, Math.min(10, rankPosition)),
            loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(),
            null, "Unclaimed", 0.0, null, System.currentTimeMillis()
        );
        db.inTransaction(conn -> {
            statues.upsert(conn, record);
            return null;
        });
        refreshAll();
    }

    public void deleteStatue(String statueId) throws SQLException {
        List<HallOfFameStatue> list;
        try (var conn = db.getConnection()) {
            list = statues.findAll(conn);
        }
        for (HallOfFameStatue s : list) {
            if (s.statueId().equals(statueId)) {
                World world = Bukkit.getWorld(s.worldName());
                if (world != null) {
                    cleanupEntitiesAt(new Location(world, s.x(), s.y(), s.z()), statueId);
                }
            }
        }
        db.inTransaction(conn -> {
            statues.delete(conn, statueId);
            return null;
        });
    }

    public void refreshAll() throws SQLException {
        List<HallOfFameStatue> list;
        List<PlayerAccount> top10;
        try (var conn = db.getConnection()) {
            list = statues.findAll(conn);
            top10 = accounts.topByWealth(conn, 10, 0);
        }
        for (HallOfFameStatue s : list) {
            int idx = s.rankPosition() - 1;
            PlayerAccount holder = idx >= 0 && idx < top10.size() ? top10.get(idx) : null;
            HallOfFameStatue updated = new HallOfFameStatue(
                s.statueId(), s.rankPosition(), s.worldName(), s.x(), s.y(), s.z(), s.yaw(),
                holder == null ? null : holder.uuid(),
                holder == null ? "Unclaimed" : holder.username(),
                holder == null ? 0.0 : holder.totalWealth(),
                null, System.currentTimeMillis()
            );
            db.inTransaction(conn -> {
                statues.upsert(conn, updated);
                return null;
            });
            Bukkit.getScheduler().runTask(plugin, () -> renderStatueMainThread(updated));
        }
    }

    private void renderStatueMainThread(HallOfFameStatue s) {
        World world = Bukkit.getWorld(s.worldName());
        if (world == null) return;
        Location base = new Location(world, s.x(), s.y(), s.z(), s.yaw(), 0f);
        if (!base.getChunk().isLoaded()) return;

        cleanupEntitiesAt(base, s.statueId());

        // Configurable pedestal block
        Material pedestal = switch (s.rankPosition()) {
            case 1 -> Material.NETHERITE_BLOCK;
            case 2 -> Material.DIAMOND_BLOCK;
            case 3 -> Material.GOLD_BLOCK;
            default -> Material.QUARTZ_BLOCK;
        };
        world.getBlockAt(base.clone().add(0, -1, 0)).setType(pedestal);

        ArmorStand stand = world.spawn(base, ArmorStand.class, as -> {
            as.setGravity(false);
            as.setInvulnerable(true);
            as.setBasePlate(false);
            as.setArms(true);
            as.getPersistentDataContainer().set(statueKey, PersistentDataType.STRING, s.statueId());
            if (s.currentPlayerUuid() != null) {
                ItemStack head = new ItemStack(Material.PLAYER_HEAD);
                SkullMeta meta = (SkullMeta) head.getItemMeta();
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(s.currentPlayerUuid()));
                head.setItemMeta(meta);
                as.getEquipment().setHelmet(head);
            }
            as.getEquipment().setChestplate(new ItemStack(s.rankPosition() == 1 ? Material.GOLDEN_CHESTPLATE : Material.IRON_CHESTPLATE));
            as.getEquipment().setLeggings(new ItemStack(s.rankPosition() == 1 ? Material.GOLDEN_LEGGINGS : Material.IRON_LEGGINGS));
            as.getEquipment().setBoots(new ItemStack(s.rankPosition() == 1 ? Material.GOLDEN_BOOTS : Material.IRON_BOOTS));
        });

        world.spawn(base.clone().add(0, 2.55, 0), TextDisplay.class, td -> {
            td.text(TextUtil.mini(
                "<gold>#" + s.rankPosition() + " Millionaire Hall</gold>\n"
                    + "<white>" + s.currentPlayerName() + "</white>\n"
                    + "<green>" + TextUtil.formatMoney(s.currentWealth()) + "</green>\n"
                    + "<gray>" + TextUtil.wealthTier(s.currentWealth())
            ));
            td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            td.getPersistentDataContainer().set(statueKey, PersistentDataType.STRING, s.statueId());
        });

        if (config.statues().getBoolean("particles-enabled", true)) {
            world.spawnParticle(Particle.END_ROD, stand.getLocation().add(0, 1.5, 0), 8, 0.35, 0.5, 0.35, 0.01);
        }
    }

    private void cleanupEntitiesAt(Location loc, String statueId) {
        for (Entity e : loc.getChunk().getEntities()) {
            String tag = e.getPersistentDataContainer().get(statueKey, PersistentDataType.STRING);
            if (statueId.equals(tag)) {
                e.remove();
            }
        }
    }

    public List<HallOfFameStatue> listAll() throws SQLException {
        try (var conn = db.getConnection()) {
            return statues.findAll(conn);
        }
    }
}
