package com.carorpati.smp.model;

import java.util.UUID;

public record PlayerJobProfile(
    UUID uuid,
    JobType jobType,
    boolean active,
    int level,
    double xp,
    double totalEarned,
    long totalActions,
    long lastSwitchedAt
) {}
