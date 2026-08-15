package com.playcity.library.storage;

import com.playcity.library.book.Book;
import com.playcity.library.book.BookPage;
import com.playcity.library.book.BookStat;
import com.playcity.library.book.BookStatus;
import com.playcity.library.book.TakeoutPolicy;
import com.playcity.library.region.LibraryRegion;
import com.playcity.library.region.Shelf;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 저장소 추상화. 모든 메서드는 블로킹이므로 <b>비동기 스레드에서만</b> 호출한다.
 * 구현체: SQLite, MariaDB, PostgreSQL.
 */
public interface LibraryStorage {

    /** 스키마 생성 등 초기화. */
    void initialize() throws Exception;

    /** 풀/커넥션 종료. */
    void close();

    boolean isReady();

    /** 설정과 사용자 메시지에서 사용하는 저장소 종류. */
    StorageType type();

    /**
     * 마이그레이션 완료 후 재시작 전까지 쓰기를 차단한다. 조회는 계속 허용된다.
     * 구현체는 발행/개정/메타 변경/로그/영역/서가 쓰기에서 이 상태를 검사해야 한다.
     */
    void setWritesAllowed(boolean allowed);

    /** 모든 영속 데이터를 일관된 스냅샷으로 내보낸다. */
    StorageSnapshot exportSnapshot() throws Exception;

    /**
     * 스냅샷을 원자적으로 가져온다. 대상에 사용자 데이터가 있으면 overwrite=false일 때 거부한다.
     */
    void importSnapshot(StorageSnapshot snapshot, boolean overwrite) throws Exception;

    // ── 발행/개정 ────────────────────────────────────────────────

    /**
     * 새 책을 발행한다. ISBN을 원자적으로 채번하고 원본 페이지를 기록한다.
     * @return 발행된 Book (isbn 포함)
     */
    Book publish(String title, UUID authorUuid, String authorName, String category,
                 TakeoutPolicy takeout, List<String> pageContents) throws Exception;

    /**
     * 기존 책에 새 개정판을 추가한다(원본 버전은 보존).
     * @return 갱신된 current_version
     */
    int revise(String isbn, UUID editorUuid, List<String> pageContents) throws Exception;

    // ── 조회 ────────────────────────────────────────────────────

    Optional<Book> findBook(String isbn) throws Exception;

    /** 특정 버전의 페이지 목록(page_no 오름차순). version<=0이면 current_version. */
    List<BookPage> loadPages(String isbn, int version) throws Exception;

    /** 제목/저자/카테고리 부분일치 검색. */
    List<Book> search(String keyword, int limit, int offset) throws Exception;

    List<Book> listByCategory(String category, int limit, int offset) throws Exception;

    /** 전체 발행 도서를 최신순으로 반환. */
    List<Book> listAll(int limit, int offset) throws Exception;

    /** 발행 도서에 실제로 존재하는 카테고리 목록(중복 제거, 정렬). */
    List<String> listCategories() throws Exception;

    // ── 상태/정책 변경 ──────────────────────────────────────────

    void setStatus(String isbn, BookStatus status) throws Exception;

    void setTakeout(String isbn, TakeoutPolicy takeout) throws Exception;

    /**
     * 저자 귀속을 재지정한다(대리 등록/정정용). author_uuid가 정본, author_name은 표시 캐시.
     * 책 정체성(isbn/created_at)은 바꾸지 않는다.
     */
    void setAuthor(String isbn, UUID authorUuid, String authorName) throws Exception;

    // ── 도서관 영역 ─────────────────────────────────────────────

    void saveRegion(LibraryRegion region) throws Exception;

    void deleteRegion(String name) throws Exception;

    List<LibraryRegion> loadRegions() throws Exception;

    // Library holdings (logical collection, independent from physical lecterns)

    void addHolding(String libraryName, String isbn) throws Exception;

    void removeHolding(String libraryName, String isbn) throws Exception;

    List<LibraryHolding> loadHoldings() throws Exception;

    long holdingCount(String libraryName) throws Exception;

    List<Book> listHoldings(String libraryName, String category, int limit, int offset) throws Exception;

    List<String> listHoldingCategories(String libraryName) throws Exception;

    // ── 서가(Lectern 바인딩) ────────────────────────────────────

    void setShelf(String world, int x, int y, int z, String isbn) throws Exception;

    void clearShelf(String world, int x, int y, int z) throws Exception;

    List<Shelf> loadShelves() throws Exception;

    // ── 열람 로그 ───────────────────────────────────────────────

    void logRead(String isbn, UUID readerUuid, String library) throws Exception;

    /** Most recently opened distinct published books for this reader. */
    List<Book> recentBooks(UUID readerUuid, int limit) throws Exception;

    /** 특정 책의 누적 열람 수. */
    long readCount(String isbn) throws Exception;

    /**
     * 인기 도서 랭킹(열람 수 내림차순). days &gt; 0이면 최근 days일로 제한, 아니면 전체 기간.
     * 열람 기록이 있는 발행 도서만 포함한다.
     */
    List<BookStat> topBooks(int limit, int days) throws Exception;

    // ── 감사 로그 (검열/롤백 등, 플러그인·웹 공용) ──────────────

    /**
     * 관리 행위를 감사 로그에 남긴다. 웹 관리 UI도 동일 테이블에 source='WEB'으로 기록.
     * @param action 예: DISABLE, ENABLE, TAKEOUT, ROLLBACK
     * @param isbn   대상 책(없으면 null)
     * @param actor  수행자(플레이어 이름 또는 CONSOLE)
     * @param detail 부가 설명(없으면 null)
     */
    void logAdmin(String action, String isbn, String actor, String detail) throws Exception;
}
