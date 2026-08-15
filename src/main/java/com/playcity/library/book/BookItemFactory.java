package com.playcity.library.book;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 인게임 책(ItemStack) ↔ DB 사이의 변환과 PDC 태깅을 담당한다.
 *
 * <p>핵심 원칙: 발급된 책의 페이지 내용은 <b>신뢰하지 않는다</b>. 신뢰의 기준은 PDC에 박힌
 * ISBN이며, 열람/발급 시 항상 DB를 재조회해 렌더링한다.
 */
public final class BookItemFactory {

    private final NamespacedKey keyIsbn;
    private final NamespacedKey keyVersion;
    private final NamespacedKey keyTakeout;
    private final Supplier<ItemStack> writtenBookItems;
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.legacyAmpersand();

    public BookItemFactory(Plugin plugin) {
        this(plugin, () -> new ItemStack(Material.WRITTEN_BOOK));
    }

    BookItemFactory(Plugin plugin, Supplier<ItemStack> writtenBookItems) {
        this.keyIsbn = new NamespacedKey(plugin, "isbn");
        this.keyVersion = new NamespacedKey(plugin, "version");
        this.keyTakeout = new NamespacedKey(plugin, "takeout");
        this.writtenBookItems = Objects.requireNonNull(writtenBookItems, "writtenBookItems");
    }

    /** 손에 든 "책과 깃펜"(또는 written_book)에서 페이지 원문을 추출한다. */
    public List<String> extractPages(ItemStack item) {
        if (item == null || !(item.getItemMeta() instanceof BookMeta meta)) {
            return List.of();
        }
        List<String> out = new ArrayList<>(meta.getPageCount());
        for (int i = 1; i <= meta.getPageCount(); i++) {
            // BookMeta.page(int)는 1-based. Adventure Component를 레거시 문자열로 직렬화해 저장.
            out.add(legacy.serialize(meta.page(i)));
        }
        return out;
    }

    /** 발급된 책에서 ISBN을 읽는다(위조 판별의 기준). */
    public Optional<String> readIsbn(ItemStack item) {
        if (item == null || item.getItemMeta() == null) {
            return Optional.empty();
        }
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        String isbn = pdc.get(keyIsbn, PersistentDataType.STRING);
        return Optional.ofNullable(isbn);
    }

    public TakeoutPolicy readTakeout(ItemStack item) {
        if (item == null || item.getItemMeta() == null) {
            return TakeoutPolicy.ALLOW;
        }
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        return TakeoutPolicy.parse(pdc.get(keyTakeout, PersistentDataType.STRING));
    }

    public boolean isLibraryBook(ItemStack item) {
        return readIsbn(item).isPresent();
    }

    /**
     * DB의 책과 페이지로 written_book 아이템을 만든다. PDC에 isbn/version/takeout을 기록한다.
     */
    public ItemStack createWrittenBook(Book book, List<BookPage> pages) {
        ItemStack item = Objects.requireNonNull(writtenBookItems.get(), "writtenBookItems returned null");
        if (!(item.getItemMeta() instanceof BookMeta meta)) {
            throw new IllegalStateException("WRITTEN_BOOK item did not provide BookMeta");
        }

        meta.title(Component.text(book.title()));
        meta.author(Component.text(book.authorName()));

        List<Component> pageComponents = new ArrayList<>(pages.size());
        for (BookPage page : pages) {
            pageComponents.add(legacy.deserialize(page.content()));
        }
        // Adventure 5 changed BookMeta.pages(List)의 covariant return type. 반환형에 의존하지 않는
        // void 메서드를 사용해 26.2에서 예전 Adventure Book descriptor를 참조하지 않도록 한다.
        meta.addPages(pageComponents.toArray(Component[]::new));

        // 위조 식별 보조용 lore (신뢰 판단은 PDC 기준)
        meta.lore(List.of(
                Component.text("ISBN: " + book.isbn(), NamedTextColor.GRAY),
                Component.text("ver." + book.currentVersion(), NamedTextColor.DARK_GRAY)
        ));

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(keyIsbn, PersistentDataType.STRING, book.isbn());
        pdc.set(keyVersion, PersistentDataType.INTEGER, book.currentVersion());
        pdc.set(keyTakeout, PersistentDataType.STRING, book.takeout().name());

        if (!item.setItemMeta(meta)) {
            throw new IllegalStateException("WRITTEN_BOOK rejected BookMeta");
        }
        return item;
    }
}
