package com.carorpati.smp.model;

public enum JobType {
    MINER("Miner"),
    FARMER("Farmer"),
    HUNTER("Hunter"),
    FISHERMAN("Fisherman"),
    LUMBERJACK("Lumberjack"),
    BUILDER("Builder"),
    MERCHANT("Merchant"),
    BLACKSMITH("Blacksmith"),
    EXPLORER("Explorer"),
    ENCHANTER("Enchanter");

    private final String displayName;

    JobType(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
