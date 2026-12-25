package com.carorpati.smp.repository;

import com.carorpati.smp.model.AuctionBid;
import com.carorpati.smp.model.AuctionListing;
import com.carorpati.smp.model.AuctionStatus;
import com.carorpati.smp.model.DeliveryItem;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class AuctionRepository {

    public long createListing(Connection conn, AuctionListing l) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_auctions (seller_uuid, seller_name, category, item_label, item_data,
                starting_bid, current_bid, buy_now_price, status, created_at, expires_at)
            VALUES (?, ?, ?, ?, ?, ?, 0, ?, 'ACTIVE', ?, ?)
            """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, l.sellerUuid().toString());
            ps.setString(2, l.sellerName());
            ps.setString(3, l.category());
            ps.setString(4, l.itemLabel());
            ps.setBytes(5, l.itemData());
            ps.setDouble(6, l.startingBid());
            ps.setDouble(7, l.buyNowPrice());
            ps.setLong(8, l.createdAt());
            ps.setLong(9, l.expiresAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    public Optional<AuctionListing> findById(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_auctions WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapListing(rs)) : Optional.empty();
            }
        }
    }

    public List<AuctionListing> activeListings(Connection conn, String search, int limit, int offset) throws SQLException {
        List<AuctionListing> out = new ArrayList<>();
        String sql = search == null || search.isBlank()
            ? "SELECT * FROM cp_auctions WHERE status = 'ACTIVE' ORDER BY expires_at ASC LIMIT ? OFFSET ?"
            : "SELECT * FROM cp_auctions WHERE status = 'ACTIVE' AND LOWER(item_label) LIKE LOWER(?) ORDER BY expires_at ASC LIMIT ? OFFSET ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (search == null || search.isBlank()) {
                ps.setInt(1, limit);
                ps.setInt(2, offset);
            } else {
                ps.setString(1, "%" + search + "%");
                ps.setInt(2, limit);
                ps.setInt(3, offset);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapListing(rs));
                }
            }
        }
        return out;
    }

    public List<AuctionListing> findExpiredActive(Connection conn, long nowMillis) throws SQLException {
        List<AuctionListing> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_auctions WHERE status = 'ACTIVE' AND expires_at <= ?")) {
            ps.setLong(1, nowMillis);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapListing(rs));
                }
            }
        }
        return out;
    }

    public int countActive(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM cp_auctions WHERE status = 'ACTIVE'");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public int countActiveBySeller(Connection conn, UUID seller) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT COUNT(*) FROM cp_auctions WHERE status = 'ACTIVE' AND seller_uuid = ?")) {
            ps.setString(1, seller.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public boolean atomicUpdateBid(Connection conn, long auctionId, double amount, UUID bidderUuid, String bidderName) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            UPDATE cp_auctions
            SET current_bid = ?, highest_bidder_uuid = ?, highest_bidder_name = ?
            WHERE id = ? AND status = 'ACTIVE' AND current_bid < ?
            """)) {
            ps.setDouble(1, amount);
            ps.setString(2, bidderUuid.toString());
            ps.setString(3, bidderName);
            ps.setLong(4, auctionId);
            ps.setDouble(5, amount);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean atomicTransitionStatus(Connection conn, long auctionId, AuctionStatus expected, AuctionStatus next) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_auctions SET status = ?, settled_at = ? WHERE id = ? AND status = ?")) {
            ps.setString(1, next.name());
            ps.setLong(2, System.currentTimeMillis());
            ps.setLong(3, auctionId);
            ps.setString(4, expected.name());
            return ps.executeUpdate() == 1;
        }
    }

    public void insertBid(Connection conn, long auctionId, UUID bidderUuid, String bidderName, double amount) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_auction_bids (auction_id, bidder_uuid, bidder_name, amount, refunded, created_at)
            VALUES (?, ?, ?, ?, FALSE, ?)
            """)) {
            ps.setLong(1, auctionId);
            ps.setString(2, bidderUuid.toString());
            ps.setString(3, bidderName);
            ps.setDouble(4, amount);
            ps.setLong(5, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    public List<AuctionBid> historyForPlayer(Connection conn, UUID playerUuid, int limit) throws SQLException {
        List<AuctionBid> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_auction_bids WHERE bidder_uuid = ? ORDER BY created_at DESC LIMIT ?")) {
            ps.setString(1, playerUuid.toString());
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new AuctionBid(
                        rs.getLong("id"),
                        rs.getLong("auction_id"),
                        UUID.fromString(rs.getString("bidder_uuid")),
                        rs.getString("bidder_name"),
                        rs.getDouble("amount"),
                        rs.getBoolean("refunded"),
                        rs.getLong("created_at")
                    ));
                }
            }
        }
        return out;
    }

    public void enqueueDelivery(Connection conn, UUID playerUuid, String source, String label, byte[] itemData) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_delivery_queue (player_uuid, source, item_label, item_data, claimed, created_at)
            VALUES (?, ?, ?, ?, FALSE, ?)
            """)) {
            ps.setString(1, playerUuid.toString());
            ps.setString(2, source);
            ps.setString(3, label);
            ps.setBytes(4, itemData);
            ps.setLong(5, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    public List<DeliveryItem> unclaimedDeliveries(Connection conn, UUID playerUuid) throws SQLException {
        List<DeliveryItem> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_delivery_queue WHERE player_uuid = ? AND claimed = FALSE ORDER BY created_at ASC")) {
            ps.setString(1, playerUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new DeliveryItem(
                        rs.getLong("id"),
                        UUID.fromString(rs.getString("player_uuid")),
                        rs.getString("source"),
                        rs.getString("item_label"),
                        rs.getBytes("item_data"),
                        rs.getBoolean("claimed"),
                        rs.getLong("created_at")
                    ));
                }
            }
        }
        return out;
    }

    public boolean markDeliveryClaimed(Connection conn, long deliveryId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_delivery_queue SET claimed = TRUE WHERE id = ? AND claimed = FALSE")) {
            ps.setLong(1, deliveryId);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean insertPendingRefundIdempotent(Connection conn, String key, UUID playerUuid, double amount, String reason) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            SELECT 1 FROM cp_pending_refunds WHERE idempotency_key = ?
            """)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return false;
            }
        }
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_pending_refunds (idempotency_key, player_uuid, amount, reason, processed, created_at)
            VALUES (?, ?, ?, ?, FALSE, ?)
            """)) {
            ps.setString(1, key);
            ps.setString(2, playerUuid.toString());
            ps.setDouble(3, amount);
            ps.setString(4, reason);
            ps.setLong(5, System.currentTimeMillis());
            ps.executeUpdate();
            return true;
        }
    }

    private static AuctionListing mapListing(ResultSet rs) throws SQLException {
        String hUuid = rs.getString("highest_bidder_uuid");
        long settled = rs.getLong("settled_at");
        return new AuctionListing(
            rs.getLong("id"),
            UUID.fromString(rs.getString("seller_uuid")),
            rs.getString("seller_name"),
            rs.getString("category"),
            rs.getString("item_label"),
            rs.getBytes("item_data"),
            rs.getDouble("starting_bid"),
            rs.getDouble("current_bid"),
            rs.getDouble("buy_now_price"),
            hUuid == null ? null : UUID.fromString(hUuid),
            rs.getString("highest_bidder_name"),
            AuctionStatus.valueOf(rs.getString("status")),
            rs.getLong("created_at"),
            rs.getLong("expires_at"),
            rs.wasNull() ? null : settled
        );
    }
}
