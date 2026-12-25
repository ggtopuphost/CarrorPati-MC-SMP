package com.carorpati.smp.model;

public enum EventType {
    SEASONAL_ECONOMY("Seasonal Economy"),
    MONEY_PRINTER("Money Printer"),
    TAX_HOLIDAY("Tax Event"),
    MARKET_CRASH("Market Crash"),
    SUPPLY_SHORTAGE("Supply Shortage"),
    RICHEST_COMPETITION("Richest Player Competition"),
    BUSINESS_COMPETITION("Business Competition"),
    JOB_COMPETITION("Job Competition");

    private final String displayName;

    EventType(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
