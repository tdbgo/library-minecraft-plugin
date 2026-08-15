package com.playcity.library.listener;

import com.playcity.library.LibraryPlugin;
import com.playcity.library.region.LibraryRegion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Announces a library on entry without polling the database on every movement event. */
public final class LibraryVisitListener implements Listener {

    private final LibraryPlugin plugin;
    private final Map<UUID, String> currentLibrary = new HashMap<>();
    private final Map<UUID, Map<String, Long>> noticeUntil = new HashMap<>();

    public LibraryVisitListener(LibraryPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        Location from = event.getFrom();
        if (to == null || sameBlock(from, to)) {
            return;
        }

        Player player = event.getPlayer();
        String next = plugin.regionService().regionAt(to).map(LibraryRegion::name).orElse(null);
        String previous = currentLibrary.get(player.getUniqueId());
        if (sameName(previous, next)) {
            return;
        }

        if (next == null) {
            currentLibrary.remove(player.getUniqueId());
            return;
        }
        currentLibrary.put(player.getUniqueId(), next);

        if (!plugin.settings().experienceEnabled()
                || !plugin.settings().entryNoticeEnabled()
                || !player.hasPermission("library.read")
                || isCoolingDown(player.getUniqueId(), next)) {
            return;
        }
        markCooldown(player.getUniqueId(), next);
        plugin.bookService().holdingCountAsync(next,
                count -> showNoticeIfStillInside(player, next, count),
                error -> plugin.getLogger().fine("도서관 입장 안내 조회 실패: " + error.getMessage()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        currentLibrary.remove(id);
        noticeUntil.remove(id);
    }

    private void showNoticeIfStillInside(Player player, String libraryName, long count) {
        if (!player.isOnline()) {
            return;
        }
        boolean stillInside = plugin.regionService().regionAt(player.getLocation())
                .map(LibraryRegion::name)
                .filter(name -> sameName(name, libraryName))
                .isPresent();
        if (!stillInside) {
            return;
        }
        player.sendActionBar(Component.text(libraryName, NamedTextColor.GOLD)
                .append(Component.text(" · 소장 " + count + "권", NamedTextColor.AQUA))
                .append(Component.text(" · 빈 독서대를 우클릭해 둘러보세요", NamedTextColor.GRAY)));
    }

    private boolean isCoolingDown(UUID playerId, String libraryName) {
        long until = noticeUntil.getOrDefault(playerId, Map.of())
                .getOrDefault(key(libraryName), 0L);
        return System.currentTimeMillis() < until;
    }

    private void markCooldown(UUID playerId, String libraryName) {
        long millis = plugin.settings().entryNoticeCooldownSeconds() * 1000L;
        noticeUntil.computeIfAbsent(playerId, ignored -> new HashMap<>())
                .put(key(libraryName), System.currentTimeMillis() + millis);
    }

    private static boolean sameBlock(Location a, Location b) {
        return a.getWorld() == b.getWorld()
                && a.getBlockX() == b.getBlockX()
                && a.getBlockY() == b.getBlockY()
                && a.getBlockZ() == b.getBlockZ();
    }

    private static boolean sameName(String a, String b) {
        return a == null ? b == null : b != null && a.equalsIgnoreCase(b);
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
