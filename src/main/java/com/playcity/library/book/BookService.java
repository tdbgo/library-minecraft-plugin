package com.playcity.library.book;

import com.playcity.library.storage.LibraryStorage;
import com.playcity.library.storage.LibraryHolding;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * 발행/재발급/개정/검색을 오케스트레이션한다. 저장소 접근은 비동기 스레드에서 수행하고,
 * 결과 콜백은 메인 스레드로 되돌려 준다.
 */
public final class BookService {

    private final Plugin plugin;
    private final LibraryStorage storage;
    private final BookItemFactory items;

    public BookService(Plugin plugin, LibraryStorage storage, BookItemFactory items) {
        this.plugin = plugin;
        this.storage = storage;
        this.items = items;
    }

    public BookItemFactory items() {
        return items;
    }

    // ── 발행 ────────────────────────────────────────────────────

    /** 손에 든 책을 발행하고, 성공 시 발급된 Book을 메인 스레드 콜백으로 전달. */
    public void publishAsync(String title, UUID authorUuid, String authorName, String category,
                             TakeoutPolicy takeout, List<String> pages,
                             Consumer<Book> onSuccess, Consumer<Exception> onError) {
        runAsync(() -> storage.publish(title, authorUuid, authorName, category, takeout, pages),
                onSuccess, onError);
    }

    // ── 재발급 ──────────────────────────────────────────────────

    /**
     * ISBN으로 원본을 DB에서 읽어 written_book 아이템을 만들어 콜백으로 전달.
     * 책이 없거나 비활성화면 onSuccess에 null이 아닌 Optional.empty로 구분한다.
     */
    public void reissueAsync(String isbn, Consumer<Optional<ItemStack>> onSuccess,
                             Consumer<Exception> onError) {
        runAsync(() -> {
            Optional<Book> book = storage.findBook(isbn);
            if (book.isEmpty() || book.get().status() != BookStatus.PUBLISHED) {
                return Optional.<ReissueSource>empty();
            }
            List<BookPage> pages = storage.loadPages(isbn, book.get().currentVersion());
            return Optional.of(new ReissueSource(book.get(), pages));
        }, source -> {
            if (source.isEmpty()) {
                return Optional.empty();
            }
            ReissueSource resolved = source.orElseThrow();
            // ItemStack/BookMeta 조작은 Paper 메인 스레드에서만 수행한다.
            return Optional.of(items.createWrittenBook(resolved.book(), resolved.pages()));
        }, onSuccess, onError);
    }

    // ── 개정 ────────────────────────────────────────────────────

    public void reviseAsync(String isbn, UUID editorUuid, List<String> pages,
                            Consumer<Integer> onSuccess, Consumer<Exception> onError) {
        runAsync(() -> storage.revise(isbn, editorUuid, pages), onSuccess, onError);
    }

    // ── 조회/검색 ───────────────────────────────────────────────

    public void findBookAsync(String isbn, Consumer<Optional<Book>> onSuccess,
                              Consumer<Exception> onError) {
        runAsync(() -> storage.findBook(isbn), onSuccess, onError);
    }

    /** 책 메타 + 누적 열람 수를 한 번의 비동기 작업으로 조회(/lib info). */
    public void infoAsync(String isbn, Consumer<Optional<BookInfo>> onSuccess,
                          Consumer<Exception> onError) {
        runAsync(() -> {
            Optional<Book> book = storage.findBook(isbn);
            if (book.isEmpty()) {
                return Optional.<BookInfo>empty();
            }
            long reads = storage.readCount(isbn);
            return Optional.of(new BookInfo(book.get(), reads));
        }, onSuccess, onError);
    }

    /** 인기 도서 랭킹. days &gt; 0이면 최근 days일, 아니면 전체 기간. */
    public void topBooksAsync(int limit, int days, Consumer<List<BookStat>> onSuccess,
                              Consumer<Exception> onError) {
        runAsync(() -> storage.topBooks(limit, days), onSuccess, onError);
    }

    public void searchAsync(String keyword, int limit, int offset,
                            Consumer<List<Book>> onSuccess, Consumer<Exception> onError) {
        runAsync(() -> storage.search(keyword, limit, offset), onSuccess, onError);
    }

    /**
     * GUI 브라우저용 한 페이지 조회. 카테고리 목록 + 책 목록 + 다음 페이지 여부를 한 번의
     * 비동기 작업에서 모두 읽는다. {@code pageSize + 1}개를 요청해 초과분으로 hasNext를 판정.
     */
    public void browseAsync(String category, int page, int pageSize,
                            Consumer<BrowseResult> onSuccess, Consumer<Exception> onError) {
        browseAsync(null, category, page, pageSize, onSuccess, onError);
    }

    /** Browse either the global catalog or one library's logical holdings. */
    public void browseAsync(String libraryName, String category, int page, int pageSize,
                            Consumer<BrowseResult> onSuccess, Consumer<Exception> onError) {
        runAsync(() -> {
            boolean scoped = libraryName != null && !libraryName.isBlank();
            List<String> categories = scoped
                    ? storage.listHoldingCategories(libraryName)
                    : storage.listCategories();
            int offset = Math.max(0, page) * pageSize;
            List<Book> fetched = scoped
                    ? storage.listHoldings(libraryName, category, pageSize + 1, offset)
                    : (category == null || category.isBlank()
                        ? storage.listAll(pageSize + 1, offset)
                        : storage.listByCategory(category, pageSize + 1, offset));
            boolean hasNext = fetched.size() > pageSize;
            List<Book> books = hasNext ? List.copyOf(fetched.subList(0, pageSize)) : List.copyOf(fetched);
            return new BrowseResult(libraryName, category, page, books, categories, hasNext);
        }, onSuccess, onError);
    }

    public void holdingCountAsync(String libraryName, Consumer<Long> onSuccess,
                                  Consumer<Exception> onError) {
        runAsync(() -> storage.holdingCount(libraryName), onSuccess, onError);
    }

    public void addHoldingAsync(String libraryName, String isbn, Runnable onSuccess,
                                Consumer<Exception> onError) {
        runAsync(() -> {
            storage.addHolding(libraryName, isbn);
            return null;
        }, ignored -> onSuccess.run(), onError);
    }

    public void removeHoldingAsync(String libraryName, String isbn, Runnable onSuccess,
                                   Consumer<Exception> onError) {
        runAsync(() -> {
            storage.removeHolding(libraryName, isbn);
            return null;
        }, ignored -> onSuccess.run(), onError);
    }

    public void holdingsAsync(Consumer<List<LibraryHolding>> onSuccess,
                              Consumer<Exception> onError) {
        runAsync(storage::loadHoldings, onSuccess, onError);
    }

    public void recentBooksAsync(UUID reader, int limit, Consumer<List<Book>> onSuccess,
                                 Consumer<Exception> onError) {
        runAsync(() -> storage.recentBooks(reader, limit), onSuccess, onError);
    }

    // ── 상태/정책 ───────────────────────────────────────────────

    public void setStatusAsync(String isbn, BookStatus status, Runnable onSuccess,
                               Consumer<Exception> onError) {
        runAsync(() -> {
            storage.setStatus(isbn, status);
            return null;
        }, ignored -> onSuccess.run(), onError);
    }

    public void setTakeoutAsync(String isbn, TakeoutPolicy takeout, Runnable onSuccess,
                                Consumer<Exception> onError) {
        runAsync(() -> {
            storage.setTakeout(isbn, takeout);
            return null;
        }, ignored -> onSuccess.run(), onError);
    }

    public void setAuthorAsync(String isbn, UUID authorUuid, String authorName, Runnable onSuccess,
                               Consumer<Exception> onError) {
        runAsync(() -> {
            storage.setAuthor(isbn, authorUuid, authorName);
            return null;
        }, ignored -> onSuccess.run(), onError);
    }

    // ── 열람 로그 ───────────────────────────────────────────────

    /** 열람 기록. 실패해도 사용자 경험에 영향 없으므로 로그만 남긴다. */
    public void logReadAsync(String isbn, UUID reader, String library) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                storage.logRead(isbn, reader, library);
            } catch (Exception e) {
                plugin.getLogger().log(Level.FINE, "열람 로그 기록 실패: " + isbn, e);
            }
        });
    }

    // ── 공통 비동기 헬퍼 ────────────────────────────────────────

    private <T> void runAsync(SupplierEx<T> work, Consumer<T> onSuccess, Consumer<Exception> onError) {
        runAsync(work, value -> value, onSuccess, onError);
    }

    private <T, R> void runAsync(SupplierEx<T> work, FunctionEx<T, R> mainThreadTransform,
                                 Consumer<R> onSuccess, Consumer<Exception> onError) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                T result = work.get();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    try {
                        onSuccess.accept(mainThreadTransform.apply(result));
                    } catch (Exception e) {
                        handleError(onError, e);
                    }
                });
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin, () -> handleError(onError, e));
            }
        });
    }

    private void handleError(Consumer<Exception> onError, Exception error) {
        if (onError != null) {
            onError.accept(error);
        } else {
            plugin.getLogger().log(Level.WARNING, "비동기 작업 실패", error);
        }
    }

    @FunctionalInterface
    private interface SupplierEx<T> {
        T get() throws Exception;
    }

    @FunctionalInterface
    private interface FunctionEx<T, R> {
        R apply(T value) throws Exception;
    }

    private record ReissueSource(Book book, List<BookPage> pages) {
        private ReissueSource {
            pages = List.copyOf(pages);
        }
    }
}
