package com.playcity.library.storage;

import org.bukkit.configuration.file.FileConfiguration;

/** PostgreSQL 접속/풀 설정. */
public record PostgresSettings(
        String host, int port, String database, String user, String password,
        int poolSize, long connectionTimeoutMs, boolean useSsl
) {
    public static PostgresSettings fromConfig(FileConfiguration config) {
        return new PostgresSettings(
                config.getString("storage.postgresql.host", "localhost"),
                config.getInt("storage.postgresql.port", 5432),
                config.getString("storage.postgresql.database", "library"),
                config.getString("storage.postgresql.user", "library"),
                config.getString("storage.postgresql.password", ""),
                Math.max(1, config.getInt("storage.postgresql.pool-size", 10)),
                Math.max(1000L, config.getLong("storage.postgresql.connection-timeout-ms", 10000L)),
                config.getBoolean("storage.postgresql.use-ssl", false));
    }

    public String jdbcUrl() {
        return "jdbc:postgresql://" + host + ":" + port + "/" + database
                + "?sslmode=" + (useSsl ? "require" : "disable");
    }
}
