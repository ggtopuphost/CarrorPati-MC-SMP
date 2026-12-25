package com.carorpati.smp.repository;

import com.carorpati.smp.model.EconomyEvent;
import com.carorpati.smp.model.EventType;
import com.carorpati.smp.model.GuildTreasury;
import com.carorpati.smp.model.InsurancePolicy;
import com.carorpati.smp.model.PropertyPlot;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class EventRepository {

    public long createEvent(Connection conn, EconomyEvent e) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_economy_events (event_type, title, multiplier, active, started_at, ends_at, metadata_json)
            VALUES (?, ?, ?, TRUE, ?, ?, ?)
            """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, e.eventType().name());
            ps.setString(2, e.title());
            ps.setDouble(3, e.multiplier());
            ps.setLong(4, e.startedAt());
            ps.setLong(5, e.endsAt());
            ps.setString(6, e.metadataJson());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    public List<EconomyEvent> activeEvents(Connection conn, long nowMillis) throws SQLException {
        List<EconomyEvent> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_economy_events WHERE active = TRUE AND ends_at > ?")) {
            ps.setLong(1, nowMillis);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new EconomyEvent(
                        rs.getLong("id"),
                        EventType.valueOf(rs.getString("event_type")),
                        rs.getString("title"),
                        rs.getDouble("multiplier"),
                        rs.getBoolean("active"),
                        rs.getLong("started_at"),
                        rs.getLong("ends_at"),
                        rs.getString("metadata_json")
                    ));
                }
            }
        }
        return out;
    }

    public void deactivateExpired(Connection conn, long nowMillis) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_economy_events SET active = FALSE WHERE active = TRUE AND ends_at <= ?")) {
            ps.setLong(1, nowMillis);
            ps.executeUpdate();
        }
    }

    public void createProperty(Connection conn, PropertyPlot plot) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_properties (plot_name, world_name, x, y, z, owner_uuid, tenant_uuid,
                purchase_price, weekly_rent, rent_due_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """)) {
            ps.setString(1, plot.plotName());
            ps.setString(2, plot.worldName());
            ps.setInt(3, plot.x());
            ps.setInt(4, plot.y());
            ps.setInt(5, plot.z());
            ps.setString(6, plot.ownerUuid() == null ? null : plot.ownerUuid().toString());
            ps.setString(7, plot.tenantUuid() == null ? null : plot.tenantUuid().toString());
            ps.setDouble(8, plot.purchasePrice());
            ps.setDouble(9, plot.weeklyRent());
            ps.setLong(10, plot.rentDueAt());
            ps.executeUpdate();
        }
    }

    public List<PropertyPlot> listProperties(Connection conn) throws SQLException {
        List<PropertyPlot> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_properties ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String ow = rs.getString("owner_uuid");
                String tn = rs.getString("tenant_uuid");
                out.add(new PropertyPlot(
                    rs.getLong("id"),
                    rs.getString("plot_name"),
                    rs.getString("world_name"),
                    rs.getInt("x"),
                    rs.getInt("y"),
                    rs.getInt("z"),
                    ow == null ? null : UUID.fromString(ow),
                    tn == null ? null : UUID.fromString(tn),
                    rs.getDouble("purchase_price"),
                    rs.getDouble("weekly_rent"),
                    rs.getLong("rent_due_at")
                ));
            }
        }
        return out;
    }

    public void createGuildTreasury(Connection conn, GuildTreasury g) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_guild_treasuries (guild_id, guild_name, leader_uuid, balance, tax_rate_percent, created_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """)) {
            ps.setString(1, g.guildId());
            ps.setString(2, g.guildName());
            ps.setString(3, g.leaderUuid().toString());
            ps.setDouble(4, g.balance());
            ps.setDouble(5, g.taxRatePercent());
            ps.setLong(6, g.createdAt());
            ps.executeUpdate();
        }
    }

    public boolean adjustGuildBalance(Connection conn, String guildId, double delta) throws SQLException {
        String sql = delta >= 0
            ? "UPDATE cp_guild_treasuries SET balance = balance + ? WHERE guild_id = ?"
            : "UPDATE cp_guild_treasuries SET balance = balance + ? WHERE guild_id = ? AND balance >= ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, delta);
            ps.setString(2, guildId);
            if (delta < 0) ps.setDouble(3, -delta);
            return ps.executeUpdate() == 1;
        }
    }

    public long createInsurance(Connection conn, InsurancePolicy p) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_insurance_policies (player_uuid, policy_type, coverage_amount, premium_paid, active, expires_at)
            VALUES (?, ?, ?, ?, TRUE, ?)
            """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, p.playerUuid().toString());
            ps.setString(2, p.policyType());
            ps.setDouble(3, p.coverageAmount());
            ps.setDouble(4, p.premiumPaid());
            ps.setLong(5, p.expiresAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }
}
