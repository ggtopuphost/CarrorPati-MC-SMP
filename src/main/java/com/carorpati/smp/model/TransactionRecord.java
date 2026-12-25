package com.carorpati.smp.model;

import java.util.UUID;

public record TransactionRecord(
    String txId,
    String idempotencyKey,
    UUID senderUuid,
    UUID receiverUuid,
    String currency,
    double amount,
    double fee,
    double tax,
    String txType,
    String referenceId,
    String note,
    long createdAt
) {}
