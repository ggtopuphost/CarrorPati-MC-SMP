package com.carorpati.smp.model;

import java.util.UUID;

public record LoanRecord(
    long id,
    UUID borrowerUuid,
    String borrowerName,
    double principal,
    double interestRate,
    double totalDue,
    double remainingBalance,
    int installmentsTotal,
    int installmentsPaid,
    byte[] collateralData,
    double collateralValue,
    boolean collateralLocked,
    LoanStatus status,
    long nextDueAt,
    String lastProcessedKey,
    long createdAt
) {
    public double installmentAmount() {
        return installmentsTotal <= 0 ? remainingBalance : Math.round((totalDue / installmentsTotal) * 100.0) / 100.0;
    }
}
