package com.carorpati.smp.model;

public record MarketItem(
    String material,
    String category,
    double basePrice,
    double currentPrice,
    double minPrice,
    double maxPrice,
    double supply,
    double demand,
    long stock,
    long volume24h,
    Double adminOverride,
    long updatedAt
) {
    public double effectiveBuyPrice() {
        return adminOverride != null && adminOverride > 0 ? adminOverride : currentPrice;
    }

    public double effectiveSellPrice(double spreadPercent) {
        return Math.max(0.01, Math.round(effectiveBuyPrice() * (1.0 - spreadPercent) * 100.0) / 100.0);
    }
}
