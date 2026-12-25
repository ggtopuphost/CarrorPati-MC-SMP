package com.carorpati.smp.business;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.model.Business;
import com.carorpati.smp.model.BusinessCategory;
import com.carorpati.smp.model.BusinessEmployee;
import com.carorpati.smp.model.BusinessProduct;
import com.carorpati.smp.model.BusinessRank;
import com.carorpati.smp.model.TransactionRecord;
import com.carorpati.smp.repository.AccountRepository;
import com.carorpati.smp.repository.AuctionRepository;
import com.carorpati.smp.repository.AuditRepository;
import com.carorpati.smp.repository.BusinessRepository;
import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.service.ServiceResult;
import com.carorpati.smp.util.TextUtil;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class BusinessService {
    private final DatabaseManager db;
    private final ConfigManager config;
    private final AccountRepository accounts;
    private final BusinessRepository businesses;
    private final AuctionRepository delivery;
    private final AuditRepository audit;

    public BusinessService(DatabaseManager db, ConfigManager config, AccountRepository accounts,
                           BusinessRepository businesses, AuctionRepository delivery, AuditRepository audit) {
        this.db = db;
        this.config = config;
        this.accounts = accounts;
        this.businesses = businesses;
        this.delivery = delivery;
        this.audit = audit;
    }

    public ServiceResult<Business> createBusiness(UUID ownerUuid, String rawName, BusinessCategory category) {
        String name = rawName == null ? "" : rawName.trim();
        if (!InputValidator.isValidName(name)) {
            return ServiceResult.fail("Business name must be 3–32 alphanumeric characters.");
        }
        double fee = config.businesses().getDouble("creation-fee", 25_000.0);
        int maxOwned = config.businesses().getInt("max-businesses-per-player", 3);
        try {
            return db.inTransaction(conn -> {
                if (businesses.findByName(conn, name).isPresent()) {
                    return ServiceResult.fail("A business with that name already exists.");
                }
                if (businesses.findByOwner(conn, ownerUuid).size() >= maxOwned) {
                    return ServiceResult.fail("You already own the maximum number of businesses (" + maxOwned + ").");
                }
                if (!accounts.atomicDebit(conn, ownerUuid, "cash", fee)) {
                    return ServiceResult.fail("Creation fee required: " + TextUtil.formatMoney(fee));
                }
                long id = businesses.create(conn, name, category, ownerUuid);
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), null, ownerUuid, null, "cash", fee, 0, 0,
                    "BUSINESS_CREATE", String.valueOf(id), "Created " + name, System.currentTimeMillis()
                ));
                Business created = businesses.findById(conn, id).orElseThrow();
                return ServiceResult.ok("Business established!", created);
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to create business: " + ex.getMessage());
        }
    }

    public ServiceResult<BusinessProduct> addProduct(UUID actor, long businessId, byte[] itemData, String label, double unitPrice, int qty) {
        double rounded = InputValidator.roundMoney(unitPrice);
        if (rounded <= 0 || qty <= 0) return ServiceResult.fail("Price and quantity must be positive.");
        try {
            return db.inTransaction(conn -> {
                Optional<Business> opt = businesses.findById(conn, businessId);
                if (opt.isEmpty()) return ServiceResult.fail("Business not found.");
                Business b = opt.get();
                if (!hasPermission(conn, b, actor, BusinessRank.CLERK)) {
                    return ServiceResult.fail("You lack permission to stock this business.");
                }
                long pid = businesses.addProduct(conn, businessId, itemData, InputValidator.sanitizeLabel(label, 120), rounded, qty);
                return ServiceResult.ok("Product listed", new BusinessProduct(pid, businessId, itemData, label, rounded, qty, 0));
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to list product: " + ex.getMessage());
        }
    }

    public ServiceResult<BusinessProduct> purchaseProduct(UUID buyer, long productId, int qty) {
        if (qty <= 0) return ServiceResult.fail("Quantity must be positive.");
        double taxPct = config.businesses().getDouble("sales-tax-percent", 2.0);
        try {
            return db.inTransaction(conn -> {
                Optional<BusinessProduct> pOpt = businesses.findProduct(conn, productId);
                if (pOpt.isEmpty()) return ServiceResult.fail("Product not found.");
                BusinessProduct p = pOpt.get();
                Business b = businesses.findById(conn, p.businessId()).orElseThrow();

                double gross = InputValidator.roundMoney(p.unitPrice() * qty);
                double tax = InputValidator.roundMoney(gross * (taxPct / 100.0));
                double net = InputValidator.roundMoney(gross - tax);

                if (!businesses.atomicDeductStock(conn, productId, qty)) {
                    return ServiceResult.fail("Insufficient stock remaining.");
                }
                if (!accounts.atomicDebit(conn, buyer, "cash", gross)) {
                    throw new IllegalStateException("Insufficient funds for purchase (" + TextUtil.formatMoney(gross) + ").");
                }
                businesses.recordSaleRevenue(conn, b.id(), net, gross, tax);
                businesses.recordSale(conn, b.id(), buyer, productId, qty, gross, tax);
                for (int i = 0; i < qty; i++) {
                    delivery.enqueueDelivery(conn, buyer, "BUSINESS:" + b.name(), p.itemLabel(), p.itemData());
                }
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), null, buyer, b.ownerUuid(), "cash", gross, 0, tax,
                    "BUSINESS_SALE", String.valueOf(b.id()), qty + "x " + p.itemLabel(), System.currentTimeMillis()
                ));
                return ServiceResult.ok("Purchase successful! Claim item in escrow delivery queue.", p);
            });
        } catch (Exception ex) {
            return ServiceResult.fail("Purchase failed: " + ex.getMessage());
        }
    }

    public ServiceResult<Void> hireEmployee(UUID actor, long businessId, UUID targetUuid, String targetName, BusinessRank rank, double salary) {
        double roundedSalary = Math.max(0.0, InputValidator.roundMoney(salary));
        try {
            return db.inTransaction(conn -> {
                Business b = businesses.findById(conn, businessId).orElse(null);
                if (b == null) return ServiceResult.fail("Business not found.");
                if (!hasPermission(conn, b, actor, BusinessRank.MANAGER)) {
                    return ServiceResult.fail("Only owner or Manager can hire employees.");
                }
                long now = System.currentTimeMillis();
                businesses.addEmployee(conn, new BusinessEmployee(businessId, targetUuid, targetName, rank, roundedSalary, now, now));
                audit.log(conn, actor, actor.toString(), "BUSINESS_HIRE", targetName, "biz=" + b.name() + " rank=" + rank);
                return ServiceResult.ok("Hired " + targetName + " as " + rank.name());
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Hire failed: " + ex.getMessage());
        }
    }

    public ServiceResult<Void> fireEmployee(UUID actor, long businessId, UUID targetUuid) {
        try {
            return db.inTransaction(conn -> {
                Business b = businesses.findById(conn, businessId).orElse(null);
                if (b == null) return ServiceResult.fail("Business not found.");
                if (!hasPermission(conn, b, actor, BusinessRank.MANAGER)) {
                    return ServiceResult.fail("Only owner or Manager can fire employees.");
                }
                businesses.removeEmployee(conn, businessId, targetUuid);
                return ServiceResult.ok("Employee removed.");
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to remove employee: " + ex.getMessage());
        }
    }

    public ServiceResult<Integer> upgradeBusiness(UUID owner, long businessId) {
        try {
            return db.inTransaction(conn -> {
                Business b = businesses.findById(conn, businessId).orElse(null);
                if (b == null) return ServiceResult.fail("Business not found.");
                if (!b.ownerUuid().equals(owner)) return ServiceResult.fail("Only the owner can upgrade.");
                int nextLevel = b.level() + 1;
                int maxLevel = config.businesses().getInt("max-level", 10);
                if (nextLevel > maxLevel) return ServiceResult.fail("Business is already max level.");
                double cost = config.businesses().getDouble("upgrades." + nextLevel + ".cost", nextLevel * 75_000.0);
                if (!businesses.atomicDebitBalance(conn, businessId, cost)) {
                    return ServiceResult.fail("Business balance needs " + TextUtil.formatMoney(cost) + " to upgrade.");
                }
                businesses.upgradeLevel(conn, businessId, nextLevel);
                return ServiceResult.ok("Upgraded to Level " + nextLevel, nextLevel);
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Upgrade failed: " + ex.getMessage());
        }
    }

    public ServiceResult<Void> deleteBusiness(UUID actor, boolean isAdmin, long businessId) {
        try {
            return db.inTransaction(conn -> {
                Business b = businesses.findById(conn, businessId).orElse(null);
                if (b == null) return ServiceResult.fail("Business not found.");
                if (!isAdmin && !b.ownerUuid().equals(actor)) return ServiceResult.fail("Not authorized to delete.");
                if (b.balance() > 0) {
                    accounts.atomicCredit(conn, b.ownerUuid(), "cash", b.balance(), 1e12);
                }
                businesses.delete(conn, businessId);
                audit.log(conn, actor, actor.toString(), "BUSINESS_DELETE", b.name(), "refunded=" + b.balance());
                return ServiceResult.ok("Business deleted and remaining balance returned to owner.");
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Delete failed: " + ex.getMessage());
        }
    }

    public int runScheduledPayroll() throws SQLException {
        long intervalMs = config.businesses().getLong("payroll-interval-hours", 24L) * 3_600_000L;
        long now = System.currentTimeMillis();
        int paidEmployees = 0;
        List<Business> all;
        try (var conn = db.getConnection()) {
            all = businesses.findAll(conn);
        }
        for (Business b : all) {
            if (now - b.lastPayrollAt() < intervalMs) continue;
            int paid = db.inTransaction(conn -> {
                List<BusinessEmployee> staff = businesses.employees(conn, b.id());
                int count = 0;
                for (BusinessEmployee e : staff) {
                    if (e.salary() <= 0) continue;
                    if (!businesses.atomicDebitBalance(conn, b.id(), e.salary())) break;
                    accounts.atomicCredit(conn, e.employeeUuid(), "bank", e.salary(), 1e12);
                    accounts.insertTransaction(conn, new TransactionRecord(
                        UUID.randomUUID().toString(), "payroll-" + b.id() + "-" + e.employeeUuid() + "-" + (now / intervalMs),
                        null, e.employeeUuid(), "bank", e.salary(), 0, 0, "BUSINESS_PAYROLL",
                        String.valueOf(b.id()), "Salary from " + b.name(), now
                    ));
                    count++;
                }
                businesses.markPayrollPaid(conn, b.id(), now);
                return count;
            });
            paidEmployees += paid;
        }
        return paidEmployees;
    }

    public List<Business> listAll() throws SQLException {
        try (var conn = db.getConnection()) {
            return businesses.findAll(conn);
        }
    }

    public List<BusinessProduct> listProducts(long businessId) throws SQLException {
        try (var conn = db.getConnection()) {
            return businesses.products(conn, businessId);
        }
    }

    public List<BusinessEmployee> listEmployees(long businessId) throws SQLException {
        try (var conn = db.getConnection()) {
            return businesses.employees(conn, businessId);
        }
    }

    public int countBusinesses() throws SQLException {
        try (var conn = db.getConnection()) {
            return businesses.countAll(conn);
        }
    }

    private boolean hasPermission(java.sql.Connection conn, Business b, UUID actor, BusinessRank minRank) throws SQLException {
        if (b.ownerUuid().equals(actor)) return true;
        for (BusinessEmployee e : businesses.employees(conn, b.id())) {
            if (e.employeeUuid().equals(actor) && e.rank().ordinal() >= minRank.ordinal()) {
                return true;
            }
        }
        return false;
    }
}
