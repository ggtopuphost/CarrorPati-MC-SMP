package com.carorpati.smp.model;

import java.util.UUID;

public record BusinessEmployee(
    long businessId,
    UUID employeeUuid,
    String employeeName,
    BusinessRank rank,
    double salary,
    long lastPaidAt,
    long hiredAt
) {}
