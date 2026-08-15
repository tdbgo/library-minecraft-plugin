package com.playcity.library.listener;

import com.playcity.library.LibraryPlugin;
import com.playcity.library.book.BookOpener;
import com.playcity.library.region.LibraryRegion;
import com.playcity.library.region.ShelfService;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Optional;

/**
 * ISBN이 비치된 Lectern을 우클릭하면 지정된 책을 열람한다.
 *
 * <p>비치 조회는 {@link ShelfService} 메모리 캐시로 O(1) 처리하고, ISBN이 지정된 독서대일 때만
 * 바닐라 Lectern 동작을 취소하고 DB에서 책을 읽어 펼친다.
 */
public final class LecternListener implements Listener {

    private final LibraryPlugin plugin;
    private final ShelfService shelves;

    public LecternListener(LibraryPlugin plugin, ShelfService shelves) {
        this.plugin = plugin;
        this.shelves = shelves;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.LECTERN) {
            return;
        }
        Optional<String> bound = shelves.isbnAt(block);
        if (bound.isEmpty()) {
            openHoldingKioskIfApplicable(event, block);
            return;
        }

        event.setCancelled(true); // 바닐라 Lectern GUI 대신 열람 처리
        Player player = event.getPlayer();
        if (!player.hasPermission("library.read")) {
            player.sendMessage(Component.text("열람 권한이 없습니다.", NamedTextColor.RED));
            return;
        }

        String isbn = bound.get();
        String libraryName = plugin.regionService().regionAt(player.getLocation())
                .map(LibraryRegion::name).orElse(null);

        plugin.bookService().reissueAsync(isbn, opt -> {
            if (!BookOpener.open(player, opt)) {
                player.sendMessage(Component.text("이 독서대의 책을 열 수 없습니다(비활성/삭제됨): " + isbn,
                        NamedTextColor.RED));
                return;
            }
            plugin.bookService().logReadAsync(isbn, player.getUniqueId(), libraryName);
        }, err -> player.sendMessage(Component.text("열람 실패: " + err.getMessage(), NamedTextColor.RED)));
    }

    private void openHoldingKioskIfApplicable(PlayerInteractEvent event, Block block) {
        if (!plugin.settings().experienceEnabled()
                || !plugin.settings().emptyLecternBrowseEnabled()
                || !(block.getState() instanceof Lectern lectern)
                || !lectern.getInventory().isEmpty()) {
            return;
        }

        Player player = event.getPlayer();
        Optional<LibraryRegion> region = plugin.regionService().regionAt(player.getLocation());
        if (region.isEmpty()) {
            return;
        }
        event.setCancelled(true);
        if (!player.hasPermission("library.read")) {
            player.sendMessage(Component.text("열람 권한이 없습니다.", NamedTextColor.RED));
            return;
        }
        plugin.browseGui().open(player, region.get().name(), null, 0);
    }
}
