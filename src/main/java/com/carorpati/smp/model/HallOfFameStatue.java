package com.carorpati.smp.model;

import java.util.UUID;

public record HallOfFameStatue(
    String statueId,
    int rankPosition,
    String worldName,
    double x,
    double y,
    double z,
    float yaw,
    UUID currentPlayerUuid,
    String currentPlayerName,
    double currentWealth,
    UUID hologramUuid,
    long updatedAt
) {}
