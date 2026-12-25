package com.carorpati.smp.repository;

import com.carorpati.smp.model.PlayerAccount;
import com.carorpati.smp.model.TransactionRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class AccountRepository {

    public Optional<PlayerAccount> findByUuid(Connection conn, UUID uuid) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_accounts WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapAccount(rs)) : Optional.empty();
            }
        }
    }

    public Optional<PlayerAccount> findByName(Connection conn, String username) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_accounts WHERE LOWER(username) = LOWER(?) LIMIT 1")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapAccount(rs)) : Optional.empty();
            }
        }
    }

    public void upsertAccount(Connection conn, PlayerAccount acc) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_accounts (uuid, username, cash, bank, gems, tokens, credit_score, prestige_level,
                daily_transferred, transfer_reset_day, last_daily_claim, last_weekly_claim, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET username = excluded.username, updated_at = excluded.updated_at
            """)) {
            ps.setString(1, acc.uuid().toString());
            ps.setString(2, acc.username());
            ps.setDouble(3, acc.cash());
            ps.setDouble(4, acc.bank());
            ps.setDouble(5, acc.gems());
            ps.setDouble(6, acc.tokens());
            ps.setInt(7, acc.creditScore());
            ps.setInt(8, acc.prestigeLevel());
            ps.setDouble(9, acc.dailyTransferred());
            ps.setLong(10, acc.transferResetDay());
            ps.setLong(11, acc.lastDailyClaim());
            ps.setLong(12, acc.lastWeeklyClaim());
            ps.setLong(13, acc.updatedAt());
            ps.executeUpdate();
        } catch (SQLException ex) {
            // Fallback for MySQL ON DUPLICATE KEY syntax if needed
            try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO cp_accounts (uuid, username, cash, bank, gems, tokens, credit_score, prestige_level,
                    daily_transferred, transfer_reset_day, last_daily_claim, last_weekly_claim, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE username = VALUES(username), updated_at = VALUES(updated_at)
                """)) {
                ps.setString(1, acc.uuid().toString());
                ps.setString(2, acc.username());
                ps.setDouble(3, acc.cash());
                ps.setDouble(4, acc.bank());
                ps.setDouble(5, acc.gems());
                ps.setDouble(6, acc.tokens());
                ps.setInt(7, acc.creditScore());
                ps.setInt(8, acc.prestigeLevel());
                ps.setDouble(9, acc.dailyTransferred());
                ps.setLong(10, acc.transferResetDay());
                ps.setLong(11, acc.lastDailyClaim());
                ps.setLong(12, acc.lastWeeklyClaim());
                ps.setLong(13, acc.updatedAt());
                ps.executeUpdate();
            }
        }
    }

    public boolean atomicDebit(Connection conn, UUID uuid, String currency, double amount) throws SQLException {
        String col = safeColumn(currency);
        String sql = "UPDATE cp_accounts SET " + col + " = " + col + " - ?, updated_at = ? WHERE uuid = ? AND " + col + " >= ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, amount);
            ps.setLong(2, System.currentTimeMillis());
            ps.setString(3, uuid.toString());
            ps.setDouble(4, amount);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean atomicCredit(Connection conn, UUID uuid, String currency, double amount, double maxBalance) throws SQLException {
        String col = safeColumn(currency);
        String sql = "UPDATE cp_accounts SET " + col + " = " + col + " + ?, updated_at = ? WHERE uuid = ? AND " + col + " + ? <= ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, amount);
            ps.setLong(2, System.currentTimeMillis());
            ps.setString(3, uuid.toString());
            ps.setDouble(4, amount);
            ps.setDouble(5, maxBalance);
            return ps.executeUpdate() == 1;
        }
    }

    public void updateTransferTracker(Connection conn, UUID uuid, double dailyTransferred, long resetDay) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_accounts SET daily_transferred = ?, transfer_reset_day = ?, updated_at = ? WHERE uuid = ?")) {
            ps.setDouble(1, dailyTransferred);
            ps.setLong(2, resetDay);
            ps.setLong(3, System.currentTimeMillis());
            ps.setString(4, uuid.toString());
            ps.executeUpdate();
        }
    }

    public void updateClaimTimestamp(Connection conn, UUID uuid, boolean weekly, long ts) throws SQLException {
        String col = weekly ? "last_weekly_claim" : "last_daily_claim";
        try (PreparedStatement ps = conn.prepareStatement("UPDATE cp_accounts SET " + col + " = ?, updated_at = ? WHERE uuid = ?")) {
            ps.setLong(1, ts);
            ps.setLong(2, System.currentTimeMillis());
            ps.setString(3, uuid.toString());
            ps.executeUpdate();
        }
    }

    public void updateCreditScore(Connection conn, UUID uuid, int score) throws SQLException {
        int clamped = Math.max(300, Math.min(850, score));
        try (PreparedStatement ps = conn.prepareStatement("UPDATE cp_accounts SET credit_score = ?, updated_at = ? WHERE uuid = ?")) {
            ps.setInt(1, clamped);
            ps.setLong(2, System.currentTimeMillis());
            ps.setString(3, uuid.toString());
            ps.executeUpdate();
        }
    }

    public List<PlayerAccount> topByWealth(Connection conn, int limit, int offset) throws SQLException {
        List<PlayerAccount> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_accounts ORDER BY (cash + bank) DESC LIMIT ? OFFSET ?")) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapAccount(rs));
                }
            }
        }
        return out;
    }

    public List<PlayerAccount> findAll(Connection conn) throws SQLException {
        List<PlayerAccount> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_accounts");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(mapAccount(rs));
            }
        }
        return out;
    }

    public void insertTransaction(Connection conn, TransactionRecord tx) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_transactions (tx_id, idempotency_key, sender_uuid, receiver_uuid, currency,
                amount, fee, tax, tx_type, reference_id, note, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """)) {
            ps.setString(1, tx.txId());
            ps.setString(2, tx.idempotencyKey());
            ps.setString(3, tx.senderUuid() == null ? null : tx.senderUuid().toString());
            ps.setString(4, tx.receiverUuid() == null ? null : tx.receiverUuid().toString());
            ps.setString(5, tx.currency());
            ps.setDouble(6, tx.amount());
            ps.setDouble(7, tx.fee());
            ps.setDouble(8, tx.tax());
            ps.setString(9, tx.txType());
            ps.setString(10, tx.referenceId());
            ps.setString(11, tx.note());
            ps.setLong(12, tx.createdAt());
            ps.executeUpdate();
        }
    }

    public boolean transactionKeyExists(Connection conn, String idempotencyKey) throws SQLException {
        if (idempotencyKey == null) return false;
        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM cp_transactions WHERE idempotency_key = ?")) {
            ps.setString(1, idempotencyKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public List<TransactionRecord> recentTransactions(Connection conn, UUID playerUuid, int limit, int offset) throws SQLException {
        List<TransactionRecord> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("""
            SELECT * FROM cp_transactions
            WHERE sender_uuid = ? OR receiver_uuid = ?
            ORDER BY created_at DESC LIMIT ? OFFSET ?
            """)) {
            String u = playerUuid.toString();
            ps.setString(1, u);
            ps.setString(2, u);
            ps.setInt(3, limit);
            ps.setInt(4, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String s = rs.getString("sender_uuid");
                    String r = rs.getString("receiver_uuid");
                    out.add(new TransactionRecord(
                        rs.getString("tx_id"),
                        rs.getString("idempotency_key"),
                        s == null ? null : UUID.fromString(s),
                        r == null ? null : UUID.fromString(r),
                        rs.getString("currency"),
                        rs.getDouble("amount"),
                        rs.getDouble("fee"),
                        rs.getDouble("tax"),
                        rs.getString("tx_type"),
                        rs.getString("reference_id"),
                        rs.getString("note"),
                        rs.getLong("created_at")
                    ));
                }
            }
        }
        return out;
    }

    public double totalSupply(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COALESCE(SUM(cash + bank), 0) FROM cp_accounts");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getDouble(1) : 0.0;
        }
    }

    public int countAccounts(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM cp_accounts");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static String safeColumn(String currency) {
        return switch (currency.toLowerCase()) {
            case "bank" -> "bank";
            case "gems" -> "gems";
            case "tokens" -> "tokens";
            default -> "cash";
        };
    }

    private static PlayerAccount mapAccount(ResultSet rs) throws SQLException {
        return new PlayerAccount(
            UUID.fromString(rs.getString("uuid")),
            rs.getString("username"),
            rs.getDouble("cash"),
            rs.getDouble("bank"),
            rs.getDouble("gems"),
            rs.getDouble("tokens"),
            rs.getInt("credit_score"),
            rs.getInt("prestige_level"),
            rs.getDouble("daily_transferred"),
            rs.getLong("transfer_reset_day"),
            rs.getLong("last_daily_claim"),
            rs.getLong("last_weekly_claim"),
            rs.getLong("updated_at")
        );
    }
}
