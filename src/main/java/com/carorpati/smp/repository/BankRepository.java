package com.carorpati.smp.repository;

import com.carorpati.smp.model.BankAccount;
import com.carorpati.smp.model.FixedDeposit;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class BankRepository {

    public BankAccount getOrCreate(Connection conn, UUID uuid) throws SQLException {
        Optional<BankAccount> existing = find(conn, uuid);
        if (existing.isPresent()) {
            return existing.get();
        }
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_bank_security (uuid, branch_id, failed_attempts, locked_until, frozen, last_interest_day)
            VALUES (?, 'central', 0, 0, FALSE, 0)
            """)) {
            ps.setString(1, uuid.toString());
            ps.executeUpdate();
        }
        return new BankAccount(uuid, "central", null, null, 0, 0L, false, 0L, null);
    }

    public Optional<BankAccount> find(Connection conn, UUID uuid) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_bank_security WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(new BankAccount(
                    UUID.fromString(rs.getString("uuid")),
                    rs.getString("branch_id"),
                    rs.getString("pin_hash"),
                    rs.getString("pin_salt"),
                    rs.getInt("failed_attempts"),
                    rs.getLong("locked_until"),
                    rs.getBoolean("frozen"),
                    rs.getLong("last_interest_day"),
                    rs.getBytes("safe_box_data")
                ));
            }
        }
    }

    public void updatePin(Connection conn, UUID uuid, String hash, String salt) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_bank_security SET pin_hash = ?, pin_salt = ?, failed_attempts = 0, locked_until = 0 WHERE uuid = ?")) {
            ps.setString(1, hash);
            ps.setString(2, salt);
            ps.setString(3, uuid.toString());
            ps.executeUpdate();
        }
    }

    public void updateLockState(Connection conn, UUID uuid, int failedAttempts, long lockedUntil) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_bank_security SET failed_attempts = ?, locked_until = ? WHERE uuid = ?")) {
            ps.setInt(1, failedAttempts);
            ps.setLong(2, lockedUntil);
            ps.setString(3, uuid.toString());
            ps.executeUpdate();
        }
    }

    public void setFrozen(Connection conn, UUID uuid, boolean frozen) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE cp_bank_security SET frozen = ? WHERE uuid = ?")) {
            ps.setBoolean(1, frozen);
            ps.setString(2, uuid.toString());
            ps.executeUpdate();
        }
    }

    public boolean markInterestPaidForDay(Connection conn, UUID uuid, long epochDay) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_bank_security SET last_interest_day = ? WHERE uuid = ? AND last_interest_day < ?")) {
            ps.setLong(1, epochDay);
            ps.setString(2, uuid.toString());
            ps.setLong(3, epochDay);
            return ps.executeUpdate() == 1;
        }
    }

    public void saveSafeBox(Connection conn, UUID uuid, byte[] data) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE cp_bank_security SET safe_box_data = ? WHERE uuid = ?")) {
            ps.setBytes(1, data);
            ps.setString(2, uuid.toString());
            ps.executeUpdate();
        }
    }

    public long createFixedDeposit(Connection conn, FixedDeposit fd) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_fixed_deposits (owner_uuid, principal, rate, term_days, created_at, matures_at, claimed)
            VALUES (?, ?, ?, ?, ?, ?, FALSE)
            """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, fd.ownerUuid().toString());
            ps.setDouble(2, fd.principal());
            ps.setDouble(3, fd.rate());
            ps.setInt(4, fd.termDays());
            ps.setLong(5, fd.createdAt());
            ps.setLong(6, fd.maturesAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    public List<FixedDeposit> findMaturedUnclaimed(Connection conn, long nowMillis) throws SQLException {
        List<FixedDeposit> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_fixed_deposits WHERE claimed = FALSE AND matures_at <= ?")) {
            ps.setLong(1, nowMillis);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapFd(rs));
                }
            }
        }
        return out;
    }

    public List<FixedDeposit> findByOwner(Connection conn, UUID owner) throws SQLException {
        List<FixedDeposit> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT * FROM cp_fixed_deposits WHERE owner_uuid = ? ORDER BY created_at DESC")) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapFd(rs));
                }
            }
        }
        return out;
    }

    public boolean markFixedDepositClaimed(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_fixed_deposits SET claimed = TRUE WHERE id = ? AND claimed = FALSE")) {
            ps.setLong(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    private static FixedDeposit mapFd(ResultSet rs) throws SQLException {
        return new FixedDeposit(
            rs.getLong("id"),
            UUID.fromString(rs.getString("owner_uuid")),
            rs.getDouble("principal"),
            rs.getDouble("rate"),
            rs.getInt("term_days"),
            rs.getLong("created_at"),
            rs.getLong("matures_at"),
            rs.getBoolean("claimed")
        );
    }
}
