package com.playcity.library.storage;

import com.playcity.library.book.Book;
import com.playcity.library.book.BookPage;
import com.playcity.library.book.BookStat;
import com.playcity.library.book.BookStatus;
import com.playcity.library.book.Isbn;
import com.playcity.library.book.TakeoutPolicy;
import com.playcity.library.region.LibraryRegion;
import com.playcity.library.region.RegionType;
import com.playcity.library.region.Shelf;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;

/** SQLite, MariaDB, PostgreSQL이 공유하는 JDBC 저장소 동작. */
public abstract class AbstractJdbcStorage implements LibraryStorage {

    protected static final int SCHEMA_VERSION = 2;

    protected final Logger logger;
    protected final Isbn isbn;
    private HikariDataSource dataSource;
    private volatile boolean writesAllowed = true;

    protected AbstractJdbcStorage(Logger logger, Isbn isbn) {
        this.logger = logger;
        this.isbn = isbn;
    }

    protected abstract void configureDataSource(HikariConfig config);

    protected abstract List<String> schemaStatements();

    protected List<String> schemaMigrations() {
        return List.of();
    }

    protected abstract String ensureSequenceSql();

    protected abstract String regionUpsertSql();

    protected abstract String holdingUpsertSql();

    protected abstract String shelfUpsertSql();

    protected void afterSnapshotImport(Connection conn, StorageSnapshot snapshot) throws Exception {
        // PostgreSQL처럼 별도 auto-increment 시퀀스가 있는 구현체만 재정의한다.
    }

    protected void afterDataSourceCreated() throws Exception {
        // SQLite PRAGMA 등 구현체별 초기화 지점.
    }

    @Override
    public final void initialize() throws Exception {
        HikariConfig config = new HikariConfig();
        configureDataSource(config);
        dataSource = new HikariDataSource(config);
        try {
            afterDataSourceCreated();
            createSchema();
            ensureSequenceRow();
            ensureSchemaVersion();
            logger.info(type().configValue() + " 저장소 초기화 완료.");
        } catch (Exception e) {
            close();
            throw e;
        }
    }

    @Override
    public final void close() {
        if (dataSource != null) {
            dataSource.close();
            dataSource = null;
        }
    }

    @Override
    public final boolean isReady() {
        return dataSource != null && !dataSource.isClosed();
    }

    @Override
    public final void setWritesAllowed(boolean allowed) {
        writesAllowed = allowed;
    }

    protected final Connection connection() throws Exception {
        if (!isReady()) {
            throw new IllegalStateException(type().configValue() + " 저장소가 준비되지 않았습니다.");
        }
        return dataSource.getConnection();
    }

    private void checkWrite() {
        if (!writesAllowed) {
            throw new IllegalStateException("저장소 마이그레이션 후 재시작 대기 중이므로 쓰기가 잠겨 있습니다.");
        }
    }

    private void createSchema() throws Exception {
        try (Connection conn = connection(); Statement st = conn.createStatement()) {
            for (String sql : schemaStatements()) {
                st.execute(sql);
            }
            for (String sql : schemaMigrations()) {
                try {
                    st.execute(sql);
                } catch (Exception e) {
                    logger.fine("스키마 호환 마이그레이션 건너뜀: " + e.getMessage());
                }
            }
        }
    }

    private void ensureSequenceRow() throws Exception {
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(ensureSequenceSql())) {
            ps.executeUpdate();
        }
    }

    private void ensureSchemaVersion() throws Exception {
        try (Connection conn = connection();
             PreparedStatement update = conn.prepareStatement(
                     "UPDATE library_schema_meta SET version=? WHERE id=1")) {
            update.setInt(1, SCHEMA_VERSION);
            if (update.executeUpdate() == 0) {
                try (PreparedStatement insert = conn.prepareStatement(
                        "INSERT INTO library_schema_meta(id, version) VALUES (1,?)")) {
                    insert.setInt(1, SCHEMA_VERSION);
                    insert.executeUpdate();
                }
            }
        }
    }

    // ── 발행/개정 ──────────────────────────────────────────────

    @Override
    public final Book publish(String title, UUID authorUuid, String authorName, String category,
                              TakeoutPolicy takeout, List<String> pageContents) throws Exception {
        checkWrite();
        try (Connection conn = connection()) {
            conn.setAutoCommit(false);
            try {
                long seq = nextIsbnSeq(conn);
                String newIsbn = isbn.format(seq);
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO library_book(isbn,title,author_uuid,author_name,category,"
                                + "current_version,takeout,status) VALUES (?,?,?,?,?,?,?,?)")) {
                    ps.setString(1, newIsbn);
                    ps.setString(2, title);
                    ps.setString(3, authorUuid.toString());
                    ps.setString(4, authorName);
                    ps.setString(5, category);
                    ps.setInt(6, 1);
                    ps.setString(7, takeout.name());
                    ps.setString(8, BookStatus.PUBLISHED.name());
                    ps.executeUpdate();
                }
                insertPages(conn, newIsbn, 1, authorUuid, pageContents);
                conn.commit();
                Instant now = Instant.now();
                return new Book(newIsbn, title, authorUuid, authorName, category, 1,
                        takeout, BookStatus.PUBLISHED, now, now);
            } catch (Exception e) {
                rollback(conn, e);
                throw e;
            } finally {
                restoreAutoCommit(conn);
            }
        }
    }

    @Override
    public final int revise(String isbnValue, UUID editorUuid, List<String> pageContents) throws Exception {
        checkWrite();
        try (Connection conn = connection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE library_book SET current_version=current_version+1, "
                                + "updated_at=CURRENT_TIMESTAMP WHERE isbn=?")) {
                    ps.setString(1, isbnValue);
                    if (ps.executeUpdate() == 0) {
                        throw new IllegalArgumentException("존재하지 않는 ISBN: " + isbnValue);
                    }
                }
                int newVersion;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT current_version FROM library_book WHERE isbn=?")) {
                    ps.setString(1, isbnValue);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException("존재하지 않는 ISBN: " + isbnValue);
                        }
                        newVersion = rs.getInt(1);
                    }
                }
                insertPages(conn, isbnValue, newVersion, editorUuid, pageContents);
                conn.commit();
                return newVersion;
            } catch (Exception e) {
                rollback(conn, e);
                throw e;
            } finally {
                restoreAutoCommit(conn);
            }
        }
    }

    private void insertPages(Connection conn, String isbnValue, int version, UUID editor,
                             List<String> contents) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO library_book_page(isbn,version,page_no,content,editor_uuid) VALUES (?,?,?,?,?)")) {
            for (int i = 0; i < contents.size(); i++) {
                ps.setString(1, isbnValue);
                ps.setInt(2, version);
                ps.setInt(3, i);
                ps.setString(4, contents.get(i) == null ? "" : contents.get(i));
                ps.setString(5, editor.toString());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private long nextIsbnSeq(Connection conn) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE library_seq SET next_val=next_val+1 WHERE name='isbn'")) {
            if (ps.executeUpdate() == 0) {
                throw new IllegalStateException("library_seq 'isbn' 행이 없습니다.");
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT next_val FROM library_seq WHERE name='isbn'");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getLong(1) - 1L;
            }
            throw new IllegalStateException("library_seq 'isbn' 행이 없습니다.");
        }
    }

    // ── 조회 ──────────────────────────────────────────────────

    @Override
    public final Optional<Book> findBook(String isbnValue) throws Exception {
        try (Connection conn = connection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM library_book WHERE isbn=?")) {
            ps.setString(1, isbnValue);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapBook(rs)) : Optional.empty();
            }
        }
    }

    @Override
    public final List<BookPage> loadPages(String isbnValue, int version) throws Exception {
        try (Connection conn = connection()) {
            int selectedVersion = version;
            if (selectedVersion <= 0) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT current_version FROM library_book WHERE isbn=?")) {
                    ps.setString(1, isbnValue);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            return List.of();
                        }
                        selectedVersion = rs.getInt(1);
                    }
                }
            }
            List<BookPage> pages = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT page_no,content FROM library_book_page "
                            + "WHERE isbn=? AND version=? ORDER BY page_no")) {
                ps.setString(1, isbnValue);
                ps.setInt(2, selectedVersion);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        pages.add(new BookPage(rs.getInt(1), rs.getString(2)));
                    }
                }
            }
            return pages;
        }
    }

    @Override
    public final List<Book> search(String keyword, int limit, int offset) throws Exception {
        String like = "%" + keyword + "%";
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM library_book WHERE status='PUBLISHED' AND "
                        + "(title LIKE ? OR author_name LIKE ? OR category LIKE ?) "
                        + "ORDER BY updated_at DESC LIMIT ? OFFSET ?")) {
            ps.setString(1, like);
            ps.setString(2, like);
            ps.setString(3, like);
            ps.setInt(4, Math.max(1, limit));
            ps.setInt(5, Math.max(0, offset));
            return readBooks(ps);
        }
    }

    @Override
    public final List<Book> listByCategory(String category, int limit, int offset) throws Exception {
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM library_book WHERE status='PUBLISHED' AND category=? "
                        + "ORDER BY updated_at DESC LIMIT ? OFFSET ?")) {
            ps.setString(1, category);
            ps.setInt(2, Math.max(1, limit));
            ps.setInt(3, Math.max(0, offset));
            return readBooks(ps);
        }
    }

    @Override
    public final List<Book> listAll(int limit, int offset) throws Exception {
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM library_book WHERE status='PUBLISHED' "
                        + "ORDER BY updated_at DESC LIMIT ? OFFSET ?")) {
            ps.setInt(1, Math.max(1, limit));
            ps.setInt(2, Math.max(0, offset));
            return readBooks(ps);
        }
    }

    private List<Book> readBooks(PreparedStatement ps) throws Exception {
        List<Book> books = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                books.add(mapBook(rs));
            }
        }
        return books;
    }

    @Override
    public final List<String> listCategories() throws Exception {
        List<String> categories = new ArrayList<>();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "SELECT DISTINCT category FROM library_book WHERE status='PUBLISHED' ORDER BY category");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                categories.add(rs.getString(1));
            }
        }
        return categories;
    }

    // ── 상태/영역/서가 ────────────────────────────────────────

    @Override
    public final void setStatus(String isbnValue, BookStatus status) throws Exception {
        checkWrite();
        updateBook("UPDATE library_book SET status=?,updated_at=CURRENT_TIMESTAMP WHERE isbn=?",
                status.name(), isbnValue);
    }

    @Override
    public final void setTakeout(String isbnValue, TakeoutPolicy takeout) throws Exception {
        checkWrite();
        updateBook("UPDATE library_book SET takeout=?,updated_at=CURRENT_TIMESTAMP WHERE isbn=?",
                takeout.name(), isbnValue);
    }

    @Override
    public final void setAuthor(String isbnValue, UUID authorUuid, String authorName) throws Exception {
        checkWrite();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "UPDATE library_book SET author_uuid=?,author_name=? WHERE isbn=?")) {
            ps.setString(1, authorUuid.toString());
            ps.setString(2, authorName);
            ps.setString(3, isbnValue);
            ps.executeUpdate();
        }
    }

    private void updateBook(String sql, String value, String isbnValue) throws Exception {
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, value);
            ps.setString(2, isbnValue);
            ps.executeUpdate();
        }
    }

    @Override
    public final void saveRegion(LibraryRegion r) throws Exception {
        checkWrite();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(regionUpsertSql())) {
            bindRegion(ps, r);
            ps.executeUpdate();
        }
    }

    @Override
    public final void deleteRegion(String name) throws Exception {
        checkWrite();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM library_region WHERE name=?")) {
            ps.setString(1, name);
            ps.executeUpdate();
        }
    }

    @Override
    public final List<LibraryRegion> loadRegions() throws Exception {
        try (Connection conn = connection()) {
            return readRegions(conn);
        }
    }

    @Override
    public final void addHolding(String libraryName, String isbnValue) throws Exception {
        checkWrite();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(holdingUpsertSql())) {
            ps.setString(1, libraryName);
            ps.setString(2, isbnValue);
            ps.executeUpdate();
        }
    }

    @Override
    public final void removeHolding(String libraryName, String isbnValue) throws Exception {
        checkWrite();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM library_holding WHERE library_name=? AND isbn=?")) {
            ps.setString(1, libraryName);
            ps.setString(2, isbnValue);
            ps.executeUpdate();
        }
    }

    @Override
    public final List<LibraryHolding> loadHoldings() throws Exception {
        try (Connection conn = connection()) {
            return readHoldings(conn);
        }
    }

    @Override
    public final long holdingCount(String libraryName) throws Exception {
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM library_holding h JOIN library_book b ON b.isbn=h.isbn "
                        + "WHERE h.library_name=? AND b.status='PUBLISHED'")) {
            ps.setString(1, libraryName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    @Override
    public final List<Book> listHoldings(String libraryName, String category, int limit, int offset)
            throws Exception {
        boolean filtered = category != null && !category.isBlank();
        String sql = "SELECT b.* FROM library_holding h JOIN library_book b ON b.isbn=h.isbn "
                + "WHERE h.library_name=? AND b.status='PUBLISHED' "
                + (filtered ? "AND b.category=? " : "")
                + "ORDER BY b.updated_at DESC LIMIT ? OFFSET ?";
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            int index = 1;
            ps.setString(index++, libraryName);
            if (filtered) {
                ps.setString(index++, category);
            }
            ps.setInt(index++, Math.max(1, limit));
            ps.setInt(index, Math.max(0, offset));
            return readBooks(ps);
        }
    }

    @Override
    public final List<String> listHoldingCategories(String libraryName) throws Exception {
        List<String> categories = new ArrayList<>();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "SELECT DISTINCT b.category FROM library_holding h "
                        + "JOIN library_book b ON b.isbn=h.isbn "
                        + "WHERE h.library_name=? AND b.status='PUBLISHED' ORDER BY b.category")) {
            ps.setString(1, libraryName);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    categories.add(rs.getString(1));
                }
            }
        }
        return categories;
    }

    @Override
    public final void setShelf(String world, int x, int y, int z, String isbnValue) throws Exception {
        checkWrite();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(shelfUpsertSql())) {
            ps.setString(1, world);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            ps.setString(5, isbnValue);
            ps.executeUpdate();
        }
    }

    @Override
    public final void clearShelf(String world, int x, int y, int z) throws Exception {
        checkWrite();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM library_shelf WHERE world=? AND x=? AND y=? AND z=?")) {
            ps.setString(1, world);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            ps.executeUpdate();
        }
    }

    @Override
    public final List<Shelf> loadShelves() throws Exception {
        try (Connection conn = connection()) {
            return readShelves(conn);
        }
    }

    // ── 로그/통계 ─────────────────────────────────────────────

    @Override
    public final void logRead(String isbnValue, UUID readerUuid, String library) throws Exception {
        checkWrite();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO library_read_log(isbn,reader_uuid,library) VALUES (?,?,?)")) {
            ps.setString(1, isbnValue);
            ps.setString(2, readerUuid.toString());
            ps.setString(3, library);
            ps.executeUpdate();
        }
    }

    @Override
    public final List<Book> recentBooks(UUID readerUuid, int limit) throws Exception {
        String sql = "SELECT b.* FROM library_book b JOIN ("
                + "SELECT isbn,MAX(read_at) AS last_read FROM library_read_log "
                + "WHERE reader_uuid=? GROUP BY isbn) recent ON recent.isbn=b.isbn "
                + "WHERE b.status='PUBLISHED' ORDER BY recent.last_read DESC,b.isbn DESC LIMIT ?";
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, readerUuid.toString());
            ps.setInt(2, Math.max(1, limit));
            return readBooks(ps);
        }
    }

    @Override
    public final long readCount(String isbnValue) throws Exception {
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM library_read_log WHERE isbn=?")) {
            ps.setString(1, isbnValue);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    @Override
    public final List<BookStat> topBooks(int limit, int days) throws Exception {
        String sql = "SELECT b.isbn,b.title,b.author_name,COUNT(l.id) reads "
                + "FROM library_read_log l JOIN library_book b ON b.isbn=l.isbn "
                + "WHERE b.status='PUBLISHED' "
                + (days > 0 ? "AND l.read_at>=? " : "")
                + "GROUP BY b.isbn,b.title,b.author_name ORDER BY reads DESC LIMIT ?";
        List<BookStat> stats = new ArrayList<>();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            int index = 1;
            if (days > 0) {
                ps.setTimestamp(index++, Timestamp.from(Instant.now().minus(days, ChronoUnit.DAYS)));
            }
            ps.setInt(index, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    stats.add(new BookStat(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4)));
                }
            }
        }
        return stats;
    }

    @Override
    public final void logAdmin(String action, String isbnValue, String actor, String detail) throws Exception {
        checkWrite();
        try (Connection conn = connection(); PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO library_admin_log(action,isbn,actor,source,detail) VALUES (?,?,?,'PLUGIN',?)")) {
            ps.setString(1, action);
            ps.setString(2, isbnValue);
            ps.setString(3, actor);
            ps.setString(4, detail);
            ps.executeUpdate();
        }
    }

    // ── 스냅샷 마이그레이션 ───────────────────────────────────

    @Override
    public final StorageSnapshot exportSnapshot() throws Exception {
        try (Connection conn = connection()) {
            beginSnapshot(conn);
            try {
                StorageSnapshot snapshot = new StorageSnapshot(
                        readAllBooks(conn), readAllPages(conn), readRegions(conn), readHoldings(conn),
                        readShelves(conn),
                        readAllReadLogs(conn), readAllAdminLogs(conn), readNextIsbn(conn));
                conn.commit();
                return snapshot;
            } catch (Exception e) {
                rollback(conn, e);
                throw e;
            } finally {
                restoreAutoCommit(conn);
            }
        }
    }

    private void beginSnapshot(Connection conn) throws Exception {
        try {
            conn.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
        } catch (Exception ignored) {
            // SQLite 등 격리수준 변경을 제한하는 드라이버는 기본 직렬화 격리를 사용한다.
        }
        conn.setAutoCommit(false);
    }

    @Override
    public final void importSnapshot(StorageSnapshot snapshot, boolean overwrite) throws Exception {
        checkWrite();
        try (Connection conn = connection()) {
            conn.setAutoCommit(false);
            try {
                if (!overwrite && hasUserData(conn)) {
                    throw new IllegalStateException(
                            "대상 저장소에 데이터가 있습니다. 덮어쓰려면 --force를 사용하세요.");
                }
                clearUserData(conn);
                insertSnapshot(conn, snapshot);
                afterSnapshotImport(conn, snapshot);
                conn.commit();
            } catch (Exception e) {
                rollback(conn, e);
                throw e;
            } finally {
                restoreAutoCommit(conn);
            }
        }
    }

    private boolean hasUserData(Connection conn) throws Exception {
        String[] tables = {"library_book", "library_region", "library_holding", "library_shelf",
                "library_read_log", "library_admin_log"};
        for (String table : tables) {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT 1 FROM " + table + " LIMIT 1")) {
                if (rs.next()) {
                    return true;
                }
            }
        }
        return false;
    }

    private void clearUserData(Connection conn) throws Exception {
        String[] deletes = {"DELETE FROM library_book_page", "DELETE FROM library_shelf",
                "DELETE FROM library_holding",
                "DELETE FROM library_read_log", "DELETE FROM library_admin_log",
                "DELETE FROM library_book", "DELETE FROM library_region"};
        try (Statement st = conn.createStatement()) {
            for (String sql : deletes) {
                st.executeUpdate(sql);
            }
        }
    }

    private void insertSnapshot(Connection conn, StorageSnapshot snapshot) throws Exception {
        insertBooks(conn, snapshot.books());
        insertStoredPages(conn, snapshot.pages());
        for (LibraryRegion region : snapshot.regions()) {
            try (PreparedStatement ps = conn.prepareStatement(regionUpsertSql())) {
                bindRegion(ps, region);
                ps.executeUpdate();
            }
        }
        insertHoldings(conn, snapshot.holdings());
        for (Shelf shelf : snapshot.shelves()) {
            try (PreparedStatement ps = conn.prepareStatement(shelfUpsertSql())) {
                ps.setString(1, shelf.world());
                ps.setInt(2, shelf.x());
                ps.setInt(3, shelf.y());
                ps.setInt(4, shelf.z());
                ps.setString(5, shelf.isbn());
                ps.executeUpdate();
            }
        }
        insertReadLogs(conn, snapshot.readLogs());
        insertAdminLogs(conn, snapshot.adminLogs());
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE library_seq SET next_val=? WHERE name='isbn'")) {
            ps.setLong(1, snapshot.nextIsbn());
            ps.executeUpdate();
        }
    }

    private void insertBooks(Connection conn, List<Book> books) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO library_book(isbn,title,author_uuid,author_name,category,current_version,"
                        + "takeout,status,created_at,updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)")) {
            for (Book b : books) {
                ps.setString(1, b.isbn());
                ps.setString(2, b.title());
                ps.setString(3, b.authorUuid().toString());
                ps.setString(4, b.authorName());
                ps.setString(5, b.category());
                ps.setInt(6, b.currentVersion());
                ps.setString(7, b.takeout().name());
                ps.setString(8, b.status().name());
                ps.setTimestamp(9, Timestamp.from(b.createdAt()));
                ps.setTimestamp(10, Timestamp.from(b.updatedAt()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void insertStoredPages(Connection conn, List<StoredBookPage> pages) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO library_book_page(isbn,version,page_no,content,editor_uuid,edited_at) "
                        + "VALUES (?,?,?,?,?,?)")) {
            for (StoredBookPage p : pages) {
                ps.setString(1, p.isbn());
                ps.setInt(2, p.version());
                ps.setInt(3, p.pageNo());
                ps.setString(4, p.content());
                ps.setString(5, p.editorUuid().toString());
                ps.setTimestamp(6, Timestamp.from(p.editedAt()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void insertHoldings(Connection conn, List<LibraryHolding> holdings) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO library_holding(library_name,isbn,acquired_at) VALUES (?,?,?)")) {
            for (LibraryHolding holding : holdings) {
                ps.setString(1, holding.libraryName());
                ps.setString(2, holding.isbn());
                ps.setTimestamp(3, Timestamp.from(holding.acquiredAt()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void insertReadLogs(Connection conn, List<StoredReadLog> logs) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO library_read_log(id,isbn,reader_uuid,library,read_at) VALUES (?,?,?,?,?)")) {
            for (StoredReadLog log : logs) {
                ps.setLong(1, log.id());
                ps.setString(2, log.isbn());
                ps.setString(3, log.readerUuid().toString());
                ps.setString(4, log.library());
                ps.setTimestamp(5, Timestamp.from(log.readAt()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void insertAdminLogs(Connection conn, List<StoredAdminLog> logs) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO library_admin_log(id,action,isbn,actor,source,detail,acted_at) "
                        + "VALUES (?,?,?,?,?,?,?)")) {
            for (StoredAdminLog log : logs) {
                ps.setLong(1, log.id());
                ps.setString(2, log.action());
                ps.setString(3, log.isbn());
                ps.setString(4, log.actor());
                ps.setString(5, log.source());
                ps.setString(6, log.detail());
                ps.setTimestamp(7, Timestamp.from(log.actedAt()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private List<Book> readAllBooks(Connection conn) throws Exception {
        List<Book> books = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM library_book ORDER BY isbn");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                books.add(mapBook(rs));
            }
        }
        return books;
    }

    private List<StoredBookPage> readAllPages(Connection conn) throws Exception {
        List<StoredBookPage> pages = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM library_book_page ORDER BY isbn,version,page_no");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                pages.add(new StoredBookPage(rs.getString("isbn"), rs.getInt("version"),
                        rs.getInt("page_no"), rs.getString("content"),
                        UUID.fromString(rs.getString("editor_uuid")), instant(rs, "edited_at")));
            }
        }
        return pages;
    }

    private List<LibraryRegion> readRegions(Connection conn) throws Exception {
        List<LibraryRegion> regions = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM library_region ORDER BY name");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                regions.add(new LibraryRegion(rs.getString("name"), rs.getString("world"),
                        rs.getInt("min_x"), rs.getInt("min_y"), rs.getInt("min_z"),
                        rs.getInt("max_x"), rs.getInt("max_y"), rs.getInt("max_z"),
                        rs.getString("region_id"), TakeoutPolicy.parse(rs.getString("default_takeout")),
                        RegionType.parse(rs.getString("type")), rs.getInt("seed_x"),
                        rs.getInt("seed_y"), rs.getInt("seed_z")));
            }
        }
        return regions;
    }

    private List<LibraryHolding> readHoldings(Connection conn) throws Exception {
        List<LibraryHolding> holdings = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM library_holding ORDER BY library_name,isbn");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                holdings.add(new LibraryHolding(rs.getString("library_name"), rs.getString("isbn"),
                        instant(rs, "acquired_at")));
            }
        }
        return holdings;
    }

    private List<Shelf> readShelves(Connection conn) throws Exception {
        List<Shelf> shelves = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM library_shelf ORDER BY world,x,y,z"); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                shelves.add(new Shelf(rs.getString("world"), rs.getInt("x"), rs.getInt("y"),
                        rs.getInt("z"), rs.getString("isbn")));
            }
        }
        return shelves;
    }

    private List<StoredReadLog> readAllReadLogs(Connection conn) throws Exception {
        List<StoredReadLog> logs = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM library_read_log ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                logs.add(new StoredReadLog(rs.getLong("id"), rs.getString("isbn"),
                        UUID.fromString(rs.getString("reader_uuid")), rs.getString("library"),
                        instant(rs, "read_at")));
            }
        }
        return logs;
    }

    private List<StoredAdminLog> readAllAdminLogs(Connection conn) throws Exception {
        List<StoredAdminLog> logs = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM library_admin_log ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                logs.add(new StoredAdminLog(rs.getLong("id"), rs.getString("action"),
                        rs.getString("isbn"), rs.getString("actor"), rs.getString("source"),
                        rs.getString("detail"), instant(rs, "acted_at")));
            }
        }
        return logs;
    }

    private long readNextIsbn(Connection conn) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT next_val FROM library_seq WHERE name='isbn'"); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Math.max(1L, rs.getLong(1)) : 1L;
        }
    }

    private void bindRegion(PreparedStatement ps, LibraryRegion r) throws Exception {
        ps.setString(1, r.name());
        ps.setString(2, r.world());
        ps.setInt(3, r.minX());
        ps.setInt(4, r.minY());
        ps.setInt(5, r.minZ());
        ps.setInt(6, r.maxX());
        ps.setInt(7, r.maxY());
        ps.setInt(8, r.maxZ());
        ps.setString(9, r.regionId());
        ps.setString(10, r.defaultTakeout().name());
        ps.setString(11, r.type().name());
        ps.setInt(12, r.seedX());
        ps.setInt(13, r.seedY());
        ps.setInt(14, r.seedZ());
    }

    private Book mapBook(ResultSet rs) throws Exception {
        return new Book(rs.getString("isbn"), rs.getString("title"),
                UUID.fromString(rs.getString("author_uuid")), rs.getString("author_name"),
                rs.getString("category"), rs.getInt("current_version"),
                TakeoutPolicy.parse(rs.getString("takeout")), BookStatus.parse(rs.getString("status")),
                instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws Exception {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? Instant.EPOCH : timestamp.toInstant();
    }

    private static void rollback(Connection conn, Exception original) {
        try {
            conn.rollback();
        } catch (Exception rollbackError) {
            original.addSuppressed(rollbackError);
        }
    }

    private static void restoreAutoCommit(Connection conn) {
        try {
            conn.setAutoCommit(true);
        } catch (Exception ignored) {
            // 연결 반환/종료 시 풀이 정리한다.
        }
    }
}
