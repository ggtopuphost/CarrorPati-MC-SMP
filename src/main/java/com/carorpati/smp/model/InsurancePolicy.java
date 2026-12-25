package com.carorpati.smp.model;

import java.util.UUID;

public record InsurancePolicy(
    long id,
    UUID playerUuid,
    String policyType,
    double coverageAmount,
    double premiumPaid,
    boolean active,
    long expiresAt
) {}
