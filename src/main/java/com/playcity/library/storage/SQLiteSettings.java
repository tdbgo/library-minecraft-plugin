package com.playcity.library.storage;

import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.nio.file.Path;

/** SQLite 파일 설정. 상대 경로는 플러그인 데이터 폴더 기준이다. */
public record SQLiteSettings(Path file, int busyTimeoutMs) {

    public static SQLiteSettings fromConfig(FileConfiguration config, File dataFolder) {
        String configured = config.getString("storage.sqlite.file", "library.db");
        Path path = Path.of(configured == null || configured.isBlank() ? "library.db" : configured);
        if (!path.isAbsolute()) {
            path = dataFolder.toPath().resolve(path);
        }
        return new SQLiteSettings(path.toAbsolutePath().normalize(),
                Math.max(1000, config.getInt("storage.sqlite.busy-timeout-ms", 5000)));
    }

    public String jdbcUrl() {
        String normalized = file.toString().replace('\\', '/');
        return "jdbc:sqlite:" + normalized;
    }
}
