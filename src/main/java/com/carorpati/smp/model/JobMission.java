package com.carorpati.smp.model;

import java.util.UUID;

public record JobMission(
    long id,
    UUID uuid,
    JobType jobType,
    String period,
    String description,
    int targetCount,
    int progressCount,
    double rewardMoney,
    double rewardXp,
    boolean claimed,
    long expiresAt
) {
    public boolean isComplete() {
        return progressCount >= targetCount;
    }
}
