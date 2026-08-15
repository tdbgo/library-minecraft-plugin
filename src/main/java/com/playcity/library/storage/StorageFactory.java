package com.playcity.library.storage;

import com.playcity.library.book.Isbn;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.util.logging.Logger;

/** 설정에서 선택한 저장소 구현체를 생성한다. initialize 호출은 사용자가 담당한다. */
public final class StorageFactory {

    private StorageFactory() {
    }

    public static LibraryStorage create(StorageType type, FileConfiguration config,
                                        File dataFolder, Logger logger, Isbn isbn) {
        return switch (type) {
            case SQLITE -> new SQLiteStorage(logger, SQLiteSettings.fromConfig(config, dataFolder), isbn);
            case MARIADB -> new MariaDbStorage(logger, MariaDbSettings.fromConfig(config), isbn);
            case POSTGRESQL -> new PostgresStorage(logger, PostgresSettings.fromConfig(config), isbn);
        };
    }
}
