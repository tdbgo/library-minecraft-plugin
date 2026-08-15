package com.playcity.library.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 브라우저 GUI 식별용 InventoryHolder. 현재 페이지 상태와 슬롯→ISBN 매핑을 보관한다.
 * InventoryClickEvent에서 {@code getInventory().getHolder() instanceof BrowseHolder}로 식별.
 */
public final class BrowseHolder implements InventoryHolder {

    // 레이아웃 (6줄 = 54칸)
    public static final int SIZE = 54;
    public static final int PAGE_SIZE = 45;      // 0..44 책 슬롯
    public static final int SLOT_PREV = 45;
    public static final int SLOT_CATEGORY = 49;
    public static final int SLOT_CLOSE = 48;
    public static final int SLOT_NEXT = 53;

    private final String category;               // null = 전체
    private final String libraryName;
    private final int page;
    private final boolean hasNext;
    private final List<String> categories;
    private final Map<Integer, String> slotToIsbn = new HashMap<>();

    private Inventory inventory;

    public BrowseHolder(String libraryName, String category, int page, boolean hasNext,
                        List<String> categories) {
        this.libraryName = libraryName;
        this.category = category;
        this.page = page;
        this.hasNext = hasNext;
        this.categories = categories == null ? List.of() : List.copyOf(categories);
    }

    void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    void mapSlot(int slot, String isbn) {
        slotToIsbn.put(slot, isbn);
    }

    public String isbnAt(int slot) {
        return slotToIsbn.get(slot);
    }

    public String category() {
        return category;
    }

    public String libraryName() {
        return libraryName;
    }

    public int page() {
        return page;
    }

    public boolean hasNext() {
        return hasNext;
    }

    public List<String> categories() {
        return categories;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
