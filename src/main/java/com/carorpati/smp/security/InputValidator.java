package com.carorpati.smp.security;

import java.util.OptionalDouble;
import java.util.regex.Pattern;

public final class InputValidator {
    private static final Pattern SAFE_NAME = Pattern.compile("^[A-Za-z0-9 _-]{3,32}$");
    private static final Pattern PIN_PATTERN = Pattern.compile("^[0-9]{4,6}$");

    private InputValidator() {}

    public static OptionalDouble parsePositiveAmount(String raw, double maxAllowed) {
        if (raw == null || raw.isBlank()) {
            return OptionalDouble.empty();
        }
        try {
            double value = Double.parseDouble(raw.replace(",", ""));
            if (!Double.isFinite(value) || value <= 0.0 || value > maxAllowed) {
                return OptionalDouble.empty();
            }
            return OptionalDouble.of(roundMoney(value));
        } catch (NumberFormatException ex) {
            return OptionalDouble.empty();
        }
    }

    public static double roundMoney(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public static boolean isValidName(String name) {
        return name != null && SAFE_NAME.matcher(name.trim()).matches();
    }

    public static boolean isValidPin(String pin) {
        return pin != null && PIN_PATTERN.matcher(pin).matches();
    }

    public static String sanitizeLabel(String raw, int maxLen) {
        if (raw == null) {
            return "";
        }
        String cleaned = raw.replaceAll("[\\r\\n\\t]", " ").trim();
        return cleaned.length() > maxLen ? cleaned.substring(0, maxLen) : cleaned;
    }
}
