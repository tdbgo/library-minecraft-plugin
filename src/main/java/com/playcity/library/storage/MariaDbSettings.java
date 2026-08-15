package com.playcity.library.storage;

import org.bukkit.configuration.file.FileConfiguration;

/** MariaDB 접속/풀 설정. config.yml의 storage.mariadb.* 에서 로드. */
public record MariaDbSettings(
        String host,
        int port,
        String database,
        String user,
        String password,
        int poolSize,
        long connectionTimeoutMs,
        boolean useSsl
) {
    public static MariaDbSettings fromConfig(FileConfiguration config) {
        return new MariaDbSettings(
                config.getString("storage.mariadb.host", "localhost"),
                config.getInt("storage.mariadb.port", 3306),
                config.getString("storage.mariadb.database", "library"),
                config.getString("storage.mariadb.user", "library"),
                config.getString("storage.mariadb.password", ""),
                Math.max(1, config.getInt("storage.mariadb.pool-size", 10)),
                Math.max(1000L, config.getLong("storage.mariadb.connection-timeout-ms", 10000L)),
                config.getBoolean("storage.mariadb.use-ssl", false)
        );
    }

    public String jdbcUrl() {
        return "jdbc:mariadb://" + host + ":" + port + "/" + database
                + "?useSSL=" + useSsl
                + "&characterEncoding=UTF-8"
                + "&useUnicode=true";
    }
}
