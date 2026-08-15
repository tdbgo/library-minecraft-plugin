package com.playcity.library.storage;

import com.playcity.library.book.Isbn;
import com.zaxxer.hikari.HikariConfig;

import java.util.List;
import java.util.logging.Logger;

/** MariaDB 기반 저장소. 공통 CRUD는 {@link AbstractJdbcStorage}가 담당한다. */
public final class MariaDbStorage extends AbstractJdbcStorage {

    private final MariaDbSettings settings;

    public MariaDbStorage(Logger logger, MariaDbSettings settings, Isbn isbn) {
        super(logger, isbn);
        this.settings = settings;
    }

    @Override
    public StorageType type() {
        return StorageType.MARIADB;
    }

    @Override
    protected void configureDataSource(HikariConfig config) {
        config.setJdbcUrl(settings.jdbcUrl());
        // Paper의 플러그인 클래스 로더에서는 DriverManager 서비스 자동 탐색이 실패할 수 있다.
        config.setDriverClassName("org.mariadb.jdbc.Driver");
        config.setUsername(settings.user());
        config.setPassword(settings.password());
        config.setMaximumPoolSize(settings.poolSize());
        config.setConnectionTimeout(settings.connectionTimeoutMs());
        config.setPoolName("Library-MariaDB");
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
    }

    @Override
    protected List<String> schemaStatements() {
        return List.of(
                """
                CREATE TABLE IF NOT EXISTS library_book (
                  isbn VARCHAR(24) NOT NULL PRIMARY KEY, title VARCHAR(128) NOT NULL,
                  author_uuid CHAR(36) NOT NULL, author_name VARCHAR(64) NOT NULL,
                  category VARCHAR(48) NOT NULL DEFAULT 'general', current_version INT NOT NULL DEFAULT 1,
                  takeout VARCHAR(16) NOT NULL DEFAULT 'ALLOW', status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED',
                  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  INDEX idx_author (author_uuid), INDEX idx_category (category), INDEX idx_status (status)
                ) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci""",
                """
                CREATE TABLE IF NOT EXISTS library_book_page (
                  isbn VARCHAR(24) NOT NULL, version INT NOT NULL, page_no INT NOT NULL,
                  content TEXT NOT NULL, editor_uuid CHAR(36) NOT NULL,
                  edited_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (isbn,version,page_no),
                  CONSTRAINT fk_page_book FOREIGN KEY (isbn) REFERENCES library_book(isbn) ON DELETE CASCADE
                ) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci""",
                """
                CREATE TABLE IF NOT EXISTS library_region (
                  name VARCHAR(48) NOT NULL PRIMARY KEY, world VARCHAR(64) NOT NULL,
                  min_x INT, min_y INT, min_z INT, max_x INT, max_y INT, max_z INT,
                  region_id VARCHAR(64) NULL, default_takeout VARCHAR(16) NOT NULL DEFAULT 'READ_ONLY',
                  type VARCHAR(16) NOT NULL DEFAULT 'AABB', seed_x INT NOT NULL DEFAULT 0,
                  seed_y INT NOT NULL DEFAULT 0, seed_z INT NOT NULL DEFAULT 0
                ) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci""",
                """
                CREATE TABLE IF NOT EXISTS library_holding (
                  library_name VARCHAR(48) NOT NULL, isbn VARCHAR(24) NOT NULL,
                  acquired_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (library_name,isbn), INDEX idx_holding_isbn (isbn),
                  CONSTRAINT fk_holding_library FOREIGN KEY (library_name) REFERENCES library_region(name)
                    ON UPDATE CASCADE ON DELETE CASCADE,
                  CONSTRAINT fk_holding_book FOREIGN KEY (isbn) REFERENCES library_book(isbn)
                    ON UPDATE CASCADE ON DELETE CASCADE
                ) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci""",
                """
                CREATE TABLE IF NOT EXISTS library_shelf (
                  world VARCHAR(64) NOT NULL, x INT NOT NULL, y INT NOT NULL, z INT NOT NULL,
                  isbn VARCHAR(24) NOT NULL, PRIMARY KEY (world,x,y,z), INDEX idx_shelf_isbn (isbn)
                ) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci""",
                """
                CREATE TABLE IF NOT EXISTS library_read_log (
                  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, isbn VARCHAR(24) NOT NULL,
                  reader_uuid CHAR(36) NOT NULL, library VARCHAR(48) NULL,
                  read_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  INDEX idx_isbn (isbn), INDEX idx_reader (reader_uuid)
                ) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci""",
                """
                CREATE TABLE IF NOT EXISTS library_seq (
                  name VARCHAR(32) NOT NULL PRIMARY KEY, next_val BIGINT NOT NULL
                ) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci""",
                """
                CREATE TABLE IF NOT EXISTS library_admin_log (
                  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, action VARCHAR(32) NOT NULL,
                  isbn VARCHAR(24) NULL, actor VARCHAR(64) NOT NULL,
                  source VARCHAR(16) NOT NULL DEFAULT 'PLUGIN', detail VARCHAR(255) NULL,
                  acted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  INDEX idx_admin_isbn (isbn), INDEX idx_admin_action (action)
                ) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci""",
                """
                CREATE TABLE IF NOT EXISTS library_schema_meta (
                  id INT NOT NULL PRIMARY KEY, version INT NOT NULL
                ) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"""
        );
    }

    @Override
    protected List<String> schemaMigrations() {
        return List.of(
                "ALTER TABLE library_region ADD COLUMN IF NOT EXISTS type VARCHAR(16) NOT NULL DEFAULT 'AABB'",
                "ALTER TABLE library_region ADD COLUMN IF NOT EXISTS seed_x INT NOT NULL DEFAULT 0",
                "ALTER TABLE library_region ADD COLUMN IF NOT EXISTS seed_y INT NOT NULL DEFAULT 0",
                "ALTER TABLE library_region ADD COLUMN IF NOT EXISTS seed_z INT NOT NULL DEFAULT 0"
        );
    }

    @Override
    protected String ensureSequenceSql() {
        return "INSERT IGNORE INTO library_seq(name,next_val) VALUES ('isbn',1)";
    }

    @Override
    protected String regionUpsertSql() {
        return "INSERT INTO library_region(name,world,min_x,min_y,min_z,max_x,max_y,max_z,region_id,"
                + "default_takeout,type,seed_x,seed_y,seed_z) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?) "
                + "ON DUPLICATE KEY UPDATE world=VALUES(world),min_x=VALUES(min_x),min_y=VALUES(min_y),"
                + "min_z=VALUES(min_z),max_x=VALUES(max_x),max_y=VALUES(max_y),max_z=VALUES(max_z),"
                + "region_id=VALUES(region_id),default_takeout=VALUES(default_takeout),type=VALUES(type),"
                + "seed_x=VALUES(seed_x),seed_y=VALUES(seed_y),seed_z=VALUES(seed_z)";
    }

    @Override
    protected String holdingUpsertSql() {
        return "INSERT IGNORE INTO library_holding(library_name,isbn) VALUES (?,?)";
    }

    @Override
    protected String shelfUpsertSql() {
        return "INSERT INTO library_shelf(world,x,y,z,isbn) VALUES (?,?,?,?,?) "
                + "ON DUPLICATE KEY UPDATE isbn=VALUES(isbn)";
    }
}
