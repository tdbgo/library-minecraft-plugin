package com.playcity.library.storage;

import java.util.Locale;

/** Library가 지원하는 영속 저장소. */
public enum StorageType {
    SQLITE("sqlite"),
    MARIADB("mariadb"),
    POSTGRESQL("postgresql");

    private final String configValue;

    StorageType(String configValue) {
        this.configValue = configValue;
    }

    public String configValue() {
        return configValue;
    }

    public static StorageType parse(String value) {
        String normalized = value == null ? "sqlite" : value.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "sqlite", "sqlite3" -> SQLITE;
            case "mariadb", "mysql" -> MARIADB;
            case "postgresql", "postgres", "pg", "pgdb" -> POSTGRESQL;
            default -> throw new IllegalArgumentException(
                    "지원하지 않는 저장소: " + value + " (sqlite|mariadb|postgresql)");
        };
    }
}
