package com.playcity.library.book;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Objects;
import java.util.Optional;

/** DB에서 재구성된 책 아이템을 플레이어에게 여는 공통 경로. */
public final class BookOpener {

    private BookOpener() {
    }

    public static boolean open(Player player, Optional<ItemStack> book) {
        return open(player, book, () -> { });
    }

    /**
     * 책이 있을 때만 {@code beforeOpen}을 실행하고 같은 아이템을 연다.
     *
     * @return 책을 실제로 열었으면 {@code true}, 조회 결과가 비어 있으면 {@code false}
     */
    public static boolean open(Player player, Optional<ItemStack> book, Runnable beforeOpen) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(book, "book");
        Objects.requireNonNull(beforeOpen, "beforeOpen");
        if (book.isEmpty()) {
            return false;
        }
        beforeOpen.run();
        player.openBook(book.orElseThrow());
        return true;
    }
}
