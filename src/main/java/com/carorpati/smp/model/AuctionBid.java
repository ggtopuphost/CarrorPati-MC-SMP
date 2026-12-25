package com.carorpati.smp.model;

import java.util.UUID;

public record AuctionBid(
    long id,
    long auctionId,
    UUID bidderUuid,
    String bidderName,
    double amount,
    boolean refunded,
    long createdAt
) {}
