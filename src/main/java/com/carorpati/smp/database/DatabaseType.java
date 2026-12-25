package com.carorpati.smp.database;

import java.util.Locale;

public enum DatabaseType {
    SQLITE,
    MYSQL;

    public static DatabaseType fromString(String value) {
        if (value == null) {
            return SQLITE;
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "MYSQL", "MARIADB" -> MYSQL;
            default -> SQLITE;
        };
    }
}
