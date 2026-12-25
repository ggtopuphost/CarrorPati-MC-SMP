package com.carorpati.smp.repository;

import com.carorpati.smp.model.LoanRecord;
import com.carorpati.smp.model.LoanStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class LoanRepository {

    public long createLoan(Connection conn, LoanRecord l) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_loans (borrower_uuid, borrower_name, principal, interest_rate, total_due,
                remaining_balance, installments_total, installments_paid, collateral_data, collateral_value,
                collateral_locked, status, next_due_at, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?, ?)
            """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, l.borrowerUuid().toString());
            ps.setString(2, l.borrowerName());
            ps.setDouble(3, l.principal());
            ps.setDouble(4, l.interestRate());
            ps.setDouble(5, l.totalDue());
            ps.setDouble(6, l.remainingBalance());
            ps.setInt(7, l.installmentsTotal());
            ps.setBytes(8, l.collateralData());
            ps.setDouble(9, l.collateralValue());
            ps.setBoolean(10, l.collateralLocked());
            ps.setString(11, l.status().name());
            ps.setLong(12, l.nextDueAt());
            ps.setLong(13, l.createdAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    public Optional<LoanRecord> findById(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_loans WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapLoan(rs)) : Optional.empty();
            }
        }
    }

    public List<LoanRecord> findByBorrower(Connection conn, UUID borrower) throws SQLException {
        List<LoanRecord> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_loans WHERE borrower_uuid = ? ORDER BY created_at DESC")) {
            ps.setString(1, borrower.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(mapLoan(rs));
            }
        }
        return out;
    }

    public List<LoanRecord> findDueActive(Connection conn, long nowMillis) throws SQLException {
        List<LoanRecord> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_loans WHERE status = 'ACTIVE' AND next_due_at <= ?")) {
            ps.setLong(1, nowMillis);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(mapLoan(rs));
            }
        }
        return out;
    }

    public List<LoanRecord> findByStatus(Connection conn, LoanStatus status) throws SQLException {
        List<LoanRecord> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_loans WHERE status = ? ORDER BY created_at DESC")) {
            ps.setString(1, status.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(mapLoan(rs));
            }
        }
        return out;
    }

    public int countActive(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM cp_loans WHERE status = 'ACTIVE'");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public int countActiveForBorrower(Connection conn, UUID borrower) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT COUNT(*) FROM cp_loans WHERE borrower_uuid = ? AND status IN ('PENDING', 'ACTIVE')")) {
            ps.setString(1, borrower.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public boolean transitionStatus(Connection conn, long id, LoanStatus expected, LoanStatus next, boolean lockCollateral) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_loans SET status = ?, collateral_locked = ? WHERE id = ? AND status = ?")) {
            ps.setString(1, next.name());
            ps.setBoolean(2, lockCollateral);
            ps.setLong(3, id);
            ps.setString(4, expected.name());
            return ps.executeUpdate() == 1;
        }
    }

    public void updateRepayment(Connection conn, long id, double newRemaining, int paidCount, long nextDueAt, LoanStatus status, boolean collateralLocked, String processedKey) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            UPDATE cp_loans
            SET remaining_balance = ?, installments_paid = ?, next_due_at = ?, status = ?,
                collateral_locked = ?, last_processed_key = ?
            WHERE id = ?
            """)) {
            ps.setDouble(1, Math.max(0.0, newRemaining));
            ps.setInt(2, paidCount);
            ps.setLong(3, nextDueAt);
            ps.setString(4, status.name());
            ps.setBoolean(5, collateralLocked);
            ps.setString(6, processedKey);
            ps.setLong(7, id);
            ps.executeUpdate();
        }
    }

    private static LoanRecord mapLoan(ResultSet rs) throws SQLException {
        return new LoanRecord(
            rs.getLong("id"),
            UUID.fromString(rs.getString("borrower_uuid")),
            rs.getString("borrower_name"),
            rs.getDouble("principal"),
            rs.getDouble("interest_rate"),
            rs.getDouble("total_due"),
            rs.getDouble("remaining_balance"),
            rs.getInt("installments_total"),
            rs.getInt("installments_paid"),
            rs.getBytes("collateral_data"),
            rs.getDouble("collateral_value"),
            rs.getBoolean("collateral_locked"),
            LoanStatus.valueOf(rs.getString("status")),
            rs.getLong("next_due_at"),
            rs.getString("last_processed_key"),
            rs.getLong("created_at")
        );
    }
}
