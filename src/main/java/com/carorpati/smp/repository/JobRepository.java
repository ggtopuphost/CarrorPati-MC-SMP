package com.carorpati.smp.repository;

import com.carorpati.smp.model.JobMission;
import com.carorpati.smp.model.JobType;
import com.carorpati.smp.model.PlayerJobProfile;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JobRepository {

    public Optional<PlayerJobProfile> find(Connection conn, UUID uuid, JobType type) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_player_jobs WHERE uuid = ? AND job_type = ?")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, type.name());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapProfile(rs)) : Optional.empty();
            }
        }
    }

    public List<PlayerJobProfile> findAllForPlayer(Connection conn, UUID uuid) throws SQLException {
        List<PlayerJobProfile> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_player_jobs WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapProfile(rs));
                }
            }
        }
        return out;
    }

    public int countActiveJobs(Connection conn, UUID uuid) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT COUNT(*) FROM cp_player_jobs WHERE uuid = ? AND active = TRUE")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public void upsertProfile(Connection conn, PlayerJobProfile p) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_player_jobs (uuid, job_type, active, level, xp, total_earned, total_actions, last_switched_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid, job_type) DO UPDATE SET
                active = excluded.active, level = excluded.level, xp = excluded.xp,
                total_earned = excluded.total_earned, total_actions = excluded.total_actions,
                last_switched_at = excluded.last_switched_at
            """)) {
            bind(ps, p);
            ps.executeUpdate();
        } catch (SQLException ex) {
            try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO cp_player_jobs (uuid, job_type, active, level, xp, total_earned, total_actions, last_switched_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    active = VALUES(active), level = VALUES(level), xp = VALUES(xp),
                    total_earned = VALUES(total_earned), total_actions = VALUES(total_actions),
                    last_switched_at = VALUES(last_switched_at)
                """)) {
                bind(ps, p);
                ps.executeUpdate();
            }
        }
    }

    public List<PlayerJobProfile> leaderboard(Connection conn, JobType type, int limit) throws SQLException {
        List<PlayerJobProfile> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_player_jobs WHERE job_type = ? ORDER BY level DESC, xp DESC LIMIT ?")) {
            ps.setString(1, type.name());
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapProfile(rs));
                }
            }
        }
        return out;
    }

    public long createMission(Connection conn, JobMission m) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_job_missions (uuid, job_type, period, description, target_count, progress_count,
                reward_money, reward_xp, claimed, expires_at)
            VALUES (?, ?, ?, ?, ?, 0, ?, ?, FALSE, ?)
            """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, m.uuid().toString());
            ps.setString(2, m.jobType().name());
            ps.setString(3, m.period());
            ps.setString(4, m.description());
            ps.setInt(5, m.targetCount());
            ps.setDouble(6, m.rewardMoney());
            ps.setDouble(7, m.rewardXp());
            ps.setLong(8, m.expiresAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    public List<JobMission> activeMissions(Connection conn, UUID uuid, long nowMillis) throws SQLException {
        List<JobMission> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_job_missions WHERE uuid = ? AND claimed = FALSE AND expires_at > ?")) {
            ps.setString(1, uuid.toString());
            ps.setLong(2, nowMillis);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new JobMission(
                        rs.getLong("id"),
                        UUID.fromString(rs.getString("uuid")),
                        JobType.valueOf(rs.getString("job_type")),
                        rs.getString("period"),
                        rs.getString("description"),
                        rs.getInt("target_count"),
                        rs.getInt("progress_count"),
                        rs.getDouble("reward_money"),
                        rs.getDouble("reward_xp"),
                        rs.getBoolean("claimed"),
                        rs.getLong("expires_at")
                    ));
                }
            }
        }
        return out;
    }

    public void incrementMissionProgress(Connection conn, long missionId, int amount) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_job_missions SET progress_count = progress_count + ? WHERE id = ? AND claimed = FALSE")) {
            ps.setInt(1, amount);
            ps.setLong(2, missionId);
            ps.executeUpdate();
        }
    }

    public boolean markMissionClaimed(Connection conn, long missionId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_job_missions SET claimed = TRUE WHERE id = ? AND claimed = FALSE AND progress_count >= target_count")) {
            ps.setLong(1, missionId);
            return ps.executeUpdate() == 1;
        }
    }

    private static void bind(PreparedStatement ps, PlayerJobProfile p) throws SQLException {
        ps.setString(1, p.uuid().toString());
        ps.setString(2, p.jobType().name());
        ps.setBoolean(3, p.active());
        ps.setInt(4, p.level());
        ps.setDouble(5, p.xp());
        ps.setDouble(6, p.totalEarned());
        ps.setLong(7, p.totalActions());
        ps.setLong(8, p.lastSwitchedAt());
    }

    private static PlayerJobProfile mapProfile(ResultSet rs) throws SQLException {
        return new PlayerJobProfile(
            UUID.fromString(rs.getString("uuid")),
            JobType.valueOf(rs.getString("job_type")),
            rs.getBoolean("active"),
            rs.getInt("level"),
            rs.getDouble("xp"),
            rs.getDouble("total_earned"),
            rs.getLong("total_actions"),
            rs.getLong("last_switched_at")
        );
    }
}
