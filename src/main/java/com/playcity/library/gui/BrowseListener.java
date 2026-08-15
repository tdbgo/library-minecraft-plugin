package com.playcity.library.gui;

import com.playcity.library.LibraryPlugin;
import com.playcity.library.book.BookOpener;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.ArrayList;
import java.util.List;

/** 브라우저 GUI의 클릭/드래그 이벤트를 처리한다. */
public final class BrowseListener implements Listener {

    private final LibraryPlugin plugin;
    private final BrowseGui gui;

    public BrowseListener(LibraryPlugin plugin, BrowseGui gui) {
        this.plugin = plugin;
        this.gui = gui;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof BrowseHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holderObj = top.getHolder();
        if (!(holderObj instanceof BrowseHolder holder)) {
            return;
        }
        // 우리 GUI가 열려있는 동안의 모든 클릭은 아이템 이동을 막는다.
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        // 상단(브라우저) 인벤토리 클릭만 처리. 하단(플레이어) 인벤토리는 무시.
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= top.getSize()) {
            return;
        }

        // 1) 책 클릭 → 열람
        String isbn = holder.isbnAt(slot);
        if (isbn != null) {
            openBookForReading(player, isbn, holder.libraryName());
            return;
        }

        // 2) 네비게이션
        switch (slot) {
            case BrowseHolder.SLOT_PREV -> {
                if (holder.page() > 0) {
                    gui.open(player, holder.libraryName(), holder.category(), holder.page() - 1);
                }
            }
            case BrowseHolder.SLOT_NEXT -> {
                if (holder.hasNext()) {
                    gui.open(player, holder.libraryName(), holder.category(), holder.page() + 1);
                }
            }
            case BrowseHolder.SLOT_CATEGORY -> {
                if (event.isRightClick()) {
                    gui.open(player, holder.libraryName(), null, 0);           // 전체 보기
                } else {
                    gui.open(player, holder.libraryName(), nextCategory(holder), 0);
                }
            }
            case BrowseHolder.SLOT_CLOSE -> player.closeInventory();
            default -> { /* 빈 슬롯 */ }
        }
    }

    private void openBookForReading(Player player, String isbn, String libraryName) {
        plugin.bookService().reissueAsync(isbn, opt -> {
            if (!BookOpener.open(player, opt, player::closeInventory)) {
                player.sendMessage(Component.text("책을 열 수 없습니다(비활성/삭제됨): " + isbn,
                        NamedTextColor.RED));
                return;
            }
            plugin.bookService().logReadAsync(isbn, player.getUniqueId(), libraryName);
        }, err -> player.sendMessage(Component.text("열람 실패: " + err.getMessage(), NamedTextColor.RED)));
    }

    /** [전체, cat0, cat1, ...] 순환에서 현재 다음 카테고리를 반환(null=전체). */
    private String nextCategory(BrowseHolder holder) {
        List<String> ordered = new ArrayList<>();
        ordered.add(null); // 전체
        ordered.addAll(holder.categories());
        if (ordered.size() <= 1) {
            return null;
        }
        int current = indexOfCategory(ordered, holder.category());
        int next = (current + 1) % ordered.size();
        return ordered.get(next);
    }

    private int indexOfCategory(List<String> ordered, String category) {
        for (int i = 0; i < ordered.size(); i++) {
            String c = ordered.get(i);
            if (c == null ? category == null : c.equals(category)) {
                return i;
            }
        }
        return 0;
    }
}
