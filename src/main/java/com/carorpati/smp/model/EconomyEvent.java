package com.carorpati.smp.model;

public record EconomyEvent(
    long id,
    EventType eventType,
    String title,
    double multiplier,
    boolean active,
    long startedAt,
    long endsAt,
    String metadataJson
) {}
