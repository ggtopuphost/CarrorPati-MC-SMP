package com.carorpati.smp.model;

import java.util.UUID;

public record PlayerAccount(
    UUID uuid,
    String username,
    double cash,
    double bank,
    double gems,
    double tokens,
    int creditScore,
    int prestigeLevel,
    double dailyTransferred,
    long transferResetDay,
    long lastDailyClaim,
    long lastWeeklyClaim,
    long updatedAt
) {
    public double totalWealth() {
        return cash + bank;
    }

    public double balanceOf(String currency) {
        return switch (currency.toLowerCase()) {
            case "bank" -> bank;
            case "gems" -> gems;
            case "tokens" -> tokens;
            default -> cash;
        };
    }
}
