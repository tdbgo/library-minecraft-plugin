package com.playcity.library.storage;

import com.playcity.library.book.Book;
import com.playcity.library.region.LibraryRegion;
import com.playcity.library.region.Shelf;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;

/** 저장소 간 이동에 사용하는 완전한 데이터 스냅샷. 목록은 PK 순서로 정렬되어야 한다. */
public record StorageSnapshot(
        List<Book> books,
        List<StoredBookPage> pages,
        List<LibraryRegion> regions,
        List<LibraryHolding> holdings,
        List<Shelf> shelves,
        List<StoredReadLog> readLogs,
        List<StoredAdminLog> adminLogs,
        long nextIsbn
) {
    public StorageSnapshot {
        books = List.copyOf(books);
        pages = List.copyOf(pages);
        regions = List.copyOf(regions);
        holdings = List.copyOf(holdings);
        shelves = List.copyOf(shelves);
        readLogs = List.copyOf(readLogs);
        adminLogs = List.copyOf(adminLogs);
        nextIsbn = Math.max(1L, nextIsbn);
    }

    public boolean hasUserData() {
        return !books.isEmpty() || !regions.isEmpty() || !holdings.isEmpty() || !shelves.isEmpty()
                || !readLogs.isEmpty() || !adminLogs.isEmpty();
    }

    public String summary() {
        return "books=" + books.size()
                + ", pages=" + pages.size()
                + ", regions=" + regions.size()
                + ", holdings=" + holdings.size()
                + ", shelves=" + shelves.size()
                + ", reads=" + readLogs.size()
                + ", adminLogs=" + adminLogs.size()
                + ", nextIsbn=" + nextIsbn;
    }

    /** DB별 타임스탬프 정밀도 차이를 피하기 위해 초 단위로 정규화한 SHA-256. */
    public String digest() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (Book b : books) {
                add(digest, "B", b.isbn(), b.title(), b.authorUuid(), b.authorName(), b.category(),
                        b.currentVersion(), b.takeout(), b.status(), time(b.createdAt()), time(b.updatedAt()));
            }
            for (StoredBookPage p : pages) {
                add(digest, "P", p.isbn(), p.version(), p.pageNo(), p.content(), p.editorUuid(), time(p.editedAt()));
            }
            for (LibraryRegion r : regions) {
                add(digest, "R", r.name(), r.world(), r.minX(), r.minY(), r.minZ(),
                        r.maxX(), r.maxY(), r.maxZ(), r.regionId(), r.defaultTakeout(), r.type(),
                        r.seedX(), r.seedY(), r.seedZ());
            }
            for (LibraryHolding h : holdings) {
                add(digest, "H", h.libraryName(), h.isbn(), time(h.acquiredAt()));
            }
            for (Shelf s : shelves) {
                add(digest, "S", s.world(), s.x(), s.y(), s.z(), s.isbn());
            }
            for (StoredReadLog l : readLogs) {
                add(digest, "L", l.id(), l.isbn(), l.readerUuid(), l.library(), time(l.readAt()));
            }
            for (StoredAdminLog l : adminLogs) {
                add(digest, "A", l.id(), l.action(), l.isbn(), l.actor(), l.source(), l.detail(), time(l.actedAt()));
            }
            add(digest, "Q", nextIsbn);
            return HexFormat.of().formatHex(digest.digest());
        } catch (Exception e) {
            throw new IllegalStateException("스냅샷 체크섬 계산 실패", e);
        }
    }

    private static long time(Instant value) {
        return value == null ? 0L : value.truncatedTo(ChronoUnit.SECONDS).getEpochSecond();
    }

    private static void add(MessageDigest digest, Object... values) {
        for (Object value : values) {
            String text = value == null ? "<null>" : value.toString();
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            digest.update((byte) (bytes.length >>> 24));
            digest.update((byte) (bytes.length >>> 16));
            digest.update((byte) (bytes.length >>> 8));
            digest.update((byte) bytes.length);
            digest.update(bytes);
        }
    }
}
