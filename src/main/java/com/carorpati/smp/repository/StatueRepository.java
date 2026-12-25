package com.carorpati.smp.repository;

import com.carorpati.smp.model.HallOfFameStatue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class StatueRepository {

    public void upsert(Connection conn, HallOfFameStatue s) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_statues (statue_id, rank_position, world_name, x, y, z, yaw,
                current_player_uuid, current_player_name, current_wealth, hologram_uuid, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(statue_id) DO UPDATE SET
                rank_position = excluded.rank_position, world_name = excluded.world_name,
                x = excluded.x, y = excluded.y, z = excluded.z, yaw = excluded.yaw,
                current_player_uuid = excluded.current_player_uuid,
                current_player_name = excluded.current_player_name,
                current_wealth = excluded.current_wealth,
                hologram_uuid = excluded.hologram_uuid,
                updated_at = excluded.updated_at
            """)) {
            bind(ps, s);
            ps.executeUpdate();
        } catch (SQLException ex) {
            try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO cp_statues (statue_id, rank_position, world_name, x, y, z, yaw,
                    current_player_uuid, current_player_name, current_wealth, hologram_uuid, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    rank_position = VALUES(rank_position), world_name = VALUES(world_name),
                    x = VALUES(x), y = VALUES(y), z = VALUES(z), yaw = VALUES(yaw),
                    current_player_uuid = VALUES(current_player_uuid),
                    current_player_name = VALUES(current_player_name),
                    current_wealth = VALUES(current_wealth),
                    hologram_uuid = VALUES(hologram_uuid),
                    updated_at = VALUES(updated_at)
                """)) {
                bind(ps, s);
                ps.executeUpdate();
            }
        }
    }

    public List<HallOfFameStatue> findAll(Connection conn) throws SQLException {
        List<HallOfFameStatue> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_statues ORDER BY rank_position ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String pu = rs.getString("current_player_uuid");
                String hu = rs.getString("hologram_uuid");
                out.add(new HallOfFameStatue(
                    rs.getString("statue_id"),
                    rs.getInt("rank_position"),
                    rs.getString("world_name"),
                    rs.getDouble("x"),
                    rs.getDouble("y"),
                    rs.getDouble("z"),
                    rs.getFloat("yaw"),
                    pu == null ? null : UUID.fromString(pu),
                    rs.getString("current_player_name"),
                    rs.getDouble("current_wealth"),
                    hu == null ? null : UUID.fromString(hu),
                    rs.getLong("updated_at")
                ));
            }
        }
        return out;
    }

    public void delete(Connection conn, String statueId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM cp_statues WHERE statue_id = ?")) {
            ps.setString(1, statueId);
            ps.executeUpdate();
        }
    }

    private static void bind(PreparedStatement ps, HallOfFameStatue s) throws SQLException {
        ps.setString(1, s.statueId());
        ps.setInt(2, s.rankPosition());
        ps.setString(3, s.worldName());
        ps.setDouble(4, s.x());
        ps.setDouble(5, s.y());
        ps.setDouble(6, s.z());
        ps.setFloat(7, s.yaw());
        ps.setString(8, s.currentPlayerUuid() == null ? null : s.currentPlayerUuid().toString());
        ps.setString(9, s.currentPlayerName());
        ps.setDouble(10, s.currentWealth());
        ps.setString(11, s.hologramUuid() == null ? null : s.hologramUuid().toString());
        ps.setLong(12, s.updatedAt());
    }
}
