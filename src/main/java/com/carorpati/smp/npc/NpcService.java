package com.carorpati.smp.npc;

import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.model.ManagedNpc;
import com.carorpati.smp.model.NpcType;
import com.carorpati.smp.repository.NpcRepository;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persistent NPC registry that restores entities safely on startup and chunk load
 * while preventing duplicate spawns. Does NOT rely solely on setPersistent(true).
 */
public final class NpcService {
    private final JavaPlugin plugin;
    private final DatabaseManager db;
    private final NpcRepository npcs;
    private final NamespacedKey npcIdKey;
    private final Map<String, ManagedNpc> cache = new ConcurrentHashMap<>();

    public NpcService(JavaPlugin plugin, DatabaseManager db, NpcRepository npcs) {
        this.plugin = plugin;
        this.db = db;
        this.npcs = npcs;
        this.npcIdKey = new NamespacedKey(plugin, "npc_id");
    }

    public void loadCacheFromDb() throws SQLException {
        cache.clear();
        try (var conn = db.getConnection()) {
            for (ManagedNpc n : npcs.findAll(conn)) {
                cache.put(n.npcId(), n);
            }
        }
    }

    public ManagedNpc createOrUpdate(String id, NpcType type, String displayName, Location loc, String action) throws SQLException {
        ManagedNpc npc = new ManagedNpc(
            id, type, displayName, loc.getWorld().getName(),
            loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch(),
            null, action, null, System.currentTimeMillis()
        );
        db.inTransaction(conn -> {
            npcs.upsert(conn, npc);
            return null;
        });
        cache.put(id, npc);
        spawnOrReplaceMainThread(npc);
        return npc;
    }

    public void delete(String npcId) throws SQLException {
        ManagedNpc existing = cache.remove(npcId);
        if (existing != null && existing.entityUuid() != null) {
            Entity entity = Bukkit.getEntity(existing.entityUuid());
            if (entity != null) entity.remove();
        }
        db.inTransaction(conn -> {
            npcs.delete(conn, npcId);
            return null;
        });
    }

    public void restoreInLoadedChunks() {
        for (ManagedNpc npc : cache.values()) {
            World world = Bukkit.getWorld(npc.worldName());
            if (world == null) continue;
            int cx = ((int) Math.floor(npc.x())) >> 4;
            int cz = ((int) Math.floor(npc.z())) >> 4;
            if (world.isChunkLoaded(cx, cz)) {
                spawnOrReplaceMainThread(npc);
            }
        }
    }

    public void restoreForChunk(Chunk chunk) {
        String w = chunk.getWorld().getName();
        for (ManagedNpc npc : cache.values()) {
            if (!npc.worldName().equals(w)) continue;
            int cx = ((int) Math.floor(npc.x())) >> 4;
            int cz = ((int) Math.floor(npc.z())) >> 4;
            if (cx == chunk.getX() && cz == chunk.getZ()) {
                spawnOrReplaceMainThread(npc);
            }
        }
    }

    public void spawnOrReplaceMainThread(ManagedNpc npc) {
        World world = Bukkit.getWorld(npc.worldName());
        if (world == null) return;
        Location loc = new Location(world, npc.x(), npc.y(), npc.z(), npc.yaw(), npc.pitch());

        // Deduplicate any existing entities carrying this NPC key in the chunk
        for (Entity entity : loc.getChunk().getEntities()) {
            String tag = entity.getPersistentDataContainer().get(npcIdKey, PersistentDataType.STRING);
            if (npc.npcId().equals(tag)) {
                entity.remove();
            }
        }

        Villager villager = world.spawn(loc, Villager.class, v -> {
            v.customName(TextUtil.mini(npc.displayName()));
            v.setCustomNameVisible(true);
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setCollidable(false);
            v.setRemoveWhenFarAway(false);
            v.setProfession(professionFor(npc.npcType()));
            v.getPersistentDataContainer().set(npcIdKey, PersistentDataType.STRING, npc.npcId());
        });
        UUID entityUuid = villager.getUniqueId();
        ManagedNpc updated = new ManagedNpc(
            npc.npcId(), npc.npcType(), npc.displayName(), npc.worldName(),
            npc.x(), npc.y(), npc.z(), npc.yaw(), npc.pitch(),
            npc.skinName(), npc.actionCommand(), entityUuid, npc.createdAt()
        );
        cache.put(npc.npcId(), updated);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                db.inTransaction(conn -> {
                    npcs.updateEntityUuid(conn, npc.npcId(), entityUuid);
                    return null;
                });
            } catch (SQLException ex) {
                plugin.getLogger().warning("Failed to update NPC entity UUID: " + ex.getMessage());
            }
        });
    }

    public Optional<ManagedNpc> resolveEntity(Entity entity) {
        if (entity == null) return Optional.empty();
        String id = entity.getPersistentDataContainer().get(npcIdKey, PersistentDataType.STRING);
        return id == null ? Optional.empty() : Optional.ofNullable(cache.get(id));
    }

    public List<ManagedNpc> listAll() {
        return List.copyOf(cache.values());
    }

    public NamespacedKey getNpcIdKey() {
        return npcIdKey;
    }

    private static Villager.Profession professionFor(NpcType type) {
        return switch (type) {
            case BANKER -> Villager.Profession.LIBRARIAN;
            case MARKET_TRADER -> Villager.Profession.CARTOGRAPHER;
            case AUCTION_AGENT -> Villager.Profession.CLERIC;
            case JOB_MASTER -> Villager.Profession.TOOLSMITH;
            case BUSINESS_MANAGER -> Villager.Profession.MASON;
            case SHOPKEEPER -> Villager.Profession.FARMER;
            case CUSTOM_ADMIN -> Villager.Profession.NITWIT;
        };
    }
}
