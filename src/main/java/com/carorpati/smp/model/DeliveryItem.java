package com.carorpati.smp.model;

import java.util.UUID;

public record DeliveryItem(
    long id,
    UUID playerUuid,
    String source,
    String itemLabel,
    byte[] itemData,
    boolean claimed,
    long createdAt
) {}
