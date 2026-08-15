package com.playcity.library.region;

import org.bukkit.Location;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 도서관 영역을 메모리에 캐시하고 위치 포함 여부를 판정한다.
 *
 * <p>BUILDING 타입은 공간 계층 전체 셀 비트마스크({@code masks})로 정밀 판정하며,
 * 아직 스캔되지 않았으면 경계 상자(AABB)로 폴백한다. AABB 타입은 항상 경계 상자로 판정한다.
 * DB 로드/저장은 호출자가 비동기로 수행 후 여기에 반영한다.
 */
public final class RegionService {

    private final List<LibraryRegion> regions = new CopyOnWriteArrayList<>();
    private final Map<String, BuildingMask> masks = new ConcurrentHashMap<>(); // name -> 내부 비트마스크

    /** 캐시 전체 교체(비동기 로드 후 메인 스레드에서 호출). 마스크는 재스캔 전까지 비워진다. */
    public void replaceAll(List<LibraryRegion> loaded) {
        regions.clear();
        masks.clear();
        if (loaded != null) {
            regions.addAll(loaded);
        }
    }

    public void put(LibraryRegion region) {
        regions.removeIf(r -> r.name().equalsIgnoreCase(region.name()));
        regions.add(region);
    }

    public void remove(String name) {
        regions.removeIf(r -> r.name().equalsIgnoreCase(name));
        masks.remove(lower(name));
    }

    /** BUILDING 내부 비트마스크를 등록(정밀 판정 활성화). */
    public void setMask(String name, BuildingMask mask) {
        if (mask == null) {
            masks.remove(lower(name));
        } else {
            masks.put(lower(name), mask);
        }
    }

    /** Atomically replaces the cached definition only when a complete hierarchy scan is ready. */
    public boolean replaceBuildingIfReady(LibraryRegion region, EnclosureScanner.ScanResult scan) {
        if (region == null || scan == null || !scan.ready()) {
            return false;
        }
        put(region);
        setMask(region.name(), scan.mask());
        return true;
    }

    BuildingMask maskForTesting(String name) {
        return masks.get(lower(name));
    }

    public boolean hasMask(String name) {
        return masks.containsKey(lower(name));
    }

    public List<LibraryRegion> all() {
        return List.copyOf(regions);
    }

    public Optional<LibraryRegion> byName(String name) {
        return regions.stream().filter(r -> r.name().equalsIgnoreCase(name)).findFirst();
    }

    /** 해당 위치를 포함하는 첫 번째 도서관을 반환. */
    public Optional<LibraryRegion> regionAt(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return Optional.empty();
        }
        for (LibraryRegion r : regions) {
            if (matches(r, loc)) {
                return Optional.of(r);
            }
        }
        return Optional.empty();
    }

    public boolean isInsideAnyLibrary(Location loc) {
        return regionAt(loc).isPresent();
    }

    private boolean matches(LibraryRegion r, Location loc) {
        if (!loc.getWorld().getName().equals(r.world())) {
            return false;
        }
        if (r.isBuilding()) {
            BuildingMask mask = masks.get(lower(r.name()));
            if (mask != null) {
                return mask.contains(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            }
            // 아직 스캔 전 → 경계 상자로 폴백
            return r.contains(loc);
        }
        return r.contains(loc);
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase();
    }
}
