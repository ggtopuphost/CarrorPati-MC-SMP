package com.carorpati.smp.model;

import java.util.UUID;

public record AuctionListing(
    long id,
    UUID sellerUuid,
    String sellerName,
    String category,
    String itemLabel,
    byte[] itemData,
    double startingBid,
    double currentBid,
    double buyNowPrice,
    UUID highestBidderUuid,
    String highestBidderName,
    AuctionStatus status,
    long createdAt,
    long expiresAt,
    Long settledAt
) {}
