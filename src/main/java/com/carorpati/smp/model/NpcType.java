package com.carorpati.smp.model;

public enum NpcType {
    BANKER("Banker"),
    SHOPKEEPER("Shopkeeper"),
    BUSINESS_MANAGER("Business Manager"),
    AUCTION_AGENT("Auction Agent"),
    JOB_MASTER("Job Master"),
    MARKET_TRADER("Market Trader"),
    CUSTOM_ADMIN("Custom Admin NPC");

    private final String displayName;

    NpcType(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
