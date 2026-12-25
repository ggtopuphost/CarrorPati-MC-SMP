package com.carorpati.smp.model;

public enum BusinessCategory {
    GENERAL_STORE("General Store"),
    RESTAURANT("Restaurant"),
    MINING_COMPANY("Mining Company"),
    FARMING_COMPANY("Farming Company"),
    WEAPON_SHOP("Weapon Shop"),
    ARMOR_SHOP("Armor Shop"),
    MATERIAL_SHOP("Material Shop"),
    CUSTOM("Custom Business");

    private final String displayName;

    BusinessCategory(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
