package com.playcity.library.storage;

import com.playcity.library.book.Book;
import com.playcity.library.book.BookStatus;
import com.playcity.library.book.Isbn;
import com.playcity.library.book.TakeoutPolicy;
import com.playcity.library.region.LibraryRegion;
import com.playcity.library.region.RegionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SQLiteStorageTest {

    @TempDir
    Path tempDir;

    @Test
    void storesAndMigratesCompleteSnapshot() throws Exception {
        UUID author = UUID.randomUUID();
        Isbn format = new Isbn("LIB-", 6);

        try (StorageHandle source = open("source.db", format);
             StorageHandle target = open("target.db", format)) {
            Book published = source.storage.publish("첫 책", author, "테스터", "소설",
                    TakeoutPolicy.READ_ONLY, List.of("첫 페이지", "둘째 페이지"));
            assertEquals("LIB-000001", published.isbn());

            int version = source.storage.revise(published.isbn(), author, List.of("개정 페이지"));
            assertEquals(2, version);
            source.storage.setStatus(published.isbn(), BookStatus.PUBLISHED);
            source.storage.saveRegion(new LibraryRegion(
                    "중앙도서관", "world", 1, 2, 3, 10, 11, 12,
                    null, TakeoutPolicy.READ_ONLY, RegionType.AABB, 5, 6, 7));
            source.storage.addHolding("중앙도서관", published.isbn());
            source.storage.setShelf("world", 4, 5, 6, published.isbn());
            source.storage.logRead(published.isbn(), UUID.randomUUID(), "중앙도서관");
            source.storage.logAdmin("TAKEOUT", published.isbn(), "CONSOLE", "READ_ONLY");
            assertEquals(1, source.storage.topBooks(10, 1).size());

            StorageSnapshot before = source.storage.exportSnapshot();
            assertEquals(1, before.books().size());
            assertEquals(3, before.pages().size());
            assertEquals(1, before.holdings().size());
            assertEquals(2L, before.nextIsbn());

            target.storage.importSnapshot(before, false);
            StorageSnapshot after = target.storage.exportSnapshot();
            assertEquals(before.summary(), after.summary());
            assertEquals(before.digest(), after.digest());
            assertEquals(List.of("개정 페이지"), target.storage.loadPages("LIB-000001", 0)
                    .stream().map(page -> page.content()).toList());

            assertThrows(IllegalStateException.class,
                    () -> target.storage.importSnapshot(before, false));

            Book next = target.storage.publish("다음 책", author, "테스터", "일반",
                    TakeoutPolicy.ALLOW, List.of("내용"));
            assertEquals("LIB-000002", next.isbn());
            assertTrue(target.storage.findBook(next.isbn()).isPresent());
        }
    }

    @Test
    void oneBookCanBelongToMultipleLibrariesAndRecentReadsAreDistinct() throws Exception {
        Isbn format = new Isbn("LIB-", 6);
        UUID author = UUID.randomUUID();
        UUID reader = UUID.randomUUID();
        try (StorageHandle handle = open("holdings.db", format)) {
            Book first = handle.storage.publish("첫 책", author, "저자", "소설",
                    TakeoutPolicy.ALLOW, List.of("본문"));
            Book second = handle.storage.publish("둘째 책", author, "저자", "기록",
                    TakeoutPolicy.ALLOW, List.of("본문"));
            handle.storage.saveRegion(region("중앙도서관", 0));
            handle.storage.saveRegion(region("분관", 100));

            handle.storage.addHolding("중앙도서관", first.isbn());
            handle.storage.addHolding("분관", first.isbn());
            handle.storage.addHolding("중앙도서관", second.isbn());

            assertEquals(2, handle.storage.holdingCount("중앙도서관"));
            assertEquals(1, handle.storage.holdingCount("분관"));
            assertEquals(List.of(first.isbn()), handle.storage.listHoldings("분관", null, 10, 0)
                    .stream().map(Book::isbn).toList());
            assertEquals(List.of("기록", "소설"), handle.storage.listHoldingCategories("중앙도서관"));
            assertEquals(3, handle.storage.loadHoldings().size());

            handle.storage.logRead(first.isbn(), reader, "중앙도서관");
            handle.storage.logRead(first.isbn(), reader, "분관");
            handle.storage.logRead(second.isbn(), reader, "중앙도서관");
            assertEquals(List.of(second.isbn(), first.isbn()), handle.storage.recentBooks(reader, 5)
                    .stream().map(Book::isbn).toList());

            handle.storage.removeHolding("분관", first.isbn());
            assertEquals(0, handle.storage.holdingCount("분관"));
        }
    }

    @Test
    void writeLockAllowsReadsButRejectsMutations() throws Exception {
        Isbn format = new Isbn("LIB-", 6);
        UUID author = UUID.randomUUID();
        try (StorageHandle handle = open("locked.db", format)) {
            Book book = handle.storage.publish("책", author, "저자", "일반",
                    TakeoutPolicy.ALLOW, List.of("본문"));
            handle.storage.setWritesAllowed(false);

            assertTrue(handle.storage.findBook(book.isbn()).isPresent());
            assertThrows(IllegalStateException.class,
                    () -> handle.storage.revise(book.isbn(), author, List.of("새 본문")));
        }
    }

    private StorageHandle open(String name, Isbn format) throws Exception {
        SQLiteStorage storage = new SQLiteStorage(Logger.getLogger("LibraryTest"),
                new SQLiteSettings(tempDir.resolve(name), 5000), format);
        storage.initialize();
        return new StorageHandle(storage);
    }

    private static LibraryRegion region(String name, int offset) {
        return new LibraryRegion(name, "world", offset, 0, 0, offset + 10, 10, 10,
                null, TakeoutPolicy.READ_ONLY, RegionType.AABB, offset + 1, 1, 1);
    }

    private record StorageHandle(SQLiteStorage storage) implements AutoCloseable {
        @Override
        public void close() {
            storage.close();
        }
    }
}
