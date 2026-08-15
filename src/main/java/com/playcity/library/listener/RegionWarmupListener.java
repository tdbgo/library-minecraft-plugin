package com.playcity.library.listener;

import com.playcity.library.LibraryPlugin;
import com.playcity.library.region.LibraryRegion;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * BUILDING 도서관의 정밀 마스크를 <b>진입 시 지연 생성</b>한다.
 *
 * <p>서버 시작 직후 청크가 로드되지 않아 마스크가 없던 건물도, 플레이어가 그 경계상자에
 * 들어오면(=청크 로드됨) 이 리스너가 재스캔을 트리거한다. 이후 판정은 정밀 마스크를 사용한다.
 *
 * <p>비용 관리: 블록 좌표가 바뀐 이동만 처리하고, 아직 마스크가 없는 건물에 한해서만 검사하며,
 * 스캔 실패(밀폐 아님/청크 미로드) 시 반복 스캔을 막기 위해 영역별 쿨다운을 둔다.
 */
public final class RegionWarmupListener implements Listener {

    private static final long COOLDOWN_MS = 30_000L;

    private final LibraryPlugin plugin;
    private final Map<String, Long> cooldownUntil = new HashMap<>();

    public RegionWarmupListener(LibraryPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        // 같은 블록 내 이동(시선 회전 등)은 무시 — 이벤트 폭주 방지
        if (from.getBlockX() == to.getBlockX()
                && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ()) {
            return;
        }

        for (LibraryRegion r : plugin.regionService().all()) {
            if (!r.isBuilding() || plugin.regionService().hasMask(r.name())) {
                continue; // 이미 정밀 판정 활성 or 대상 아님
            }
            if (!r.contains(to)) {
                continue; // 경계상자 밖
            }
            long now = System.currentTimeMillis();
            Long until = cooldownUntil.get(r.name());
            if (until != null && now < until) {
                continue; // 최근 시도 실패 → 쿨다운
            }
            cooldownUntil.put(r.name(), now + COOLDOWN_MS);
            plugin.warmupBuilding(r);
            break; // 한 이동 이벤트당 최대 한 건물만 스캔
        }
    }
}
