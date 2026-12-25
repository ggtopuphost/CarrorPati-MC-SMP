package com.carorpati.smp.model;

import java.util.UUID;

public record BankAccount(
    UUID uuid,
    String branchId,
    String pinHash,
    String pinSalt,
    int failedAttempts,
    long lockedUntil,
    boolean frozen,
    long lastInterestDay,
    byte[] safeBoxData
) {
    public boolean hasPin() {
        return pinHash != null && !pinHash.isBlank() && pinSalt != null;
    }
}
