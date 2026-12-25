package com.carorpati.smp.model;

public record BusinessProduct(
    long id,
    long businessId,
    byte[] itemData,
    String itemLabel,
    double unitPrice,
    int stockQty,
    int soldQty
) {}
