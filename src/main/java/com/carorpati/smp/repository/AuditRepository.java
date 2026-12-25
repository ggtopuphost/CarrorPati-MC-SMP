package com.carorpati.smp.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class AuditRepository {
    public record AuditEntry(long id, UUID actorUuid, String actorName, String action, String target, String details, long createdAt) {}

    public void log(Connection conn, UUID actorUuid, String actorName, String action, String target, String details) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_audit_logs (actor_uuid, actor_name, action, target, details, created_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """)) {
            ps.setString(1, actorUuid == null ? null : actorUuid.toString());
            ps.setString(2, actorName);
            ps.setString(3, action);
            ps.setString(4, target);
            ps.setString(5, details);
            ps.setLong(6, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    public List<AuditEntry> recent(Connection conn, int limit) throws SQLException {
        List<AuditEntry> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_audit_logs ORDER BY created_at DESC LIMIT ?")) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String a = rs.getString("actor_uuid");
                    out.add(new AuditEntry(
                        rs.getLong("id"),
                        a == null ? null : UUID.fromString(a),
                        rs.getString("actor_name"),
                        rs.getString("action"),
                        rs.getString("target"),
                        rs.getString("details"),
                        rs.getLong("created_at")
                    ));
                }
            }
        }
        return out;
    }
}
