package com.carorpati.smp.economy;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.model.PlayerAccount;
import com.carorpati.smp.model.TransactionRecord;
import com.carorpati.smp.repository.AccountRepository;
import com.carorpati.smp.repository.AuditRepository;
import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.service.ServiceResult;
import com.carorpati.smp.util.TextUtil;
import com.carorpati.smp.util.TimeUtil;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class EconomyService {
    private final DatabaseManager db;
    private final ConfigManager config;
    private final AccountRepository accounts;
    private final AuditRepository audit;

    public EconomyService(DatabaseManager db, ConfigManager config, AccountRepository accounts, AuditRepository audit) {
        this.db = db;
        this.config = config;
        this.accounts = accounts;
        this.audit = audit;
    }

    public PlayerAccount ensureAccount(UUID uuid, String username) throws SQLException {
        return db.inTransaction(conn -> {
            Optional<PlayerAccount> existing = accounts.findByUuid(conn, uuid);
            if (existing.isPresent()) {
                PlayerAccount current = existing.get();
                if (!current.username().equals(username)) {
                    PlayerAccount renamed = new PlayerAccount(
                        current.uuid(), username, current.cash(), current.bank(), current.gems(), current.tokens(),
                        current.creditScore(), current.prestigeLevel(), current.dailyTransferred(),
                        current.transferResetDay(), current.lastDailyClaim(), current.lastWeeklyClaim(),
                        System.currentTimeMillis()
                    );
                    accounts.upsertAccount(conn, renamed);
                    return renamed;
                }
                return current;
            }
            PlayerAccount created = new PlayerAccount(
                uuid,
                username,
                config.main().getDouble("economy.starting-cash", 1000.0),
                config.main().getDouble("economy.starting-bank", 500.0),
                0.0,
                0.0,
                config.loans().getInt("default-credit-score", 650),
                0,
                0.0,
                TimeUtil.epochDayUtc(),
                0L,
                0L,
                System.currentTimeMillis()
            );
            accounts.upsertAccount(conn, created);
            return created;
        });
    }

    public Optional<PlayerAccount> getAccount(UUID uuid) throws SQLException {
        try (var conn = db.getConnection()) {
            return accounts.findByUuid(conn, uuid);
        }
    }

    public Optional<PlayerAccount> getAccountByName(String name) throws SQLException {
        try (var conn = db.getConnection()) {
            return accounts.findByName(conn, name);
        }
    }

    public ServiceResult<TransactionRecord> transfer(UUID sender, UUID receiver, String currency, double rawAmount, String idempotencyKey) {
        if (sender.equals(receiver)) {
            return ServiceResult.fail("You cannot transfer money to yourself.");
        }
        double amount = InputValidator.roundMoney(rawAmount);
        if (amount <= 0.0) {
            return ServiceResult.fail("Transfer amount must be positive.");
        }
        double feePct = config.main().getDouble("economy.transfer-fee-percent", 1.5);
        double taxPct = config.main().getDouble("economy.transfer-tax-percent", 0.5);
        double fee = InputValidator.roundMoney(amount * (feePct / 100.0));
        double tax = InputValidator.roundMoney(amount * (taxPct / 100.0));
        double totalDebit = InputValidator.roundMoney(amount + fee + tax);
        double dailyLimit = config.main().getDouble("economy.daily-transfer-limit", 250_000.0);
        double maxBal = config.main().getDouble("economy.max-balance", 1_000_000_000_000.0);

        try {
            return db.inTransaction(conn -> {
                if (idempotencyKey != null && accounts.transactionKeyExists(conn, idempotencyKey)) {
                    return ServiceResult.fail("Duplicate transaction ignored.");
                }
                Optional<PlayerAccount> sOpt = accounts.findByUuid(conn, sender);
                Optional<PlayerAccount> rOpt = accounts.findByUuid(conn, receiver);
                if (sOpt.isEmpty() || rOpt.isEmpty()) {
                    return ServiceResult.fail("One or both player accounts do not exist.");
                }
                PlayerAccount sAcc = sOpt.get();
                long today = TimeUtil.epochDayUtc();
                double usedToday = sAcc.transferResetDay() == today ? sAcc.dailyTransferred() : 0.0;
                if (usedToday + amount > dailyLimit) {
                    return ServiceResult.fail("Daily transfer limit exceeded. Remaining: "
                        + TextUtil.formatMoney(Math.max(0.0, dailyLimit - usedToday)));
                }
                if (!accounts.atomicDebit(conn, sender, currency, totalDebit)) {
                    return ServiceResult.fail("Insufficient funds. Required including fee/tax: " + TextUtil.formatMoney(totalDebit));
                }
                if (!accounts.atomicCredit(conn, receiver, currency, amount, maxBal)) {
                    throw new IllegalStateException("Receiver balance cap exceeded; rolling back.");
                }
                accounts.updateTransferTracker(conn, sender, usedToday + amount, today);
                TransactionRecord tx = new TransactionRecord(
                    UUID.randomUUID().toString(),
                    idempotencyKey,
                    sender,
                    receiver,
                    currency.toLowerCase(),
                    amount,
                    fee,
                    tax,
                    "TRANSFER",
                    null,
                    "Player transfer",
                    System.currentTimeMillis()
                );
                accounts.insertTransaction(conn, tx);
                return ServiceResult.ok("Transfer complete", tx);
            });
        } catch (Exception ex) {
            return ServiceResult.fail("Transfer failed safely: " + ex.getMessage());
        }
    }

    public ServiceResult<Double> adminAdjust(UUID actorUuid, String actorName, UUID target, String currency, double delta, String reason) {
        double rounded = InputValidator.roundMoney(delta);
        if (rounded == 0.0) {
            return ServiceResult.fail("Adjustment cannot be zero.");
        }
        double maxBal = config.main().getDouble("economy.max-balance", 1_000_000_000_000.0);
        try {
            return db.inTransaction(conn -> {
                boolean ok = rounded > 0
                    ? accounts.atomicCredit(conn, target, currency, rounded, maxBal)
                    : accounts.atomicDebit(conn, target, currency, -rounded);
                if (!ok) {
                    return ServiceResult.fail("Adjustment rejected (insufficient balance or max cap).");
                }
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), null,
                    rounded < 0 ? target : actorUuid,
                    rounded > 0 ? target : actorUuid,
                    currency.toLowerCase(), Math.abs(rounded), 0, 0,
                    "ADMIN_ADJUST", null, InputValidator.sanitizeLabel(reason, 180),
                    System.currentTimeMillis()
                ));
                audit.log(conn, actorUuid, actorName, "ECONOMY_ADJUST", target.toString(),
                    currency + " delta=" + rounded + " reason=" + reason);
                return ServiceResult.ok("Balance updated", rounded);
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Database error: " + ex.getMessage());
        }
    }

    public ServiceResult<Double> claimReward(UUID uuid, boolean weekly) {
        double reward = weekly
            ? config.main().getDouble("economy.weekly-reward", 5000.0)
            : config.main().getDouble("economy.daily-reward", 500.0);
        long cooldownMs = weekly ? 7L * 86_400_000L : 86_400_000L;
        long now = System.currentTimeMillis();
        try {
            return db.inTransaction(conn -> {
                Optional<PlayerAccount> opt = accounts.findByUuid(conn, uuid);
                if (opt.isEmpty()) return ServiceResult.fail("Account not found.");
                PlayerAccount acc = opt.get();
                long last = weekly ? acc.lastWeeklyClaim() : acc.lastDailyClaim();
                if (now - last < cooldownMs) {
                    return ServiceResult.fail("Next claim available in " + TimeUtil.formatDuration(cooldownMs - (now - last)));
                }
                accounts.atomicCredit(conn, uuid, "cash", reward, config.main().getDouble("economy.max-balance", 1e12));
                accounts.updateClaimTimestamp(conn, uuid, weekly, now);
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), (weekly ? "weekly-" : "daily-") + uuid + "-" + (now / cooldownMs),
                    null, uuid, "cash", reward, 0, 0,
                    weekly ? "WEEKLY_REWARD" : "DAILY_REWARD", null, "Scheduled reward", now
                ));
                return ServiceResult.ok("Reward claimed", reward);
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to claim reward: " + ex.getMessage());
        }
    }

    public List<PlayerAccount> topBalances(int page, int pageSize) throws SQLException {
        int offset = Math.max(0, (page - 1) * pageSize);
        try (var conn = db.getConnection()) {
            return accounts.topByWealth(conn, pageSize, offset);
        }
    }

    public List<TransactionRecord> recentTransactions(UUID uuid, int page, int pageSize) throws SQLException {
        int offset = Math.max(0, (page - 1) * pageSize);
        try (var conn = db.getConnection()) {
            return accounts.recentTransactions(conn, uuid, pageSize, offset);
        }
    }

    public double totalEconomySupply() throws SQLException {
        try (var conn = db.getConnection()) {
            return accounts.totalSupply(conn);
        }
    }

    public int totalAccounts() throws SQLException {
        try (var conn = db.getConnection()) {
            return accounts.countAccounts(conn);
        }
    }

    public double computeTransferTotal(double amount) {
        double feePct = config.main().getDouble("economy.transfer-fee-percent", 1.5);
        double taxPct = config.main().getDouble("economy.transfer-tax-percent", 0.5);
        return InputValidator.roundMoney(amount + amount * (feePct / 100.0) + amount * (taxPct / 100.0));
    }
}
