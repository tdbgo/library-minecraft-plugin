package com.playcity.library.storage;

import com.playcity.library.book.Isbn;
import com.zaxxer.hikari.HikariConfig;
import org.postgresql.ds.PGSimpleDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.logging.Logger;

/** PostgreSQL 기반 공유 저장소. */
public final class PostgresStorage extends AbstractJdbcStorage {

    private final PostgresSettings settings;
    private final Function<PostgresSettings, DataSource> dataSourceFactory;

    public PostgresStorage(Logger logger, PostgresSettings settings, Isbn isbn) {
        this(logger, settings, isbn, PostgresStorage::createDataSource);
    }

    PostgresStorage(Logger logger, PostgresSettings settings, Isbn isbn,
                    Function<PostgresSettings, DataSource> dataSourceFactory) {
        super(logger, isbn);
        this.settings = settings;
        this.dataSourceFactory = Objects.requireNonNull(dataSourceFactory, "dataSourceFactory");
    }

    @Override
    public StorageType type() {
        return StorageType.POSTGRESQL;
    }

    @Override
    protected void configureDataSource(HikariConfig config) {
        // Paper에서는 Hikari와 JDBC 드라이버가 서로 다른 플러그인 클래스 로더에서 보일 수 있다.
        // DriverManager/driverClassName 조회를 우회하고 이 플러그인이 직접 만든 DataSource를 전달한다.
        config.setDataSource(dataSourceFactory.apply(settings));
        config.setMaximumPoolSize(settings.poolSize());
        config.setConnectionTimeout(settings.connectionTimeoutMs());
        config.setPoolName("Library-PostgreSQL");
    }

    private static DataSource createDataSource(PostgresSettings settings) {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setServerNames(new String[]{settings.host()});
        dataSource.setPortNumbers(new int[]{settings.port()});
        dataSource.setDatabaseName(settings.database());
        dataSource.setUser(settings.user());
        dataSource.setPassword(settings.password());
        dataSource.setSslMode(settings.useSsl() ? "require" : "disable");
        return dataSource;
    }

    @Override
    protected List<String> schemaStatements() {
        return List.of(
                """
                CREATE TABLE IF NOT EXISTS library_book (
                  isbn VARCHAR(24) PRIMARY KEY, title VARCHAR(128) NOT NULL,
                  author_uuid CHAR(36) NOT NULL, author_name VARCHAR(64) NOT NULL,
                  category VARCHAR(48) NOT NULL DEFAULT 'general', current_version INTEGER NOT NULL DEFAULT 1,
                  takeout VARCHAR(16) NOT NULL DEFAULT 'ALLOW', status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED',
                  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""",
                "CREATE INDEX IF NOT EXISTS idx_author ON library_book(author_uuid)",
                "CREATE INDEX IF NOT EXISTS idx_category ON library_book(category)",
                "CREATE INDEX IF NOT EXISTS idx_status ON library_book(status)",
                """
                CREATE TABLE IF NOT EXISTS library_book_page (
                  isbn VARCHAR(24) NOT NULL REFERENCES library_book(isbn) ON DELETE CASCADE,
                  version INTEGER NOT NULL, page_no INTEGER NOT NULL, content TEXT NOT NULL,
                  editor_uuid CHAR(36) NOT NULL, edited_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (isbn,version,page_no)
                )""",
                """
                CREATE TABLE IF NOT EXISTS library_region (
                  name VARCHAR(48) PRIMARY KEY, world VARCHAR(64) NOT NULL,
                  min_x INTEGER, min_y INTEGER, min_z INTEGER, max_x INTEGER, max_y INTEGER, max_z INTEGER,
                  region_id VARCHAR(64), default_takeout VARCHAR(16) NOT NULL DEFAULT 'READ_ONLY',
                  type VARCHAR(16) NOT NULL DEFAULT 'AABB', seed_x INTEGER NOT NULL DEFAULT 0,
                  seed_y INTEGER NOT NULL DEFAULT 0, seed_z INTEGER NOT NULL DEFAULT 0
                )""",
                """
                CREATE TABLE IF NOT EXISTS library_holding (
                  library_name VARCHAR(48) NOT NULL REFERENCES library_region(name)
                    ON UPDATE CASCADE ON DELETE CASCADE,
                  isbn VARCHAR(24) NOT NULL REFERENCES library_book(isbn)
                    ON UPDATE CASCADE ON DELETE CASCADE,
                  acquired_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (library_name,isbn)
                )""",
                "CREATE INDEX IF NOT EXISTS idx_holding_isbn ON library_holding(isbn)",
                """
                CREATE TABLE IF NOT EXISTS library_shelf (
                  world VARCHAR(64) NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                  isbn VARCHAR(24) NOT NULL, PRIMARY KEY (world,x,y,z)
                )""",
                "CREATE INDEX IF NOT EXISTS idx_shelf_isbn ON library_shelf(isbn)",
                """
                CREATE TABLE IF NOT EXISTS library_read_log (
                  id BIGSERIAL PRIMARY KEY, isbn VARCHAR(24) NOT NULL, reader_uuid CHAR(36) NOT NULL,
                  library VARCHAR(48), read_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""",
                "CREATE INDEX IF NOT EXISTS idx_isbn ON library_read_log(isbn)",
                "CREATE INDEX IF NOT EXISTS idx_reader ON library_read_log(reader_uuid)",
                "CREATE TABLE IF NOT EXISTS library_seq (name VARCHAR(32) PRIMARY KEY, next_val BIGINT NOT NULL)",
                """
                CREATE TABLE IF NOT EXISTS library_admin_log (
                  id BIGSERIAL PRIMARY KEY, action VARCHAR(32) NOT NULL, isbn VARCHAR(24),
                  actor VARCHAR(64) NOT NULL, source VARCHAR(16) NOT NULL DEFAULT 'PLUGIN',
                  detail VARCHAR(255), acted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""",
                "CREATE INDEX IF NOT EXISTS idx_admin_isbn ON library_admin_log(isbn)",
                "CREATE INDEX IF NOT EXISTS idx_admin_action ON library_admin_log(action)",
                "CREATE TABLE IF NOT EXISTS library_schema_meta (id INTEGER PRIMARY KEY, version INTEGER NOT NULL)"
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

    @Override
    protected void afterSnapshotImport(Connection conn, StorageSnapshot snapshot) throws Exception {
        try (Statement st = conn.createStatement()) {
            st.execute("SELECT setval(pg_get_serial_sequence('library_read_log','id'), "
                    + "COALESCE((SELECT MAX(id) FROM library_read_log),1), "
                    + "EXISTS(SELECT 1 FROM library_read_log))");
            st.execute("SELECT setval(pg_get_serial_sequence('library_admin_log','id'), "
                    + "COALESCE((SELECT MAX(id) FROM library_admin_log),1), "
                    + "EXISTS(SELECT 1 FROM library_admin_log))");
        }
    }
}
