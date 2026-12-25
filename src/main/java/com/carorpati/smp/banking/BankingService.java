package com.carorpati.smp.banking;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.model.BankAccount;
import com.carorpati.smp.model.FixedDeposit;
import com.carorpati.smp.model.PlayerAccount;
import com.carorpati.smp.model.TransactionRecord;
import com.carorpati.smp.repository.AccountRepository;
import com.carorpati.smp.repository.AuditRepository;
import com.carorpati.smp.repository.BankRepository;
import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.security.PinHasher;
import com.carorpati.smp.service.ServiceResult;
import com.carorpati.smp.util.TextUtil;
import com.carorpati.smp.util.TimeUtil;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

public final class BankingService {
    private final DatabaseManager db;
    private final ConfigManager config;
    private final AccountRepository accounts;
    private final BankRepository banks;
    private final AuditRepository audit;
    private final NamespacedKey banknoteKey;

    public BankingService(JavaPlugin plugin, DatabaseManager db, ConfigManager config,
                          AccountRepository accounts, BankRepository banks, AuditRepository audit) {
        this.db = db;
        this.config = config;
        this.accounts = accounts;
        this.banks = banks;
        this.audit = audit;
        this.banknoteKey = new NamespacedKey(plugin, "banknote_value");
    }

    public ServiceResult<Double> deposit(UUID uuid, double rawAmount) {
        double amount = InputValidator.roundMoney(rawAmount);
        if (amount <= 0) return ServiceResult.fail("Amount must be positive.");
        double maxBal = config.main().getDouble("economy.max-balance", 1e12);
        try {
            return db.inTransaction(conn -> {
                BankAccount ba = banks.getOrCreate(conn, uuid);
                if (ba.frozen()) return ServiceResult.fail("Your bank account is frozen.");
                if (!accounts.atomicDebit(conn, uuid, "cash", amount)) {
                    return ServiceResult.fail("Insufficient wallet cash.");
                }
                if (!accounts.atomicCredit(conn, uuid, "bank", amount, maxBal)) {
                    throw new IllegalStateException("Bank balance cap reached.");
                }
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), null, uuid, uuid, "bank", amount, 0, 0,
                    "BANK_DEPOSIT", ba.branchId(), "Cash deposit", System.currentTimeMillis()
                ));
                return ServiceResult.ok("Deposited " + TextUtil.formatMoney(amount), amount);
            });
        } catch (Exception ex) {
            return ServiceResult.fail("Deposit failed: " + ex.getMessage());
        }
    }

    public ServiceResult<Double> withdraw(UUID uuid, double rawAmount, String pin) {
        double amount = InputValidator.roundMoney(rawAmount);
        if (amount <= 0) return ServiceResult.fail("Amount must be positive.");
        double maxBal = config.main().getDouble("economy.max-balance", 1e12);
        try {
            return db.inTransaction(conn -> {
                BankAccount ba = banks.getOrCreate(conn, uuid);
                if (ba.frozen()) return ServiceResult.fail("Your bank account is frozen.");
                if (ba.hasPin()) {
                    long now = System.currentTimeMillis();
                    if (ba.lockedUntil() > now) {
                        return ServiceResult.fail("PIN locked for " + TimeUtil.formatDuration(ba.lockedUntil() - now));
                    }
                    if (!PinHasher.verifyPin(pin, ba.pinHash(), ba.pinSalt())) {
                        int maxAttempts = config.main().getInt("banking.max-pin-attempts", 5);
                        int attempts = ba.failedAttempts() + 1;
                        long lockUntil = attempts >= maxAttempts
                            ? now + config.main().getInt("banking.pin-lockout-minutes", 15) * 60_000L
                            : 0L;
                        banks.updateLockState(conn, uuid, attempts, lockUntil);
                        return ServiceResult.fail("Invalid PIN. Remaining attempts: " + Math.max(0, maxAttempts - attempts));
                    }
                    banks.updateLockState(conn, uuid, 0, 0L);
                }
                if (!accounts.atomicDebit(conn, uuid, "bank", amount)) {
                    return ServiceResult.fail("Insufficient bank balance.");
                }
                if (!accounts.atomicCredit(conn, uuid, "cash", amount, maxBal)) {
                    throw new IllegalStateException("Wallet balance cap reached.");
                }
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), null, uuid, uuid, "cash", amount, 0, 0,
                    "BANK_WITHDRAW", ba.branchId(), "Bank withdrawal", System.currentTimeMillis()
                ));
                return ServiceResult.ok("Withdrew " + TextUtil.formatMoney(amount), amount);
            });
        } catch (Exception ex) {
            return ServiceResult.fail("Withdrawal failed: " + ex.getMessage());
        }
    }

    public ServiceResult<Void> setPin(UUID uuid, String pin) {
        if (!InputValidator.isValidPin(pin)) {
            return ServiceResult.fail("PIN must be 4 to 6 numeric digits.");
        }
        PinHasher.HashedPin hashed = PinHasher.hashPin(pin);
        try {
            db.inTransaction(conn -> {
                banks.getOrCreate(conn, uuid);
                banks.updatePin(conn, uuid, hashed.hash(), hashed.salt());
                return null;
            });
            return ServiceResult.ok("Bank PIN updated securely.");
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to update PIN: " + ex.getMessage());
        }
    }

    public ServiceResult<Void> setFrozen(UUID actor, String actorName, UUID target, boolean frozen) {
        try {
            db.inTransaction(conn -> {
                banks.getOrCreate(conn, target);
                banks.setFrozen(conn, target, frozen);
                audit.log(conn, actor, actorName, frozen ? "BANK_FREEZE" : "BANK_UNFREEZE", target.toString(), "Status changed");
                return null;
            });
            return ServiceResult.ok(frozen ? "Account frozen." : "Account unfrozen.");
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to update freeze state: " + ex.getMessage());
        }
    }

    public ServiceResult<FixedDeposit> openFixedDeposit(UUID uuid, double principal, int days) {
        double rounded = InputValidator.roundMoney(principal);
        double rate = config.main().getDouble("banking.fixed-deposit-rates." + days, -1.0);
        if (rate <= 0) {
            return ServiceResult.fail("Supported FD terms: 7, 14, or 30 days.");
        }
        long now = System.currentTimeMillis();
        long maturesAt = now + days * 86_400_000L;
        try {
            return db.inTransaction(conn -> {
                BankAccount ba = banks.getOrCreate(conn, uuid);
                if (ba.frozen()) return ServiceResult.fail("Bank account is frozen.");
                if (!accounts.atomicDebit(conn, uuid, "bank", rounded)) {
                    return ServiceResult.fail("Insufficient bank funds for Fixed Deposit.");
                }
                FixedDeposit draft = new FixedDeposit(0L, uuid, rounded, rate, days, now, maturesAt, false);
                long id = banks.createFixedDeposit(conn, draft);
                FixedDeposit saved = new FixedDeposit(id, uuid, rounded, rate, days, now, maturesAt, false);
                return ServiceResult.ok("Opened FD #" + id, saved);
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to open fixed deposit: " + ex.getMessage());
        }
    }

    public int processDailyInterestAndMaturities() throws SQLException {
        long today = TimeUtil.epochDayUtc();
        double rate = config.main().getDouble("banking.daily-interest-rate", 0.015);
        double maxBal = config.main().getDouble("economy.max-balance", 1e12);
        int processed = 0;

        List<PlayerAccount> all;
        try (var conn = db.getConnection()) {
            all = accounts.findAll(conn);
        }
        for (PlayerAccount acc : all) {
            if (acc.bank() <= 0) continue;
            Boolean paid = db.inTransaction(conn -> {
                BankAccount ba = banks.getOrCreate(conn, acc.uuid());
                if (ba.frozen() || !banks.markInterestPaidForDay(conn, acc.uuid(), today)) {
                    return false;
                }
                double interest = InputValidator.roundMoney(acc.bank() * rate);
                if (interest <= 0) return false;
                accounts.atomicCredit(conn, acc.uuid(), "bank", interest, maxBal);
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), "interest-" + acc.uuid() + "-" + today,
                    null, acc.uuid(), "bank", interest, 0, 0, "BANK_INTEREST",
                    ba.branchId(), "Daily bank interest", System.currentTimeMillis()
                ));
                return true;
            });
            if (Boolean.TRUE.equals(paid)) processed++;
        }

        long now = System.currentTimeMillis();
        List<FixedDeposit> matured;
        try (var conn = db.getConnection()) {
            matured = banks.findMaturedUnclaimed(conn, now);
        }
        for (FixedDeposit fd : matured) {
            db.inTransaction(conn -> {
                if (!banks.markFixedDepositClaimed(conn, fd.id())) return null;
                double payout = fd.maturityAmount();
                accounts.atomicCredit(conn, fd.ownerUuid(), "bank", payout, maxBal);
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), "fd-mature-" + fd.id(),
                    null, fd.ownerUuid(), "bank", payout, 0, 0, "FD_MATURITY",
                    String.valueOf(fd.id()), "Fixed Deposit matured", now
                ));
                return null;
            });
            processed++;
        }
        return processed;
    }

    public ItemStack createBanknoteItem(double amount) {
        ItemStack note = new ItemStack(Material.PAPER);
        ItemMeta meta = note.getItemMeta();
        meta.displayName(TextUtil.mini("<gold>CarorPati Banknote</gold> <gray>(" + TextUtil.formatMoney(amount) + ")"));
        meta.lore(List.of(
            TextUtil.mini("<gray>Redeemable via <white>/bank redeem</white>"),
            TextUtil.mini("<green>Value: " + TextUtil.formatMoney(amount))
        ));
        meta.getPersistentDataContainer().set(banknoteKey, PersistentDataType.DOUBLE, amount);
        note.setItemMeta(meta);
        return note;
    }

    public double extractBanknoteValue(ItemStack item) {
        if (item == null || item.getType() != Material.PAPER || !item.hasItemMeta()) {
            return 0.0;
        }
        Double val = item.getItemMeta().getPersistentDataContainer().get(banknoteKey, PersistentDataType.DOUBLE);
        return val == null || val <= 0 ? 0.0 : val;
    }

    public List<FixedDeposit> listFixedDeposits(UUID uuid) throws SQLException {
        try (var conn = db.getConnection()) {
            return banks.findByOwner(conn, uuid);
        }
    }

    public BankAccount getBankSecurity(UUID uuid) throws SQLException {
        return db.inTransaction(conn -> banks.getOrCreate(conn, uuid));
    }

    public void saveSafeBox(UUID uuid, byte[] bytes) throws SQLException {
        db.inTransaction(conn -> {
            banks.getOrCreate(conn, uuid);
            banks.saveSafeBox(conn, uuid, bytes);
            return null;
        });
    }
}
