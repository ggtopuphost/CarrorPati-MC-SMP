package com.carorpati.smp.model;

import java.util.UUID;

public record FixedDeposit(
    long id,
    UUID ownerUuid,
    double principal,
    double rate,
    int termDays,
    long createdAt,
    long maturesAt,
    boolean claimed
) {
    public double maturityAmount() {
        return Math.round(principal * (1.0 + rate) * 100.0) / 100.0;
    }
}
