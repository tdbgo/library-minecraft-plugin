package com.playcity.library.region;

import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Main-thread Bukkit adapter for the neutral {@link SpaceHierarchyScanner}. */
public final class EnclosureScanner {

    /** Keeps the previous Library mask memory bound (4M bits is roughly 500 KiB). */
    public static final long MAX_BBOX_VOLUME = 4_000_000L;

    private EnclosureScanner() {
    }

    public record ScanResult(SpaceHierarchyScanner.Result hierarchy, BuildingMask mask) {
        public boolean ready() {
            return hierarchy != null && hierarchy.ready() && mask != null;
        }

        public String reason() {
            if (hierarchy == null) return "스캔 결과가 없습니다.";
            if (!hierarchy.reasons().isEmpty()) return String.join("; ", hierarchy.reasons());
            return hierarchy.status().name();
        }
    }

    /**
     * Scans the root connected air and recursively follows door/trapdoor/fence-gate portals.
     * Unloaded chunks are reported as incomplete and are never force-loaded.
     */
    public static ScanResult scan(World world, int sx, int sy, int sz,
                                  int maxVoxels, int maxChunks, int maxHeight, int maxSpaces) {
        WorldVoxelSource source = new WorldVoxelSource(world);
        SpaceHierarchyScanner.Cell seed = findAirSeed(source, sx, sy, sz);
        SpaceHierarchyScanner.Limits limits = new SpaceHierarchyScanner.Limits(
                maxChunks, maxVoxels, maxHeight, maxSpaces, MAX_BBOX_VOLUME);
        SpaceHierarchyScanner.Result hierarchy = SpaceHierarchyScanner.scan(source, seed, limits);
        if (!hierarchy.ready()) return new ScanResult(hierarchy, null);

        List<int[]> cells = new ArrayList<>(hierarchy.allCells().size());
        for (SpaceHierarchyScanner.Cell cell : hierarchy.allCells()) {
            cells.add(new int[]{cell.x(), cell.y(), cell.z()});
        }
        if (cells.isEmpty()) return new ScanResult(hierarchy, null);
        int minX = cells.stream().mapToInt(cell -> cell[0]).min().orElse(sx);
        int minY = cells.stream().mapToInt(cell -> cell[1]).min().orElse(sy);
        int minZ = cells.stream().mapToInt(cell -> cell[2]).min().orElse(sz);
        int maxX = cells.stream().mapToInt(cell -> cell[0]).max().orElse(sx);
        int maxY = cells.stream().mapToInt(cell -> cell[1]).max().orElse(sy);
        int maxZ = cells.stream().mapToInt(cell -> cell[2]).max().orElse(sz);
        return new ScanResult(hierarchy,
                new BuildingMask(minX, minY, minZ, maxX, maxY, maxZ, cells));
    }

    private static SpaceHierarchyScanner.Cell findAirSeed(WorldVoxelSource source, int sx, int sy, int sz) {
        SpaceHierarchyScanner.Cell original = new SpaceHierarchyScanner.Cell(sx, sy, sz);
        if (SpaceHierarchyScanner.isAir(source.materialAt(original))) return original;
        for (int dy = 1; dy <= 2; dy++) {
            SpaceHierarchyScanner.Cell candidate = new SpaceHierarchyScanner.Cell(sx, sy + dy, sz);
            if (SpaceHierarchyScanner.isAir(source.materialAt(candidate))) return candidate;
        }
        return original;
    }

    private static final class WorldVoxelSource implements SpaceHierarchyScanner.VoxelSource {
        private final World world;
        private final Map<SpaceHierarchyScanner.Cell, String> materials = new HashMap<>();
        private final Map<Long, Integer> highest = new HashMap<>();

        private WorldVoxelSource(World world) {
            this.world = world;
        }

        @Override
        public int minY() {
            return world.getMinHeight();
        }

        @Override
        public int maxYExclusive() {
            return world.getMaxHeight();
        }

        @Override
        public String materialAt(SpaceHierarchyScanner.Cell cell) {
            if (cell.y() < minY() || cell.y() >= maxYExclusive()
                    || !world.isChunkLoaded(Math.floorDiv(cell.x(), 16), Math.floorDiv(cell.z(), 16))) {
                return null;
            }
            return materials.computeIfAbsent(cell, ignored -> {
                Material material = world.getBlockAt(cell.x(), cell.y(), cell.z()).getType();
                return material.getKey().asString();
            });
        }

        @Override
        public Integer highestNonAirY(int x, int z) {
            int chunkX = Math.floorDiv(x, 16);
            int chunkZ = Math.floorDiv(z, 16);
            if (!world.isChunkLoaded(chunkX, chunkZ)) return null;
            long key = ((long) x << 32) ^ (z & 0xffffffffL);
            return highest.computeIfAbsent(key,
                    ignored -> world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE));
        }
    }
}
