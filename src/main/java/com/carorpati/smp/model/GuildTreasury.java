package com.carorpati.smp.model;

import java.util.UUID;

public record GuildTreasury(
    String guildId,
    String guildName,
    UUID leaderUuid,
    double balance,
    double taxRatePercent,
    long createdAt
) {}
