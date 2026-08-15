package com.playcity.library.storage;

import com.playcity.library.book.Isbn;
import com.zaxxer.hikari.HikariConfig;

import java.nio.file.Files;
import java.util.List;
import java.util.logging.Logger;

/** 외부 DB 서버 없이 사용하는 단일 파일 SQLite 저장소. */
public final class SQLiteStorage extends AbstractJdbcStorage {

    private final SQLiteSettings settings;

    public SQLiteStorage(Logger logger, SQLiteSettings settings, Isbn isbn) {
        super(logger, isbn);
        this.settings = settings;
    }

    @Override
    public StorageType type() {
        return StorageType.SQLITE;
    }

    @Override
    protected void configureDataSource(HikariConfig config) {
        try {
            Files.createDirectories(settings.file().getParent());
        } catch (Exception e) {
            throw new IllegalStateException("SQLite 폴더 생성 실패: " + settings.file().getParent(), e);
        }
        config.setJdbcUrl(settings.jdbcUrl());
        config.setDriverClassName("org.sqlite.JDBC");
        config.setMaximumPoolSize(1);
        config.setConnectionTimeout(settings.busyTimeoutMs() + 1000L);
        config.setPoolName("Library-SQLite");
        config.addDataSourceProperty("foreign_keys", "true");
        config.addDataSourceProperty("journal_mode", "WAL");
        config.addDataSourceProperty("synchronous", "NORMAL");
        config.addDataSourceProperty("busy_timeout", Integer.toString(settings.busyTimeoutMs()));
        // CURRENT_TIMESTAMP 기본값과 JDBC setTimestamp가 모두 같은 텍스트 형식을 쓰게 한다.
        config.addDataSourceProperty("date_class", "TEXT");
        config.addDataSourceProperty("date_precision", "MILLISECONDS");
        config.addDataSourceProperty("date_string_format", "yyyy-MM-dd HH:mm:ss.SSS");
    }

    @Override
    protected List<String> schemaStatements() {
        return List.of(
                """
                CREATE TABLE IF NOT EXISTS library_book (
                  isbn TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, author_uuid TEXT NOT NULL,
                  author_name TEXT NOT NULL, category TEXT NOT NULL DEFAULT 'general',
                  current_version INTEGER NOT NULL DEFAULT 1, takeout TEXT NOT NULL DEFAULT 'ALLOW',
                  status TEXT NOT NULL DEFAULT 'PUBLISHED', created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""",
                "CREATE INDEX IF NOT EXISTS idx_author ON library_book(author_uuid)",
                "CREATE INDEX IF NOT EXISTS idx_category ON library_book(category)",
                "CREATE INDEX IF NOT EXISTS idx_status ON library_book(status)",
                """
                CREATE TABLE IF NOT EXISTS library_book_page (
                  isbn TEXT NOT NULL, version INTEGER NOT NULL, page_no INTEGER NOT NULL,
                  content TEXT NOT NULL, editor_uuid TEXT NOT NULL,
                  edited_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (isbn,version,page_no),
                  FOREIGN KEY (isbn) REFERENCES library_book(isbn) ON DELETE CASCADE
                )""",
                """
                CREATE TABLE IF NOT EXISTS library_region (
                  name TEXT NOT NULL PRIMARY KEY, world TEXT NOT NULL,
                  min_x INTEGER, min_y INTEGER, min_z INTEGER, max_x INTEGER, max_y INTEGER, max_z INTEGER,
                  region_id TEXT NULL, default_takeout TEXT NOT NULL DEFAULT 'READ_ONLY',
                  type TEXT NOT NULL DEFAULT 'AABB', seed_x INTEGER NOT NULL DEFAULT 0,
                  seed_y INTEGER NOT NULL DEFAULT 0, seed_z INTEGER NOT NULL DEFAULT 0
                )""",
                """
                CREATE TABLE IF NOT EXISTS library_holding (
                  library_name TEXT NOT NULL, isbn TEXT NOT NULL,
                  acquired_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (library_name,isbn),
                  FOREIGN KEY (library_name) REFERENCES library_region(name) ON UPDATE CASCADE ON DELETE CASCADE,
                  FOREIGN KEY (isbn) REFERENCES library_book(isbn) ON UPDATE CASCADE ON DELETE CASCADE
                )""",
                "CREATE INDEX IF NOT EXISTS idx_holding_isbn ON library_holding(isbn)",
                """
                CREATE TABLE IF NOT EXISTS library_shelf (
                  world TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                  isbn TEXT NOT NULL, PRIMARY KEY (world,x,y,z)
                )""",
                "CREATE INDEX IF NOT EXISTS idx_shelf_isbn ON library_shelf(isbn)",
                """
                CREATE TABLE IF NOT EXISTS library_read_log (
                  id INTEGER PRIMARY KEY AUTOINCREMENT, isbn TEXT NOT NULL, reader_uuid TEXT NOT NULL,
                  library TEXT NULL, read_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""",
                "CREATE INDEX IF NOT EXISTS idx_isbn ON library_read_log(isbn)",
                "CREATE INDEX IF NOT EXISTS idx_reader ON library_read_log(reader_uuid)",
                "CREATE TABLE IF NOT EXISTS library_seq (name TEXT NOT NULL PRIMARY KEY, next_val INTEGER NOT NULL)",
                """
                CREATE TABLE IF NOT EXISTS library_admin_log (
                  id INTEGER PRIMARY KEY AUTOINCREMENT, action TEXT NOT NULL, isbn TEXT NULL,
                  actor TEXT NOT NULL, source TEXT NOT NULL DEFAULT 'PLUGIN', detail TEXT NULL,
                  acted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""",
                "CREATE INDEX IF NOT EXISTS idx_admin_isbn ON library_admin_log(isbn)",
                "CREATE INDEX IF NOT EXISTS idx_admin_action ON library_admin_log(action)",
                "CREATE TABLE IF NOT EXISTS library_schema_meta (id INTEGER NOT NULL PRIMARY KEY, version INTEGER NOT NULL)"
        );
    }

    @Override
    protected String ensureSequenceSql() {
        return "INSERT INTO library_seq(name,next_val) VALUES ('isbn',1) ON CONFLICT(name) DO NOTHING";
    }

    @Override
    protected String regionUpsertSql() {
        return "INSERT INTO library_region(name,world,min_x,min_y,min_z,max_x,max_y,max_z,region_id,"
                + "default_takeout,type,seed_x,seed_y,seed_z) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?) "
                + "ON CONFLICT(name) DO UPDATE SET world=excluded.world,min_x=excluded.min_x,"
                + "min_y=excluded.min_y,min_z=excluded.min_z,max_x=excluded.max_x,max_y=excluded.max_y,"
                + "max_z=excluded.max_z,region_id=excluded.region_id,default_takeout=excluded.default_takeout,"
                + "type=excluded.type,seed_x=excluded.seed_x,seed_y=excluded.seed_y,seed_z=excluded.seed_z";
    }

    @Override
    protected String holdingUpsertSql() {
        return "INSERT INTO library_holding(library_name,isbn) VALUES (?,?) "
                + "ON CONFLICT(library_name,isbn) DO NOTHING";
    }

    @Override
    protected String shelfUpsertSql() {
        return "INSERT INTO library_shelf(world,x,y,z,isbn) VALUES (?,?,?,?,?) "
                + "ON CONFLICT(world,x,y,z) DO UPDATE SET isbn=excluded.isbn";
    }
}
