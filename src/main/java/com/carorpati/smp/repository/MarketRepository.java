package com.carorpati.smp.repository;

import com.carorpati.smp.model.MarketItem;
import com.carorpati.smp.model.MarketPricePoint;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class MarketRepository {

    public void seedItemIfAbsent(Connection conn, MarketItem item) throws SQLException {
        if (find(conn, item.material()).isPresent()) {
            return;
        }
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_market_items (material, category, base_price, current_price, min_price, max_price,
                supply, demand, stock, volume_24h, admin_override, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, NULL, ?)
            """)) {
            ps.setString(1, item.material());
            ps.setString(2, item.category());
            ps.setDouble(3, item.basePrice());
            ps.setDouble(4, item.currentPrice());
            ps.setDouble(5, item.minPrice());
            ps.setDouble(6, item.maxPrice());
            ps.setDouble(7, item.supply());
            ps.setDouble(8, item.demand());
            ps.setLong(9, item.stock());
            ps.setLong(10, item.updatedAt());
            ps.executeUpdate();
        }
    }

    public Optional<MarketItem> find(Connection conn, String material) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_market_items WHERE material = ?")) {
            ps.setString(1, material.toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapItem(rs)) : Optional.empty();
            }
        }
    }

    public List<MarketItem> findAll(Connection conn) throws SQLException {
        List<MarketItem> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_market_items ORDER BY category, material");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(mapItem(rs));
            }
        }
        return out;
    }

    public void updateItemState(Connection conn, String material, double currentPrice, double supply, double demand, long stock, long volumeDelta) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            UPDATE cp_market_items
            SET current_price = ?, supply = ?, demand = ?, stock = ?, volume_24h = volume_24h + ?, updated_at = ?
            WHERE material = ?
            """)) {
            ps.setDouble(1, currentPrice);
            ps.setDouble(2, supply);
            ps.setDouble(3, demand);
            ps.setLong(4, Math.max(0L, stock));
            ps.setLong(5, volumeDelta);
            ps.setLong(6, System.currentTimeMillis());
            ps.setString(7, material.toUpperCase());
            ps.executeUpdate();
        }
    }

    public void setAdminOverride(Connection conn, String material, Double overridePrice) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_market_items SET admin_override = ?, updated_at = ? WHERE material = ?")) {
            if (overridePrice == null || overridePrice <= 0) {
                ps.setNull(1, Types.DOUBLE);
            } else {
                ps.setDouble(1, overridePrice);
            }
            ps.setLong(2, System.currentTimeMillis());
            ps.setString(3, material.toUpperCase());
            ps.executeUpdate();
        }
    }

    public void appendHistory(Connection conn, String material, double price, double supply, double demand) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_market_history (material, price, supply, demand, recorded_at)
            VALUES (?, ?, ?, ?, ?)
            """)) {
            ps.setString(1, material.toUpperCase());
            ps.setDouble(2, price);
            ps.setDouble(3, supply);
            ps.setDouble(4, demand);
            ps.setLong(5, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    public List<MarketPricePoint> recentHistory(Connection conn, String material, int limit) throws SQLException {
        List<MarketPricePoint> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_market_history WHERE material = ? ORDER BY recorded_at DESC LIMIT ?")) {
            ps.setString(1, material.toUpperCase());
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new MarketPricePoint(
                        rs.getLong("id"),
                        rs.getString("material"),
                        rs.getDouble("price"),
                        rs.getDouble("supply"),
                        rs.getDouble("demand"),
                        rs.getLong("recorded_at")
                    ));
                }
            }
        }
        return out;
    }

    public long totalVolume(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COALESCE(SUM(volume_24h), 0) FROM cp_market_items");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    private static MarketItem mapItem(ResultSet rs) throws SQLException {
        double ov = rs.getDouble("admin_override");
        Double override = rs.wasNull() ? null : ov;
        return new MarketItem(
            rs.getString("material"),
            rs.getString("category"),
            rs.getDouble("base_price"),
            rs.getDouble("current_price"),
            rs.getDouble("min_price"),
            rs.getDouble("max_price"),
            rs.getDouble("supply"),
            rs.getDouble("demand"),
            rs.getLong("stock"),
            rs.getLong("volume_24h"),
            override,
            rs.getLong("updated_at")
        );
    }
}
