package com.playcity.library.listener;

import com.playcity.library.LibraryPlugin;
import com.playcity.library.book.BookItemFactory;
import com.playcity.library.book.TakeoutPolicy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/**
 * READ_ONLY(열람 전용) 책이 도서관 영역 밖으로 나가면 회수한다.
 *
 * <p>성능을 위해 이벤트 대신 주기 스캐너를 사용한다. 온라인 플레이어 중 READ_ONLY 책을
 * 소지한 사람만 검사하며, 도서관 밖이면 해당 아이템을 제거한다.
 */
public final class TakeoutListener implements Listener {

    private final LibraryPlugin plugin;
    private final BookItemFactory items;
    private BukkitTask scanTask;

    public TakeoutListener(LibraryPlugin plugin, BookItemFactory items) {
        this.plugin = plugin;
        this.items = items;
    }

    public void startScanner(int intervalTicks) {
        stopScanner();
        scanTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, this::scanOnce, intervalTicks, intervalTicks);
    }

    public void stopScanner() {
        if (scanTask != null) {
            scanTask.cancel();
            scanTask = null;
        }
    }

    private void scanOnce() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            boolean insideLibrary = plugin.regionService().isInsideAnyLibrary(player.getLocation());
            if (insideLibrary) {
                continue; // 도서관 안에서는 회수하지 않음
            }
            ItemStack[] contents = player.getInventory().getContents();
            boolean changed = false;
            for (int i = 0; i < contents.length; i++) {
                ItemStack it = contents[i];
                if (it == null) {
                    continue;
                }
                if (items.isLibraryBook(it) && items.readTakeout(it) == TakeoutPolicy.READ_ONLY) {
                    player.getInventory().setItem(i, null);
                    changed = true;
                }
            }
            if (changed) {
                player.sendMessage(net.kyori.adventure.text.Component.text(
                        "열람 전용 도서는 도서관 밖으로 반출할 수 없어 회수되었습니다."));
            }
        }
    }
}
