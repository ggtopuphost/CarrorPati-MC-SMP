package com.carorpati.smp.model;

import java.util.UUID;

public record PropertyPlot(
    long id,
    String plotName,
    String worldName,
    int x,
    int y,
    int z,
    UUID ownerUuid,
    UUID tenantUuid,
    double purchasePrice,
    double weeklyRent,
    long rentDueAt
) {}
