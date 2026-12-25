package com.carorpati.smp.loans;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.model.LoanRecord;
import com.carorpati.smp.model.LoanStatus;
import com.carorpati.smp.model.PlayerAccount;
import com.carorpati.smp.model.TransactionRecord;
import com.carorpati.smp.repository.AccountRepository;
import com.carorpati.smp.repository.AuctionRepository;
import com.carorpati.smp.repository.AuditRepository;
import com.carorpati.smp.repository.LoanRepository;
import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.service.ServiceResult;
import com.carorpati.smp.util.TextUtil;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

public final class LoanService {
    private final DatabaseManager db;
    private final ConfigManager config;
    private final AccountRepository accounts;
    private final LoanRepository loans;
    private final AuctionRepository delivery;
    private final AuditRepository audit;

    public LoanService(DatabaseManager db, ConfigManager config, AccountRepository accounts,
                       LoanRepository loans, AuctionRepository delivery, AuditRepository audit) {
        this.db = db;
        this.config = config;
        this.accounts = accounts;
        this.loans = loans;
        this.delivery = delivery;
        this.audit = audit;
    }

    public double rateForCreditScore(int creditScore) {
        double base = config.loans().getDouble("base-interest-rate", 0.08);
        double min = config.loans().getDouble("min-interest-rate", 0.04);
        double max = config.loans().getDouble("max-interest-rate", 0.28);
        double mod = creditScore >= 750 ? -0.03 : creditScore >= 620 ? 0.0 : creditScore >= 500 ? 0.08 : 0.16;
        return Math.max(min, Math.min(max, base + mod));
    }

    public ServiceResult<LoanRecord> applyForLoan(UUID uuid, String playerName, double rawPrincipal, int termDays,
                                                  byte[] collateralData, double collateralValue) {
        double principal = InputValidator.roundMoney(rawPrincipal);
        double minAmt = config.loans().getDouble("min-loan-amount", 1000.0);
        double maxAmt = config.loans().getDouble("max-loan-amount", 500_000.0);
        int maxLoans = config.loans().getInt("max-active-loans-per-player", 2);
        double collateralAbove = config.loans().getDouble("collateral-required-above", 25_000.0);
        double collateralRatio = config.loans().getDouble("collateral-ratio", 0.50);
        double autoApproveBelow = config.loans().getDouble("auto-approve-below", 15_000.0);

        if (principal < minAmt || principal > maxAmt) {
            return ServiceResult.fail("Loan amount must be between " + TextUtil.formatMoney(minAmt) + " and " + TextUtil.formatMoney(maxAmt));
        }
        if (termDays < 3 || termDays > 60) {
            return ServiceResult.fail("Loan term must be between 3 and 60 days.");
        }
        if (principal > collateralAbove && collateralValue < principal * collateralRatio) {
            return ServiceResult.fail("Collateral worth at least " + TextUtil.formatMoney(principal * collateralRatio) + " is required.");
        }

        try {
            return db.inTransaction(conn -> {
                if (loans.countActiveForBorrower(conn, uuid) >= maxLoans) {
                    return ServiceResult.fail("Maximum active/pending loans reached (" + maxLoans + ").");
                }
                PlayerAccount acc = accounts.findByUuid(conn, uuid).orElse(null);
                if (acc == null) return ServiceResult.fail("Account not found.");
                double rate = rateForCreditScore(acc.creditScore());
                double totalDue = InputValidator.roundMoney(principal * (1.0 + rate));
                int installments = Math.max(1, Math.min(12, termDays / 2));
                boolean autoApprove = principal <= autoApproveBelow && acc.creditScore() >= 600;
                long now = System.currentTimeMillis();
                long nextDue = now + (86_400_000L * termDays / installments);
                boolean lockCol = collateralData != null && collateralData.length > 0;
                LoanStatus status = autoApprove ? LoanStatus.ACTIVE : LoanStatus.PENDING;

                LoanRecord draft = new LoanRecord(
                    0L, uuid, playerName, principal, rate, totalDue, totalDue,
                    installments, 0, collateralData, collateralValue, lockCol, status, nextDue, null, now
                );
                long id = loans.createLoan(conn, draft);
                if (autoApprove) {
                    accounts.atomicCredit(conn, uuid, "cash", principal, 1e12);
                    accounts.insertTransaction(conn, new TransactionRecord(
                        UUID.randomUUID().toString(), "loan-disburse-" + id,
                        null, uuid, "cash", principal, 0, 0, "LOAN_DISBURSE",
                        String.valueOf(id), "Auto-approved loan", now
                    ));
                }
                LoanRecord saved = loans.findById(conn, id).orElse(draft);
                return ServiceResult.ok(autoApprove ? "Loan #" + id + " approved and credited!" : "Loan #" + id + " submitted for admin review.", saved);
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Loan application failed: " + ex.getMessage());
        }
    }

    public ServiceResult<Void> approveLoan(UUID actor, String actorName, long loanId) {
        try {
            return db.inTransaction(conn -> {
                LoanRecord loan = loans.findById(conn, loanId).orElse(null);
                if (loan == null || loan.status() != LoanStatus.PENDING) {
                    return ServiceResult.fail("Loan is not pending approval.");
                }
                if (!loans.transitionStatus(conn, loanId, LoanStatus.PENDING, LoanStatus.ACTIVE, loan.collateralLocked())) {
                    return ServiceResult.fail("Loan status already changed.");
                }
                accounts.atomicCredit(conn, loan.borrowerUuid(), "cash", loan.principal(), 1e12);
                audit.log(conn, actor, actorName, "LOAN_APPROVE", String.valueOf(loanId), "principal=" + loan.principal());
                return ServiceResult.ok("Loan #" + loanId + " approved and disbursed.");
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Approval failed: " + ex.getMessage());
        }
    }

    public ServiceResult<Void> rejectLoan(UUID actor, String actorName, long loanId) {
        try {
            return db.inTransaction(conn -> {
                LoanRecord loan = loans.findById(conn, loanId).orElse(null);
                if (loan == null || loan.status() != LoanStatus.PENDING) {
                    return ServiceResult.fail("Loan is not pending approval.");
                }
                loans.transitionStatus(conn, loanId, LoanStatus.PENDING, LoanStatus.REJECTED, false);
                if (loan.collateralData() != null && loan.collateralData().length > 0) {
                    delivery.enqueueDelivery(conn, loan.borrowerUuid(), "LOAN_COLLATERAL_RETURN", "Collateral Item", loan.collateralData());
                }
                audit.log(conn, actor, actorName, "LOAN_REJECT", String.valueOf(loanId), "collateral returned");
                return ServiceResult.ok("Loan #" + loanId + " rejected.");
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Rejection failed: " + ex.getMessage());
        }
    }

    public ServiceResult<Double> repay(UUID payer, long loanId, double rawAmount) {
        double amount = InputValidator.roundMoney(rawAmount);
        if (amount <= 0) return ServiceResult.fail("Repayment must be positive.");
        try {
            return db.inTransaction(conn -> {
                LoanRecord loan = loans.findById(conn, loanId).orElse(null);
                if (loan == null || loan.status() != LoanStatus.ACTIVE) {
                    return ServiceResult.fail("Loan is not active.");
                }
                double pay = Math.min(amount, loan.remainingBalance());
                if (!accounts.atomicDebit(conn, payer, "cash", pay)) {
                    return ServiceResult.fail("Insufficient wallet funds.");
                }
                double remaining = InputValidator.roundMoney(loan.remainingBalance() - pay);
                boolean settled = remaining <= 0.01;
                LoanStatus nextStatus = settled ? LoanStatus.REPAID : LoanStatus.ACTIVE;
                loans.updateRepayment(conn, loanId, settled ? 0.0 : remaining,
                    settled ? loan.installmentsTotal() : loan.installmentsPaid(),
                    loan.nextDueAt(), nextStatus, !settled && loan.collateralLocked(),
                    "manual-" + loanId + "-" + System.currentTimeMillis());
                if (settled) {
                    PlayerAccount acc = accounts.findByUuid(conn, loan.borrowerUuid()).orElse(null);
                    if (acc != null) {
                        accounts.updateCreditScore(conn, loan.borrowerUuid(), acc.creditScore() + 20);
                    }
                    if (loan.collateralData() != null && loan.collateralData().length > 0) {
                        delivery.enqueueDelivery(conn, loan.borrowerUuid(), "LOAN_COLLATERAL_RELEASE", "Released Collateral", loan.collateralData());
                    }
                }
                return ServiceResult.ok(settled ? "Loan fully repaid! Collateral released." : "Paid " + TextUtil.formatMoney(pay), remaining);
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Repayment failed: " + ex.getMessage());
        }
    }

    public int processDueInstallments() throws SQLException {
        long now = System.currentTimeMillis();
        double lateFeePct = config.loans().getDouble("late-fee-percent", 0.05);
        List<LoanRecord> due;
        try (var conn = db.getConnection()) {
            due = loans.findDueActive(conn, now);
        }
        int processed = 0;
        for (LoanRecord loan : due) {
            String key = "due-" + loan.id() + "-inst-" + (loan.installmentsPaid() + 1);
            if (key.equals(loan.lastProcessedKey())) continue;

            Boolean ok = db.inTransaction(conn -> {
                double installment = Math.min(loan.remainingBalance(), loan.installmentAmount());
                boolean debited = accounts.atomicDebit(conn, loan.borrowerUuid(), "bank", installment)
                    || accounts.atomicDebit(conn, loan.borrowerUuid(), "cash", installment);
                long stepMs = 86_400_000L * 2;
                if (debited) {
                    double rem = InputValidator.roundMoney(loan.remainingBalance() - installment);
                    boolean settled = rem <= 0.01;
                    loans.updateRepayment(conn, loan.id(), settled ? 0.0 : rem,
                        loan.installmentsPaid() + 1, loan.nextDueAt() + stepMs,
                        settled ? LoanStatus.REPAID : LoanStatus.ACTIVE,
                        !settled && loan.collateralLocked(), key);
                    if (settled && loan.collateralData() != null && loan.collateralData().length > 0) {
                        delivery.enqueueDelivery(conn, loan.borrowerUuid(), "LOAN_COLLATERAL_RELEASE", "Released Collateral", loan.collateralData());
                    }
                } else {
                    double lateFee = InputValidator.roundMoney(installment * lateFeePct);
                    double newRem = InputValidator.roundMoney(loan.remainingBalance() + lateFee);
                    PlayerAccount acc = accounts.findByUuid(conn, loan.borrowerUuid()).orElse(null);
                    if (acc != null) {
                        accounts.updateCreditScore(conn, loan.borrowerUuid(), acc.creditScore() - 30);
                    }
                    if (loan.installmentsPaid() + 1 >= loan.installmentsTotal() + 2) {
                        loans.updateRepayment(conn, loan.id(), newRem, loan.installmentsPaid() + 1,
                            loan.nextDueAt(), LoanStatus.DEFAULTED, true, key);
                    } else {
                        loans.updateRepayment(conn, loan.id(), newRem, loan.installmentsPaid(),
                            loan.nextDueAt() + stepMs, LoanStatus.ACTIVE, loan.collateralLocked(), key);
                    }
                }
                return true;
            });
            if (Boolean.TRUE.equals(ok)) processed++;
        }
        return processed;
    }

    public List<LoanRecord> playerLoans(UUID uuid) throws SQLException {
        try (var conn = db.getConnection()) {
            return loans.findByBorrower(conn, uuid);
        }
    }

    public List<LoanRecord> pendingLoans() throws SQLException {
        try (var conn = db.getConnection()) {
            return loans.findByStatus(conn, LoanStatus.PENDING);
        }
    }

    public int countActive() throws SQLException {
        try (var conn = db.getConnection()) {
            return loans.countActive(conn);
        }
    }
}
