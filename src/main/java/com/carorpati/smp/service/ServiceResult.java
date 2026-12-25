package com.carorpati.smp.service;

public record ServiceResult<T>(boolean success, String message, T data) {
    public static <T> ServiceResult<T> ok(String message, T data) {
        return new ServiceResult<>(true, message, data);
    }

    public static <T> ServiceResult<T> ok(String message) {
        return new ServiceResult<>(true, message, null);
    }

    public static <T> ServiceResult<T> fail(String message) {
        return new ServiceResult<>(false, message, null);
    }
}
