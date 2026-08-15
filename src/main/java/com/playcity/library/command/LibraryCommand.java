package com.playcity.library.command;

import com.playcity.library.LibraryPlugin;
import com.playcity.library.book.Book;
import com.playcity.library.book.BookInfo;
import com.playcity.library.book.BookOpener;
import com.playcity.library.book.BookService;
import com.playcity.library.book.BookStat;
import com.playcity.library.book.BookStatus;
import com.playcity.library.book.TakeoutPolicy;
import com.playcity.library.region.LibraryRegion;
import com.playcity.library.region.RegionType;
import com.playcity.library.storage.StorageType;
import com.playcity.library.storage.LibraryHolding;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** /library (/lib) 명령어 라우팅 및 탭 완성. */
public final class LibraryCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUB = List.of(
            "publish", "reissue", "revise", "info", "search", "browse", "recent", "continue", "top",
            "takeout", "author", "region", "holding", "place", "shelf", "disable", "enable",
            "storage", "reload");
    private static final Set<String> READ_ONLY_DURING_MIGRATION = Set.of(
            "reissue", "info", "search", "browse", "recent", "continue", "top", "storage");

    private final LibraryPlugin plugin;

    public LibraryCommand(LibraryPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            msg(sender, "&e/lib <publish|reissue|revise|info|search|top|browse|recent|continue|takeout|author|region|holding|place|disable|enable|storage|reload>");
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (plugin.isStorageMigrationLocked() && !READ_ONLY_DURING_MIGRATION.contains(sub)) {
            msg(sender, "&c저장소 마이그레이션 후 재시작 대기 중입니다. 쓰기 명령을 사용할 수 없습니다.");
            return true;
        }
        switch (sub) {
            case "publish" -> handlePublish(sender, args);
            case "reissue" -> handleReissue(sender, args);
            case "revise" -> handleRevise(sender, args);
            case "info" -> handleInfo(sender, args);
            case "search" -> handleSearch(sender, args);
            case "top" -> handleTop(sender, args);
            case "browse" -> handleBrowse(sender);
            case "recent" -> handleRecent(sender);
            case "continue" -> handleContinue(sender);
            case "takeout" -> handleTakeout(sender, args);
            case "author" -> handleAuthor(sender, args);
            case "region" -> handleRegion(sender, args);
            case "holding" -> handleHolding(sender, args);
            case "place", "shelf" -> handleShelf(sender, args);
            case "disable" -> handleStatus(sender, args, BookStatus.DISABLED);
            case "enable" -> handleStatus(sender, args, BookStatus.PUBLISHED);
            case "storage" -> handleStorage(sender, args);
            case "reload" -> handleReload(sender);
            default -> msg(sender, "&c알 수 없는 하위 명령어: " + sub);
        }
        return true;
    }

    // ── publish ─────────────────────────────────────────────────

    private void handlePublish(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            msg(sender, "&c플레이어만 사용할 수 있습니다.");
            return;
        }
        if (!player.hasPermission("library.publish")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        if (args.length < 2) {
            msg(sender, "&e사용법: /lib publish <제목> [카테고리]");
            return;
        }
        ItemStack inHand = player.getInventory().getItemInMainHand();
        if (!(inHand.getItemMeta() instanceof BookMeta)) {
            msg(sender, "&c손에 '책과 깃펜' 또는 책을 들고 있어야 합니다.");
            return;
        }
        String title = args[1];
        if (title.length() > plugin.settings().maxTitleLength()) {
            msg(sender, "&c제목이 너무 깁니다. (최대 " + plugin.settings().maxTitleLength() + "자)");
            return;
        }
        String category = args.length >= 3 ? args[2] : plugin.settings().defaultCategory();
        List<String> pages = plugin.bookService().items().extractPages(inHand);
        if (pages.isEmpty()) {
            msg(sender, "&c빈 책은 발행할 수 없습니다.");
            return;
        }
        TakeoutPolicy takeout = plugin.settings().defaultTakeout();

        msg(sender, "&7발행 중...");
        plugin.bookService().publishAsync(title, player.getUniqueId(), player.getName(),
                category, takeout, pages,
                book -> msg(sender, "&a발행 완료! ISBN: &f" + book.isbn()
                        + " &7(재발급: /lib reissue " + book.isbn() + ")"),
                err -> msg(sender, "&c발행 실패: " + err.getMessage()));
    }

    // ── reissue ─────────────────────────────────────────────────

    private void handleReissue(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            msg(sender, "&c플레이어만 사용할 수 있습니다.");
            return;
        }
        if (args.length < 2) {
            msg(sender, "&e사용법: /lib reissue <ISBN>");
            return;
        }
        String isbn = args[1];
        plugin.bookService().reissueAsync(isbn, opt -> {
            if (opt.isEmpty()) {
                msg(sender, "&c해당 ISBN의 책을 찾을 수 없거나 비활성화되었습니다: " + isbn);
                return;
            }
            ItemStack book = opt.get();
            player.getInventory().addItem(book);
            plugin.bookService().logReadAsync(isbn, player.getUniqueId(), null);
            msg(sender, "&a재발급 완료: &f" + isbn);
        }, err -> msg(sender, "&c재발급 실패: " + err.getMessage()));
    }

    // ── revise ──────────────────────────────────────────────────

    private void handleRevise(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            msg(sender, "&c플레이어만 사용할 수 있습니다.");
            return;
        }
        if (!player.hasPermission("library.publish")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        if (args.length < 2) {
            msg(sender, "&e사용법: /lib revise <ISBN>  (손에 개정 원고를 들고)");
            return;
        }
        String isbn = args[1];
        ItemStack inHand = player.getInventory().getItemInMainHand();
        if (!(inHand.getItemMeta() instanceof BookMeta)) {
            msg(sender, "&c손에 개정할 책을 들고 있어야 합니다.");
            return;
        }
        List<String> pages = plugin.bookService().items().extractPages(inHand);

        // 저자 본인 또는 admin만 개정 가능 — 먼저 소유권 확인
        plugin.bookService().findBookAsync(isbn, opt -> {
            if (opt.isEmpty()) {
                msg(sender, "&c존재하지 않는 ISBN: " + isbn);
                return;
            }
            Book book = opt.get();
            boolean owner = book.authorUuid().equals(player.getUniqueId());
            if (!owner && !player.hasPermission("library.admin")) {
                msg(sender, "&c본인이 발행한 책만 개정할 수 있습니다.");
                return;
            }
            plugin.bookService().reviseAsync(isbn, player.getUniqueId(), pages,
                    ver -> msg(sender, "&a개정 완료! 새 버전: v" + ver),
                    err -> msg(sender, "&c개정 실패: " + err.getMessage()));
        }, err -> msg(sender, "&c조회 실패: " + err.getMessage()));
    }

    // ── info ────────────────────────────────────────────────────

    private void handleInfo(CommandSender sender, String[] args) {
        if (args.length < 2) {
            msg(sender, "&e사용법: /lib info <ISBN>");
            return;
        }
        String isbn = args[1];
        plugin.bookService().infoAsync(isbn, opt -> {
            if (opt.isEmpty()) {
                msg(sender, "&c존재하지 않는 ISBN: " + isbn);
                return;
            }
            BookInfo info = opt.get();
            Book b = info.book();
            msg(sender, "&6═ " + b.isbn() + " ═");
            msg(sender, "&7제목: &f" + b.title());
            msg(sender, "&7저자: &f" + b.authorName());
            msg(sender, "&7카테고리: &f" + b.category());
            msg(sender, "&7버전: &fv" + b.currentVersion());
            msg(sender, "&7반출: &f" + b.takeout() + "  &7상태: &f" + b.status());
            msg(sender, "&7열람 수: &f" + info.reads());
        }, err -> msg(sender, "&c조회 실패: " + err.getMessage()));
    }

    // ── top (인기 도서 랭킹) ────────────────────────────────────

    private void handleTop(CommandSender sender, String[] args) {
        if (!sender.hasPermission("library.read")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        int days = 0; // 0 = 전체 기간
        if (args.length >= 2) {
            try {
                days = Math.max(0, Integer.parseInt(args[1]));
            } catch (NumberFormatException e) {
                msg(sender, "&e사용법: /lib top [기간(일)]   예: /lib top 7");
                return;
            }
        }
        int period = days;
        plugin.bookService().topBooksAsync(10, days, books -> {
            if (books.isEmpty()) {
                msg(sender, "&7열람 기록이 없습니다.");
                return;
            }
            String scope = period > 0 ? ("최근 " + period + "일") : "전체 기간";
            msg(sender, "&6📊 인기 도서 (" + scope + "):");
            int rank = 1;
            for (BookStat s : books) {
                msg(sender, "&e" + rank + ". &f" + s.title() + " &7by " + s.authorName()
                        + " &8- &b" + s.reads() + "회 &7(" + s.isbn() + ")");
                rank++;
            }
        }, err -> msg(sender, "&c랭킹 조회 실패: " + err.getMessage()));
    }

    // ── search ──────────────────────────────────────────────────

    private void handleSearch(CommandSender sender, String[] args) {
        if (args.length < 2) {
            msg(sender, "&e사용법: /lib search <키워드>");
            return;
        }
        String keyword = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        plugin.bookService().searchAsync(keyword, 10, 0, books -> {
            if (books.isEmpty()) {
                msg(sender, "&7검색 결과가 없습니다: " + keyword);
                return;
            }
            msg(sender, "&6검색 결과 (" + books.size() + "):");
            for (Book b : books) {
                msg(sender, "&f" + b.isbn() + " &7- &f" + b.title() + " &7by " + b.authorName());
            }
        }, err -> msg(sender, "&c검색 실패: " + err.getMessage()));
    }

    // ── browse ──────────────────────────────────────────────────

    private void handleBrowse(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg(sender, "&c플레이어만 사용할 수 있습니다.");
            return;
        }
        if (!player.hasPermission("library.read")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        String libraryName = plugin.regionService().regionAt(player.getLocation())
                .map(LibraryRegion::name).orElse(null);
        plugin.browseGui().open(player, libraryName, null, 0);
    }

    // ── recent / continue ───────────────────────────────────────

    private void handleRecent(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg(sender, "&c플레이어만 사용할 수 있습니다.");
            return;
        }
        if (!player.hasPermission("library.read")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        plugin.bookService().recentBooksAsync(player.getUniqueId(), 5, books -> {
            if (books.isEmpty()) {
                msg(sender, "&7최근 열람한 책이 없습니다.");
                return;
            }
            msg(sender, "&6최근 열람한 책:");
            int index = 1;
            for (Book book : books) {
                msg(sender, "&e" + index++ + ". &f" + book.title() + " &7- " + book.isbn());
            }
            msg(sender, "&7마지막 책 다시 열기: &f/lib continue");
        }, err -> msg(sender, "&c최근 열람 조회 실패: " + err.getMessage()));
    }

    private void handleContinue(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg(sender, "&c플레이어만 사용할 수 있습니다.");
            return;
        }
        if (!player.hasPermission("library.read")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        plugin.bookService().recentBooksAsync(player.getUniqueId(), 1, books -> {
            if (books.isEmpty()) {
                msg(sender, "&7최근 열람한 책이 없습니다.");
                return;
            }
            Book book = books.getFirst();
            plugin.bookService().reissueAsync(book.isbn(), opt -> {
                if (!BookOpener.open(player, opt)) {
                    msg(sender, "&c책을 열 수 없습니다: " + book.isbn());
                    return;
                }
                String libraryName = plugin.regionService().regionAt(player.getLocation())
                        .map(LibraryRegion::name).orElse(null);
                plugin.bookService().logReadAsync(book.isbn(), player.getUniqueId(), libraryName);
                msg(sender, "&a마지막으로 읽은 책을 다시 열었습니다: &f" + book.title());
            }, err -> msg(sender, "&c이어보기 실패: " + err.getMessage()));
        }, err -> msg(sender, "&c이어보기 조회 실패: " + err.getMessage()));
    }

    // ── takeout ─────────────────────────────────────────────────

    private void handleTakeout(CommandSender sender, String[] args) {
        if (args.length < 3) {
            msg(sender, "&e사용법: /lib takeout <ISBN> <allow|readonly>");
            return;
        }
        String isbn = args[1];
        TakeoutPolicy policy = TakeoutPolicy.parse(args[2]);
        plugin.bookService().findBookAsync(isbn, opt -> {
            if (opt.isEmpty()) {
                msg(sender, "&c존재하지 않는 ISBN: " + isbn);
                return;
            }
            Book b = opt.get();
            boolean owner = sender instanceof Player p && b.authorUuid().equals(p.getUniqueId());
            if (!owner && !sender.hasPermission("library.admin")) {
                msg(sender, "&c본인 책 또는 관리자만 변경할 수 있습니다.");
                return;
            }
            plugin.bookService().setTakeoutAsync(isbn, policy,
                    () -> {
                        plugin.logAdmin("TAKEOUT", isbn, sender.getName(), policy.name());
                        msg(sender, "&a반출 정책 변경: " + isbn + " -> " + policy);
                    },
                    err -> msg(sender, "&c변경 실패: " + err.getMessage()));
        }, err -> msg(sender, "&c조회 실패: " + err.getMessage()));
    }

    // ── author (저자 재지정 / 대리 등록 정정) ───────────────────

    private void handleAuthor(CommandSender sender, String[] args) {
        if (!sender.hasPermission("library.admin")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        if (args.length < 3) {
            msg(sender, "&e사용법: /lib author <ISBN> <플레이어|UUID> [표시이름]");
            msg(sender, "&7  온라인 플레이어는 이름으로, 오프라인은 UUID로 지정하세요.");
            return;
        }
        String isbn = args[1];
        String who = args[2];
        String overrideName = args.length >= 4 ? args[3] : null;

        UUID uuid;
        String name;
        Player online = Bukkit.getPlayerExact(who);
        if (online != null) {
            uuid = online.getUniqueId();
            name = overrideName != null ? overrideName : online.getName();
        } else {
            UUID parsed = tryUuid(who);
            if (parsed != null) {
                uuid = parsed;
                name = overrideName != null ? overrideName : nameOf(parsed);
            } else {
                OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(who);
                if (cached == null) {
                    msg(sender, "&c'" + who + "'를 찾을 수 없습니다. 온라인 이름 또는 UUID로 지정하세요.");
                    return;
                }
                uuid = cached.getUniqueId();
                name = overrideName != null ? overrideName
                        : (cached.getName() != null ? cached.getName() : who);
            }
        }

        final UUID authorUuid = uuid;
        final String authorName = name;
        plugin.bookService().findBookAsync(isbn, opt -> {
            if (opt.isEmpty()) {
                msg(sender, "&c존재하지 않는 ISBN: " + isbn);
                return;
            }
            plugin.bookService().setAuthorAsync(isbn, authorUuid, authorName,
                    () -> {
                        plugin.logAdmin("SET_AUTHOR", isbn, sender.getName(),
                                authorName + " / " + authorUuid);
                        msg(sender, "&a저자 변경: " + isbn + " -> " + authorName + " &7(" + authorUuid + ")");
                    },
                    err -> msg(sender, "&c변경 실패: " + err.getMessage()));
        }, err -> msg(sender, "&c조회 실패: " + err.getMessage()));
    }

    private static UUID tryUuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String nameOf(UUID uuid) {
        OfflinePlayer off = Bukkit.getOfflinePlayer(uuid);
        return off.getName() != null ? off.getName() : uuid.toString();
    }

    // ── region ──────────────────────────────────────────────────

    private void handleRegion(CommandSender sender, String[] args) {
        if (!sender.hasPermission("library.admin")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        if (args.length < 2) {
            msg(sender, "&e사용법: /lib region <define|rescan|list|remove> ...");
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "list" -> {
                List<LibraryRegion> regions = plugin.regionService().all();
                if (regions.isEmpty()) {
                    msg(sender, "&7등록된 도서관이 없습니다.");
                    return;
                }
                msg(sender, "&6도서관 목록:");
                for (LibraryRegion r : regions) {
                    msg(sender, "&f" + r.name() + " &7@ " + r.world());
                }
            }
            case "remove" -> {
                if (args.length < 3) {
                    msg(sender, "&e사용법: /lib region remove <이름>");
                    return;
                }
                plugin.removeRegion(args[2], sender);
            }
            case "rescan" -> {
                if (!(sender instanceof Player player)) {
                    msg(sender, "&c플레이어만 사용할 수 있습니다.");
                    return;
                }
                if (args.length < 3) {
                    msg(sender, "&e사용법: /lib region rescan <이름>  (건물 안에 서서)");
                    return;
                }
                plugin.rescanBuilding(player, args[2]);
            }
            case "define" -> {
                if (!(sender instanceof Player player)) {
                    msg(sender, "&c플레이어만 사용할 수 있습니다.");
                    return;
                }
                if (args.length < 3) {
                    msg(sender, "&e사용법: /lib region define <이름> [building|box]");
                    msg(sender, "&7  building(기본): 기준 공간과 문 뒤 내부 공간을 재귀 인식");
                    msg(sender, "&7  box: 현재 위치 기준 ±16 블록 직육면체");
                    return;
                }
                String name = args[2];
                String mode = args.length >= 4 ? args[3].toLowerCase(Locale.ROOT) : "building";
                if (mode.equals("box")) {
                    Location loc = player.getLocation();
                    int r = 16;
                    LibraryRegion region = new LibraryRegion(
                            name, loc.getWorld().getName(),
                            loc.getBlockX() - r, loc.getBlockY() - 8, loc.getBlockZ() - r,
                            loc.getBlockX() + r, loc.getBlockY() + 8, loc.getBlockZ() + r,
                            null, plugin.settings().defaultTakeout(),
                            RegionType.AABB, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
                    plugin.saveRegion(region, sender);
                } else {
                    // 문 경계 공간 계층 판독(메인 스레드 블록 접근)
                    plugin.defineBuilding(player, name);
                }
            }
            default -> msg(sender, "&c알 수 없는 region 하위 명령어: " + action);
        }
    }

    // ── holding (logical library collection) ───────────────────

    private void handleHolding(CommandSender sender, String[] args) {
        if (!sender.hasPermission("library.admin")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        if (args.length < 2) {
            showHoldingUsage(sender);
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("list")) {
            String libraryName = resolveLibraryName(sender, args.length >= 3 ? args[2] : null);
            if (libraryName == null) {
                return;
            }
            plugin.bookService().holdingsAsync(holdings -> {
                List<LibraryHolding> selected = holdings.stream()
                        .filter(h -> h.libraryName().equalsIgnoreCase(libraryName))
                        .toList();
                msg(sender, "&6" + libraryName + " 소장 목록 (&f" + selected.size() + "권&6):");
                if (selected.isEmpty()) {
                    msg(sender, "&7등록된 소장 도서가 없습니다.");
                } else {
                    msg(sender, "&f" + String.join(", ", selected.stream()
                            .map(LibraryHolding::isbn).toList()));
                }
            }, err -> msg(sender, "&c소장 목록 조회 실패: " + err.getMessage()));
            return;
        }
        if (!action.equals("add") && !action.equals("remove")) {
            showHoldingUsage(sender);
            return;
        }
        if (args.length < 3) {
            showHoldingUsage(sender);
            return;
        }
        String isbn = args[2];
        String libraryName = resolveLibraryName(sender, args.length >= 4 ? args[3] : null);
        if (libraryName == null) {
            return;
        }
        if (action.equals("remove")) {
            plugin.bookService().removeHoldingAsync(libraryName, isbn, () -> {
                plugin.logAdmin("HOLDING_REMOVE", isbn, sender.getName(), libraryName);
                msg(sender, "&a소장 해제: &f" + libraryName + " · " + isbn);
            }, err -> msg(sender, "&c소장 해제 실패: " + err.getMessage()));
            return;
        }
        plugin.bookService().findBookAsync(isbn, opt -> {
            if (opt.isEmpty()) {
                msg(sender, "&c존재하지 않는 ISBN: " + isbn);
                return;
            }
            plugin.bookService().addHoldingAsync(libraryName, isbn, () -> {
                plugin.logAdmin("HOLDING_ADD", isbn, sender.getName(), libraryName);
                msg(sender, "&a소장 등록: &f" + libraryName + " · " + isbn);
            }, err -> msg(sender, "&c소장 등록 실패: " + err.getMessage()));
        }, err -> msg(sender, "&c책 조회 실패: " + err.getMessage()));
    }

    private String resolveLibraryName(CommandSender sender, String explicitName) {
        String name = explicitName;
        if ((name == null || name.isBlank()) && sender instanceof Player player) {
            name = plugin.regionService().regionAt(player.getLocation())
                    .map(LibraryRegion::name).orElse(null);
        }
        if (name == null || name.isBlank()) {
            msg(sender, "&c도서관 안에서 실행하거나 도서관 이름을 지정하세요.");
            return null;
        }
        String requested = name;
        return plugin.regionService().byName(name).map(LibraryRegion::name).orElseGet(() -> {
            msg(sender, "&c등록되지 않은 도서관: " + requested);
            return null;
        });
    }

    private void showHoldingUsage(CommandSender sender) {
        msg(sender, "&e/lib holding add <ISBN> [도서관]");
        msg(sender, "&e/lib holding remove <ISBN> [도서관]");
        msg(sender, "&e/lib holding list [도서관]");
        msg(sender, "&7도서관 안에서는 [도서관]을 생략할 수 있습니다.");
    }

    // ── place/shelf (Lectern placement; shelf kept as an alias) ─

    private void handleShelf(CommandSender sender, String[] args) {
        if (!sender.hasPermission("library.admin")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        if (!(sender instanceof Player player)) {
            msg(sender, "&c플레이어만 사용할 수 있습니다.");
            return;
        }
        if (args.length < 2) {
            msg(sender, "&e사용법: /lib place <set <ISBN>|clear>  (비치할 독서대를 바라보고)");
            return;
        }
        Block target = player.getTargetBlockExact(6);
        if (target == null || target.getType() != Material.LECTERN) {
            msg(sender, "&c바라보는 곳(6칸 이내)에 독서대가 없습니다.");
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "clear" -> plugin.clearShelf(target, sender);
            case "set" -> {
                if (args.length < 3) {
                    msg(sender, "&e사용법: /lib place set <ISBN>");
                    return;
                }
                String isbn = args[2];
                plugin.bookService().findBookAsync(isbn, opt -> {
                    if (opt.isEmpty()) {
                        msg(sender, "&c존재하지 않는 ISBN: " + isbn);
                        return;
                    }
                    plugin.setShelf(target, isbn, sender);
                }, err -> msg(sender, "&c조회 실패: " + err.getMessage()));
            }
            default -> msg(sender, "&c알 수 없는 place 하위 명령어: " + action);
        }
    }

    // ── disable/enable ──────────────────────────────────────────

    private void handleStatus(CommandSender sender, String[] args, BookStatus status) {
        if (!sender.hasPermission("library.admin")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        if (args.length < 2) {
            msg(sender, "&e사용법: /lib " + (status == BookStatus.DISABLED ? "disable" : "enable") + " <ISBN>");
            return;
        }
        String isbn = args[1];
        plugin.bookService().setStatusAsync(isbn, status,
                () -> {
                    plugin.logAdmin(status == BookStatus.DISABLED ? "DISABLE" : "ENABLE",
                            isbn, sender.getName(), null);
                    msg(sender, "&a상태 변경: " + isbn + " -> " + status);
                },
                err -> msg(sender, "&c변경 실패: " + err.getMessage()));
    }

    // ── reload ──────────────────────────────────────────────────

    private void handleStorage(CommandSender sender, String[] args) {
        if (!sender.hasPermission("library.admin")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        if (args.length == 1 || args[1].equalsIgnoreCase("status")) {
            msg(sender, "&6현재 저장소: &f" + plugin.activeStorageType().configValue());
            msg(sender, "&7설정 저장소: " + plugin.getConfig().getString("storage.method", "sqlite"));
            msg(sender, "&7쓰기 잠금: " + plugin.isStorageMigrationLocked());
            return;
        }
        if (!args[1].equalsIgnoreCase("migrate") || args.length < 3) {
            msg(sender, "&e사용법: /lib storage migrate <sqlite|mariadb|postgresql> [--force]");
            return;
        }
        StorageType target;
        try {
            target = StorageType.parse(args[2]);
        } catch (IllegalArgumentException e) {
            msg(sender, "&c" + e.getMessage());
            return;
        }
        boolean force = args.length >= 4 && args[3].equalsIgnoreCase("--force");
        plugin.migrateStorage(target, force, sender);
    }

    // ── reload ──────────────────────────────────────────────────

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission("library.admin")) {
            msg(sender, "&c권한이 없습니다.");
            return;
        }
        plugin.reloadAll();
        msg(sender, "&a설정을 리로드했습니다.");
    }

    // ── tab complete ────────────────────────────────────────────

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filter(SUB, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("region")) {
            return filter(List.of("define", "rescan", "list", "remove"), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("region")
                && (args[1].equalsIgnoreCase("rescan") || args[1].equalsIgnoreCase("remove"))) {
            return filter(plugin.regionService().all().stream().map(LibraryRegion::name).toList(), args[2]);
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("region")
                && args[1].equalsIgnoreCase("define")) {
            return filter(List.of("building", "box"), args[3]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("shelf")
                || args[0].equalsIgnoreCase("place"))) {
            return filter(List.of("set", "clear"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("holding")) {
            return filter(List.of("add", "remove", "list"), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("holding")
                && args[1].equalsIgnoreCase("list")) {
            return filter(plugin.regionService().all().stream().map(LibraryRegion::name).toList(), args[2]);
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("holding")
                && (args[1].equalsIgnoreCase("add") || args[1].equalsIgnoreCase("remove"))) {
            return filter(plugin.regionService().all().stream().map(LibraryRegion::name).toList(), args[3]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("top")) {
            return filter(List.of("7", "30"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("storage")) {
            return filter(List.of("status", "migrate"), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("storage")
                && args[1].equalsIgnoreCase("migrate")) {
            return filter(List.of("sqlite", "mariadb", "postgresql"), args[2]);
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("storage")
                && args[1].equalsIgnoreCase("migrate")) {
            return filter(List.of("--force"), args[3]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("author")) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                names.add(p.getName());
            }
            return filter(names, args[2]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("takeout")) {
            return filter(List.of("allow", "readonly"), args[2]);
        }
        return List.of();
    }

    private static List<String> filter(List<String> options, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o.toLowerCase(Locale.ROOT).startsWith(p)) {
                out.add(o);
            }
        }
        return out;
    }

    private void msg(CommandSender sender, String legacy) {
        Component c = net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                .legacyAmpersand().deserialize(legacy);
        sender.sendMessage(c.colorIfAbsent(NamedTextColor.WHITE));
    }
}
