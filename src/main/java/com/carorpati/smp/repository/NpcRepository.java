package com.carorpati.smp.repository;

import com.carorpati.smp.model.ManagedNpc;
import com.carorpati.smp.model.NpcType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class NpcRepository {

    public void upsert(Connection conn, ManagedNpc npc) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_npcs (npc_id, npc_type, display_name, world_name, x, y, z, yaw, pitch,
                skin_name, action_command, entity_uuid, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(npc_id) DO UPDATE SET
                npc_type = excluded.npc_type, display_name = excluded.display_name,
                world_name = excluded.world_name, x = excluded.x, y = excluded.y, z = excluded.z,
                yaw = excluded.yaw, pitch = excluded.pitch, skin_name = excluded.skin_name,
                action_command = excluded.action_command, entity_uuid = excluded.entity_uuid
            """)) {
            bind(ps, npc);
            ps.executeUpdate();
        } catch (SQLException ex) {
            try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO cp_npcs (npc_id, npc_type, display_name, world_name, x, y, z, yaw, pitch,
                    skin_name, action_command, entity_uuid, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    npc_type = VALUES(npc_type), display_name = VALUES(display_name),
                    world_name = VALUES(world_name), x = VALUES(x), y = VALUES(y), z = VALUES(z),
                    yaw = VALUES(yaw), pitch = VALUES(pitch), skin_name = VALUES(skin_name),
                    action_command = VALUES(action_command), entity_uuid = VALUES(entity_uuid)
                """)) {
                bind(ps, npc);
                ps.executeUpdate();
            }
        }
    }

    public Optional<ManagedNpc> findById(Connection conn, String npcId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_npcs WHERE npc_id = ?")) {
            ps.setString(1, npcId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public List<ManagedNpc> findAll(Connection conn) throws SQLException {
        List<ManagedNpc> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_npcs ORDER BY npc_id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) out.add(map(rs));
        }
        return out;
    }

    public void updateEntityUuid(Connection conn, String npcId, UUID entityUuid) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE cp_npcs SET entity_uuid = ? WHERE npc_id = ?")) {
            ps.setString(1, entityUuid == null ? null : entityUuid.toString());
            ps.setString(2, npcId);
            ps.executeUpdate();
        }
    }

    public void delete(Connection conn, String npcId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM cp_npcs WHERE npc_id = ?")) {
            ps.setString(1, npcId);
            ps.executeUpdate();
        }
    }

    private static void bind(PreparedStatement ps, ManagedNpc n) throws SQLException {
        ps.setString(1, n.npcId());
        ps.setString(2, n.npcType().name());
        ps.setString(3, n.displayName());
        ps.setString(4, n.worldName());
        ps.setDouble(5, n.x());
        ps.setDouble(6, n.y());
        ps.setDouble(7, n.z());
        ps.setFloat(8, n.yaw());
        ps.setFloat(9, n.pitch());
        ps.setString(10, n.skinName());
        ps.setString(11, n.actionCommand());
        ps.setString(12, n.entityUuid() == null ? null : n.entityUuid().toString());
        ps.setLong(13, n.createdAt());
    }

    private static ManagedNpc map(ResultSet rs) throws SQLException {
        String e = rs.getString("entity_uuid");
        return new ManagedNpc(
            rs.getString("npc_id"),
            NpcType.valueOf(rs.getString("npc_type")),
            rs.getString("display_name"),
            rs.getString("world_name"),
            rs.getDouble("x"),
            rs.getDouble("y"),
            rs.getDouble("z"),
            rs.getFloat("yaw"),
            rs.getFloat("pitch"),
            rs.getString("skin_name"),
            rs.getString("action_command"),
            e == null ? null : UUID.fromString(e),
            rs.getLong("created_at")
        );
    }
}
