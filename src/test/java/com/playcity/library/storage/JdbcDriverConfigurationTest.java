package com.playcity.library.storage;

import com.playcity.library.book.Isbn;
import com.zaxxer.hikari.HikariConfig;
import org.postgresql.ds.PGSimpleDataSource;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcDriverConfigurationTest {

    private static final Logger LOGGER = Logger.getLogger(JdbcDriverConfigurationTest.class.getName());
    private static final Isbn ISBN = new Isbn("LIB-", 6);

    @Test
    void eachStorageUsesItsClassLoaderSafeDriverStrategy() {
        HikariConfig sqlite = new HikariConfig();
        new SQLiteStorage(LOGGER, new SQLiteSettings(Path.of("build", "driver-test.db"), 5000), ISBN)
                .configureDataSource(sqlite);
        assertEquals("org.sqlite.JDBC", sqlite.getDriverClassName());

        HikariConfig mariaDb = new HikariConfig();
        new MariaDbStorage(LOGGER,
                new MariaDbSettings("localhost", 3306, "library", "library", "secret",
                        2, 5000, false), ISBN)
                .configureDataSource(mariaDb);
        assertEquals("org.mariadb.jdbc.Driver", mariaDb.getDriverClassName());

        HikariConfig postgres = new HikariConfig();
        new PostgresStorage(LOGGER,
                new PostgresSettings("db.internal", 5544, "library", "library_user", "secret",
                        2, 5000, true), ISBN)
                .configureDataSource(postgres);
        PGSimpleDataSource dataSource = assertInstanceOf(PGSimpleDataSource.class, postgres.getDataSource());
        assertNull(postgres.getJdbcUrl());
        assertNull(postgres.getDriverClassName());
        assertNull(postgres.getUsername());
        assertArrayEquals(new String[]{"db.internal"}, dataSource.getServerNames());
        assertArrayEquals(new int[]{5544}, dataSource.getPortNumbers());
        assertEquals("library", dataSource.getDatabaseName());
        assertEquals("library_user", dataSource.getUser());
        assertEquals("secret", dataSource.getPassword());
        assertEquals("require", dataSource.getSslMode());

        HikariConfig postgresWithoutSsl = new HikariConfig();
        new PostgresStorage(LOGGER,
                new PostgresSettings("localhost", 5432, "library", "library", "secret",
                        1, 5000, false), ISBN)
                .configureDataSource(postgresWithoutSsl);
        PGSimpleDataSource plainDataSource = assertInstanceOf(
                PGSimpleDataSource.class, postgresWithoutSsl.getDataSource());
        assertEquals("disable", plainDataSource.getSslMode());
    }

    @Test
    void postgresStorageInitializesAndClosesTheHikariPoolWithDirectDataSource() throws Exception {
        RecordingDataSource fixture = new RecordingDataSource(false);
        PostgresStorage storage = postgresStorage(fixture);

        storage.initialize();

        assertTrue(storage.isReady());
        assertTrue(fixture.opened() > 0);
        storage.close();
        assertFalse(storage.isReady());
        assertEquals(fixture.opened(), fixture.closed());

        storage.close();
        assertEquals(fixture.opened(), fixture.closed());
    }

    @Test
    void postgresInitializationFailureClosesTheStartedHikariPool() {
        RecordingDataSource fixture = new RecordingDataSource(true);
        PostgresStorage storage = postgresStorage(fixture);

        assertThrows(SQLException.class, storage::initialize);

        assertFalse(storage.isReady());
        assertTrue(fixture.opened() > 0);
        assertEquals(fixture.opened(), fixture.closed());
    }

    private static PostgresStorage postgresStorage(RecordingDataSource fixture) {
        PostgresSettings settings = new PostgresSettings(
                "unused", 5432, "library", "library", "secret", 1, 1000, false);
        return new PostgresStorage(LOGGER, settings, ISBN, ignored -> fixture);
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == char.class) {
            return '\0';
        }
        if (type == byte.class) {
            return (byte) 0;
        }
        if (type == short.class) {
            return (short) 0;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == float.class) {
            return 0F;
        }
        return 0D;
    }

    private static final class RecordingDataSource implements DataSource {
        private final boolean failStatements;
        private final AtomicInteger opened = new AtomicInteger();
        private final AtomicInteger closed = new AtomicInteger();

        private RecordingDataSource(boolean failStatements) {
            this.failStatements = failStatements;
        }

        private int opened() {
            return opened.get();
        }

        private int closed() {
            return closed.get();
        }

        @Override
        public Connection getConnection() {
            opened.incrementAndGet();
            AtomicBoolean connectionClosed = new AtomicBoolean();
            final Connection[] holder = new Connection[1];
            Connection connection = (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "createStatement" -> statement(holder[0], Statement.class);
                        case "prepareStatement" -> statement(holder[0], PreparedStatement.class);
                        case "close" -> {
                            if (connectionClosed.compareAndSet(false, true)) {
                                closed.incrementAndGet();
                            }
                            yield null;
                        }
                        case "isClosed" -> connectionClosed.get();
                        case "isValid" -> !connectionClosed.get();
                        case "getAutoCommit" -> true;
                        case "getTransactionIsolation" -> Connection.TRANSACTION_READ_COMMITTED;
                        case "getNetworkTimeout" -> 0;
                        case "isReadOnly" -> false;
                        case "unwrap" -> {
                            Class<?> requested = (Class<?>) args[0];
                            if (requested.isInstance(proxy)) {
                                yield proxy;
                            }
                            throw new SQLException("Not a wrapper for " + requested.getName());
                        }
                        case "isWrapperFor" -> ((Class<?>) args[0]).isInstance(proxy);
                        case "toString" -> "RecordingPostgresConnection";
                        default -> defaultValue(method.getReturnType());
                    });
            holder[0] = connection;
            return connection;
        }

        private Object statement(Connection connection, Class<?> statementType) {
            return Proxy.newProxyInstance(statementType.getClassLoader(), new Class<?>[]{statementType},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "execute", "executeUpdate" -> {
                            if (failStatements) {
                                throw new SQLException("deliberate PostgreSQL fixture failure");
                            }
                            yield method.getReturnType() == boolean.class ? false : 1;
                        }
                        case "getConnection" -> connection;
                        case "isClosed" -> false;
                        case "getUpdateCount" -> -1;
                        case "unwrap" -> {
                            Class<?> requested = (Class<?>) args[0];
                            if (requested.isInstance(proxy)) {
                                yield proxy;
                            }
                            throw new SQLException("Not a wrapper for " + requested.getName());
                        }
                        case "isWrapperFor" -> ((Class<?>) args[0]).isInstance(proxy);
                        case "toString" -> "RecordingPostgresStatement";
                        default -> defaultValue(method.getReturnType());
                    });
        }

        @Override
        public Connection getConnection(String username, String password) {
            return getConnection();
        }

        @Override
        public PrintWriter getLogWriter() {
            return null;
        }

        @Override
        public void setLogWriter(PrintWriter out) {
        }

        @Override
        public void setLoginTimeout(int seconds) {
        }

        @Override
        public int getLoginTimeout() {
            return 0;
        }

        @Override
        public Logger getParentLogger() {
            return LOGGER;
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            if (iface.isInstance(this)) {
                return iface.cast(this);
            }
            throw new SQLException("Not a wrapper for " + iface.getName());
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return iface.isInstance(this);
        }
    }
}
