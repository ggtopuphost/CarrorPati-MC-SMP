package com.carorpati.smp.model;

import java.util.UUID;

public record Business(
    long id,
    String name,
    BusinessCategory category,
    UUID ownerUuid,
    int level,
    int reputation,
    double balance,
    double totalRevenue,
    double totalExpenses,
    double taxPaid,
    long lastPayrollAt,
    long createdAt
) {
    public double netProfit() {
        return totalRevenue - totalExpenses - taxPaid;
    }
}
