package com.playcity.library.gui;

import com.playcity.library.LibraryPlugin;
import com.playcity.library.book.Book;
import com.playcity.library.book.BrowseResult;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 인벤토리 기반 도서 브라우저. 카테고리 필터 + 페이지네이션된 책 목록을 보여주고,
 * 책 클릭 시 열람하게 한다. 실제 클릭 처리는 {@link BrowseListener}가 담당한다.
 */
public final class BrowseGui {

    private final LibraryPlugin plugin;

    public BrowseGui(LibraryPlugin plugin) {
        this.plugin = plugin;
    }

    /** 지정 카테고리/페이지를 비동기로 조회한 뒤 플레이어에게 GUI를 연다. */
    public void open(Player player, String category, int page) {
        open(player, null, category, page);
    }

    /** Opens the global catalog when libraryName is null, otherwise only that library's holdings. */
    public void open(Player player, String libraryName, String category, int page) {
        plugin.bookService().browseAsync(libraryName, category, page, BrowseHolder.PAGE_SIZE,
                result -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    Inventory inv = build(result);
                    player.openInventory(inv);
                },
                err -> player.sendMessage(Component.text("도서 목록을 불러오지 못했습니다: " + err.getMessage(),
                        NamedTextColor.RED)));
    }

    private Inventory build(BrowseResult result) {
        String catLabel = result.category() == null ? "전체" : result.category();
        String scope = result.libraryName() == null ? "도서관" : result.libraryName();
        Component title = Component.text("📚 " + scope + " · " + catLabel + " (" + (result.page() + 1) + "p)",
                NamedTextColor.DARK_AQUA);

        BrowseHolder holder = new BrowseHolder(result.libraryName(), result.category(), result.page(),
                result.hasNext(), result.categories());
        Inventory inv = Bukkit.createInventory(holder, BrowseHolder.SIZE, title);
        holder.setInventory(inv);

        // 책 아이콘 배치 (0..44)
        List<Book> books = result.books();
        for (int i = 0; i < books.size() && i < BrowseHolder.PAGE_SIZE; i++) {
            Book b = books.get(i);
            inv.setItem(i, bookIcon(b));
            holder.mapSlot(i, b.isbn());
        }

        if (books.isEmpty()) {
            String empty = result.libraryName() == null
                    ? "표시할 책이 없습니다"
                    : "이 도서관에 소장된 책이 없습니다";
            inv.setItem(22, labeled(Material.PAPER, empty, NamedTextColor.GRAY, List.of()));
        }

        // 네비게이션
        if (result.page() > 0) {
            inv.setItem(BrowseHolder.SLOT_PREV,
                    labeled(Material.ARROW, "◀ 이전 페이지", NamedTextColor.YELLOW, List.of()));
        }
        if (result.hasNext()) {
            inv.setItem(BrowseHolder.SLOT_NEXT,
                    labeled(Material.ARROW, "다음 페이지 ▶", NamedTextColor.YELLOW, List.of()));
        }
        inv.setItem(BrowseHolder.SLOT_CATEGORY, labeled(Material.BOOKSHELF,
                "카테고리: " + catLabel, NamedTextColor.AQUA,
                List.of("좌클릭: 다음 카테고리", "우클릭: 전체 보기")));
        inv.setItem(BrowseHolder.SLOT_CLOSE,
                labeled(Material.BARRIER, "닫기", NamedTextColor.RED, List.of()));

        return inv;
    }

    private ItemStack bookIcon(Book b) {
        List<String> lore = new ArrayList<>();
        lore.add("저자: " + b.authorName());
        lore.add("카테고리: " + b.category());
        lore.add("ISBN: " + b.isbn() + "  (v" + b.currentVersion() + ")");
        lore.add("");
        lore.add("§a클릭하여 열람");
        return labeled(Material.BOOK, b.title(), NamedTextColor.WHITE, lore);
    }

    private ItemStack labeled(Material material, String name, NamedTextColor color, List<String> loreLines) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
        if (!loreLines.isEmpty()) {
            List<Component> lore = new ArrayList<>(loreLines.size());
            for (String line : loreLines) {
                lore.add(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                        .legacySection().deserialize(line)
                        .colorIfAbsent(NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(lore);
        }
        item.setItemMeta(meta);
        return item;
    }
}
