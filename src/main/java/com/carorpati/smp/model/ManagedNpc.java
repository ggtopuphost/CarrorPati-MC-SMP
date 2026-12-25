package com.carorpati.smp.model;

import java.util.UUID;

public record ManagedNpc(
    String npcId,
    NpcType npcType,
    String displayName,
    String worldName,
    double x,
    double y,
    double z,
    float yaw,
    float pitch,
    String skinName,
    String actionCommand,
    UUID entityUuid,
    long createdAt
) {}
