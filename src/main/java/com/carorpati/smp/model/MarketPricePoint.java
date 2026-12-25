package com.carorpati.smp.model;

public record MarketPricePoint(long id, String material, double price, double supply, double demand, long recordedAt) {}
