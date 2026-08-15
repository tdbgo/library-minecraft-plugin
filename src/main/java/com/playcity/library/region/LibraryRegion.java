package com.playcity.library.region;

import com.playcity.library.book.TakeoutPolicy;
import org.bukkit.Location;

/**
 * 도서관 영역. {@link RegionType#AABB}는 고정 직육면체, {@link RegionType#BUILDING}은
 * 공간 계층 건물(내부 판정은 {@link RegionService}가 캐시한 전체 공간 셀 합집합으로 수행).
 * BUILDING도 재판정 실패 시 폴백용으로 min~max 경계 상자를 함께 저장한다.
 * seed는 BUILDING 재판정(root 공간 시작점) 좌표.
 */
public record LibraryRegion(
        String name,
        String world,
        int minX, int minY, int minZ,
        int maxX, int maxY, int maxZ,
        String regionId,          // WorldGuard 연동 시 사용, 아니면 null
        TakeoutPolicy defaultTakeout,
        RegionType type,
        int seedX, int seedY, int seedZ
) {
    public LibraryRegion {
        if (type == null) {
            type = RegionType.AABB;
        }
        if (defaultTakeout == null) {
            defaultTakeout = TakeoutPolicy.ALLOW;
        }
    }

    public boolean isBuilding() {
        return type == RegionType.BUILDING;
    }

    /** 자체 AABB 기준 위치 포함 여부(BUILDING의 폴백/1차 필터로도 사용). */
    public boolean contains(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return false;
        }
        if (!loc.getWorld().getName().equals(world)) {
            return false;
        }
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();
        return x >= minX && x <= maxX
                && y >= minY && y <= maxY
                && z >= minZ && z <= maxZ;
    }
}
