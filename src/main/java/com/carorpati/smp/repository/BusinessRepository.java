package com.carorpati.smp.repository;

import com.carorpati.smp.model.Business;
import com.carorpati.smp.model.BusinessCategory;
import com.carorpati.smp.model.BusinessEmployee;
import com.carorpati.smp.model.BusinessProduct;
import com.carorpati.smp.model.BusinessRank;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class BusinessRepository {

    public long create(Connection conn, String name, BusinessCategory category, UUID ownerUuid) throws SQLException {
        long now = System.currentTimeMillis();
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_businesses (name, category, owner_uuid, level, reputation, balance,
                total_revenue, total_expenses, tax_paid, last_payroll_at, created_at)
            VALUES (?, ?, ?, 1, 100, 0, 0, 0, 0, ?, ?)
            """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, category.name());
            ps.setString(3, ownerUuid.toString());
            ps.setLong(4, now);
            ps.setLong(5, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    public Optional<Business> findById(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_businesses WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapBusiness(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Business> findByName(Connection conn, String name) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_businesses WHERE LOWER(name) = LOWER(?)")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapBusiness(rs)) : Optional.empty();
            }
        }
    }

    public List<Business> findAll(Connection conn) throws SQLException {
        List<Business> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_businesses ORDER BY total_revenue DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(mapBusiness(rs));
            }
        }
        return out;
    }

    public List<Business> findByOwner(Connection conn, UUID owner) throws SQLException {
        List<Business> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_businesses WHERE owner_uuid = ?")) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapBusiness(rs));
                }
            }
        }
        return out;
    }

    public int countAll(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM cp_businesses");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public boolean atomicDebitBalance(Connection conn, long businessId, double amount) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_businesses SET balance = balance - ?, total_expenses = total_expenses + ? WHERE id = ? AND balance >= ?")) {
            ps.setDouble(1, amount);
            ps.setDouble(2, amount);
            ps.setLong(3, businessId);
            ps.setDouble(4, amount);
            return ps.executeUpdate() == 1;
        }
    }

    public void recordSaleRevenue(Connection conn, long businessId, double netAmount, double gross, double tax) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            UPDATE cp_businesses
            SET balance = balance + ?, total_revenue = total_revenue + ?, tax_paid = tax_paid + ?, reputation = reputation + 1
            WHERE id = ?
            """)) {
            ps.setDouble(1, netAmount);
            ps.setDouble(2, gross);
            ps.setDouble(3, tax);
            ps.setLong(4, businessId);
            ps.executeUpdate();
        }
    }

    public void upgradeLevel(Connection conn, long businessId, int newLevel) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE cp_businesses SET level = ? WHERE id = ?")) {
            ps.setInt(1, newLevel);
            ps.setLong(2, businessId);
            ps.executeUpdate();
        }
    }

    public void transferOwnership(Connection conn, long businessId, UUID newOwner) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE cp_businesses SET owner_uuid = ? WHERE id = ?")) {
            ps.setString(1, newOwner.toString());
            ps.setLong(2, businessId);
            ps.executeUpdate();
        }
    }

    public void delete(Connection conn, long businessId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM cp_businesses WHERE id = ?")) {
            ps.setLong(1, businessId);
            ps.executeUpdate();
        }
    }

    public void addEmployee(Connection conn, BusinessEmployee emp) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_business_employees (business_id, employee_uuid, employee_name, rank_name, salary, last_paid_at, hired_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """)) {
            ps.setLong(1, emp.businessId());
            ps.setString(2, emp.employeeUuid().toString());
            ps.setString(3, emp.employeeName());
            ps.setString(4, emp.rank().name());
            ps.setDouble(5, emp.salary());
            ps.setLong(6, emp.lastPaidAt());
            ps.setLong(7, emp.hiredAt());
            ps.executeUpdate();
        }
    }

    public void removeEmployee(Connection conn, long businessId, UUID employeeUuid) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "DELETE FROM cp_business_employees WHERE business_id = ? AND employee_uuid = ?")) {
            ps.setLong(1, businessId);
            ps.setString(2, employeeUuid.toString());
            ps.executeUpdate();
        }
    }

    public List<BusinessEmployee> employees(Connection conn, long businessId) throws SQLException {
        List<BusinessEmployee> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_business_employees WHERE business_id = ?")) {
            ps.setLong(1, businessId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new BusinessEmployee(
                        rs.getLong("business_id"),
                        UUID.fromString(rs.getString("employee_uuid")),
                        rs.getString("employee_name"),
                        BusinessRank.valueOf(rs.getString("rank_name")),
                        rs.getDouble("salary"),
                        rs.getLong("last_paid_at"),
                        rs.getLong("hired_at")
                    ));
                }
            }
        }
        return out;
    }

    public long addProduct(Connection conn, long businessId, byte[] itemData, String label, double unitPrice, int qty) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_business_products (business_id, item_data, item_label, unit_price, stock_qty, sold_qty)
            VALUES (?, ?, ?, ?, ?, 0)
            """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, businessId);
            ps.setBytes(2, itemData);
            ps.setString(3, label);
            ps.setDouble(4, unitPrice);
            ps.setInt(5, qty);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    public Optional<BusinessProduct> findProduct(Connection conn, long productId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_business_products WHERE id = ?")) {
            ps.setLong(1, productId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapProduct(rs)) : Optional.empty();
            }
        }
    }

    public List<BusinessProduct> products(Connection conn, long businessId) throws SQLException {
        List<BusinessProduct> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM cp_business_products WHERE business_id = ?")) {
            ps.setLong(1, businessId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapProduct(rs));
                }
            }
        }
        return out;
    }

    public boolean atomicDeductStock(Connection conn, long productId, int qty) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "UPDATE cp_business_products SET stock_qty = stock_qty - ?, sold_qty = sold_qty + ? WHERE id = ? AND stock_qty >= ?")) {
            ps.setInt(1, qty);
            ps.setInt(2, qty);
            ps.setLong(3, productId);
            ps.setInt(4, qty);
            return ps.executeUpdate() == 1;
        }
    }

    public void recordSale(Connection conn, long businessId, UUID buyer, long productId, int qty, double gross, double tax) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO cp_business_sales (business_id, buyer_uuid, product_id, quantity, gross_amount, tax_amount, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """)) {
            ps.setLong(1, businessId);
            ps.setString(2, buyer.toString());
            ps.setLong(3, productId);
            ps.setInt(4, qty);
            ps.setDouble(5, gross);
            ps.setDouble(6, tax);
            ps.setLong(7, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    public void markPayrollPaid(Connection conn, long businessId, long ts) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE cp_businesses SET last_payroll_at = ? WHERE id = ?")) {
            ps.setLong(1, ts);
            ps.setLong(2, businessId);
            ps.executeUpdate();
        }
    }

    private static Business mapBusiness(ResultSet rs) throws SQLException {
        return new Business(
            rs.getLong("id"),
            rs.getString("name"),
            BusinessCategory.valueOf(rs.getString("category")),
            UUID.fromString(rs.getString("owner_uuid")),
            rs.getInt("level"),
            rs.getInt("reputation"),
            rs.getDouble("balance"),
            rs.getDouble("total_revenue"),
            rs.getDouble("total_expenses"),
            rs.getDouble("tax_paid"),
            rs.getLong("last_payroll_at"),
            rs.getLong("created_at")
        );
    }

    private static BusinessProduct mapProduct(ResultSet rs) throws SQLException {
        return new BusinessProduct(
            rs.getLong("id"),
            rs.getLong("business_id"),
            rs.getBytes("item_data"),
            rs.getString("item_label"),
            rs.getDouble("unit_price"),
            rs.getInt("stock_qty"),
            rs.getInt("sold_qty")
        );
    }
}
