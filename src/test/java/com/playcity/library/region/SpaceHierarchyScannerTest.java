package com.playcity.library.region;

import com.playcity.library.book.TakeoutPolicy;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaceHierarchyScannerTest {

    private static final SpaceHierarchyScanner.Cell SEED = new SpaceHierarchyScanner.Cell(1, 1, 2);
    private static final SpaceHierarchyScanner.Limits DEFAULT_LIMITS =
            new SpaceHierarchyScanner.Limits(8, 10_000, 8, 32, 100_000);

    @Test
    void noDoorKeepsOneUnsplitSpace() {
        FakeVoxelSource source = new FakeVoxelSource();
        source.airBox(1, 5, 1, 2, 1, 3);

        SpaceHierarchyScanner.Result result = scan(source);

        assertTrue(result.ready());
        assertEquals(1, result.spaces().size());
        assertEquals(0, result.portals().size());
        assertEquals(0, result.spaces().getFirst().accessDepth());
        assertEquals(result.rootCellCount(), result.allCells().size());
    }

    @Test
    void oneDoorCreatesTwoSpacesAtDepthZeroAndOne() {
        FakeVoxelSource source = twoRooms();
        source.door(3, 2, "minecraft:oak_door");

        SpaceHierarchyScanner.Result result = scan(source);

        assertTrue(result.ready());
        assertEquals(2, result.spaces().size());
        assertEquals(List.of(0, 1), result.spaces().stream()
                .map(SpaceHierarchyScanner.SpaceNode::accessDepth).sorted().toList());
        assertEquals(1, result.portals().size());
        assertEquals(SpaceHierarchyScanner.PortalType.INTERSPACE, result.portals().getFirst().type());
        assertEquals(List.of("space-0001", "space-0002"),
                result.portals().getFirst().connectedSpaceIds());
        assertTrue(result.allCells().size() > result.rootCellCount());
    }

    @Test
    void adjacentDoubleDoorMergesIntoOnePortalDeterministically() {
        FakeVoxelSource source = new FakeVoxelSource();
        source.airBox(1, 2, 1, 2, 1, 4);
        source.airBox(4, 5, 1, 2, 1, 4);
        source.door(3, 2, "minecraft:oak_door");
        source.door(3, 3, "minecraft:birch_door");

        SpaceHierarchyScanner.Result first = scan(source);
        SpaceHierarchyScanner.Result second = scan(source);

        assertEquals(2, first.spaces().size());
        assertEquals(1, first.portals().size());
        assertEquals(4, first.portals().getFirst().blocks().size());
        assertEquals(2, first.portals().getFirst().blocks().stream()
                .map(block -> block.x() + ":" + block.z()).distinct().count());
        assertEquals(first.checksum(), second.checksum());
    }

    @Test
    void sequentialDoorsPreserveIntermediateSpace() {
        FakeVoxelSource source = new FakeVoxelSource();
        source.airBox(1, 2, 1, 2, 1, 3);
        source.airBox(4, 5, 1, 2, 1, 3);
        source.airBox(7, 8, 1, 2, 1, 3);
        source.door(3, 2, "minecraft:oak_door");
        source.door(6, 2, "minecraft:oak_door");

        SpaceHierarchyScanner.Result result = scan(source);

        assertTrue(result.ready());
        assertEquals(3, result.spaces().size());
        assertEquals(List.of(0, 1, 2), result.spaces().stream()
                .map(SpaceHierarchyScanner.SpaceNode::accessDepth).sorted().toList());
        assertEquals(2, result.portalCount(SpaceHierarchyScanner.PortalType.INTERSPACE));
    }

    @Test
    void skyConnectedDoorSideIsOutsideAndNotIncluded() {
        FakeVoxelSource source = new FakeVoxelSource();
        source.airBox(1, 2, 1, 2, 1, 3);
        source.door(3, 2, "minecraft:oak_door");
        for (int y = 1; y < source.maxYExclusive(); y++) {
            source.set(4, y, 2, "minecraft:air");
        }

        SpaceHierarchyScanner.Result result = scan(source);

        assertTrue(result.ready());
        assertEquals(1, result.spaces().size());
        assertEquals(result.rootCellCount(), result.allCells().size());
        assertEquals(1, result.portals().size());
        assertTrue(result.portals().getFirst().exterior());
        assertEquals(SpaceHierarchyScanner.PortalType.EXTERIOR, result.portals().getFirst().type());
    }

    @Test
    void blockedOrDecorativeDoorDoesNotCreateChildSpace() {
        FakeVoxelSource source = new FakeVoxelSource();
        source.airBox(1, 2, 1, 2, 1, 3);
        source.door(3, 2, "minecraft:oak_door");

        SpaceHierarchyScanner.Result result = scan(source);

        assertTrue(result.ready());
        assertEquals(1, result.spaces().size());
        assertEquals(1, result.portals().size());
        assertEquals(SpaceHierarchyScanner.PortalType.BLOCKED_OR_DECORATIVE,
                result.portals().getFirst().type());
    }

    @Test
    void trapdoorAndFenceGateFamiliesAreTraversed() {
        FakeVoxelSource trapdoor = new FakeVoxelSource();
        trapdoor.airBox(1, 3, 1, 2, 1, 3);
        trapdoor.airBox(1, 3, 4, 5, 1, 3);
        trapdoor.set(2, 3, 2, "minecraft:oak_trapdoor");
        assertEquals(2, scan(trapdoor).spaces().size());

        FakeVoxelSource gate = new FakeVoxelSource();
        gate.airBox(1, 2, 1, 1, 1, 3);
        gate.airBox(4, 5, 1, 1, 1, 3);
        gate.set(3, 1, 2, "minecraft:oak_fence_gate");
        assertEquals(2, scan(gate).spaces().size());
    }

    @Test
    void poplarPortalMaterialsFollowTheSameRulesAsExistingWood() {
        FakeVoxelSource door = twoRooms();
        door.door(3, 2, "minecraft:poplar_door");
        SpaceHierarchyScanner.Result doorResult = scan(door);
        assertTrue(doorResult.ready());
        assertEquals(2, doorResult.spaces().size());
        assertEquals(1, doorResult.portalCount(SpaceHierarchyScanner.PortalType.INTERSPACE));

        FakeVoxelSource trapdoor = new FakeVoxelSource();
        trapdoor.airBox(1, 3, 1, 2, 1, 3);
        trapdoor.airBox(1, 3, 4, 5, 1, 3);
        trapdoor.set(2, 3, 2, "minecraft:poplar_trapdoor");
        SpaceHierarchyScanner.Result trapdoorResult = scan(trapdoor);
        assertTrue(trapdoorResult.ready());
        assertEquals(2, trapdoorResult.spaces().size());

        FakeVoxelSource gate = twoRooms();
        gate.set(3, 1, 2, "minecraft:poplar_fence_gate");
        SpaceHierarchyScanner.Result gateResult = scan(gate);
        assertTrue(gateResult.ready());
        assertEquals(2, gateResult.spaces().size());
    }

    @Test
    void voxelChunkHeightAndSpaceLimitsRemainEnforced() {
        FakeVoxelSource voxels = new FakeVoxelSource();
        voxels.airBox(1, 5, 1, 2, 1, 3);
        assertEquals(SpaceHierarchyScanner.Status.TOO_LARGE,
                SpaceHierarchyScanner.scan(voxels, SEED,
                        new SpaceHierarchyScanner.Limits(8, 10, 8, 32, 100_000)).status());

        FakeVoxelSource chunks = new FakeVoxelSource();
        chunks.airBox(1, 17, 1, 2, 1, 3);
        assertEquals(SpaceHierarchyScanner.Status.TOO_LARGE,
                SpaceHierarchyScanner.scan(chunks, SEED,
                        new SpaceHierarchyScanner.Limits(1, 10_000, 8, 32, 100_000)).status());

        FakeVoxelSource height = new FakeVoxelSource();
        height.airBox(1, 3, 1, 6, 1, 3);
        assertEquals(SpaceHierarchyScanner.Status.TOO_LARGE,
                SpaceHierarchyScanner.scan(height, SEED,
                        new SpaceHierarchyScanner.Limits(8, 10_000, 4, 32, 100_000)).status());

        FakeVoxelSource spaces = new FakeVoxelSource();
        spaces.airBox(1, 2, 1, 2, 1, 3);
        spaces.airBox(4, 5, 1, 2, 1, 3);
        spaces.airBox(7, 8, 1, 2, 1, 3);
        spaces.door(3, 2, "minecraft:oak_door");
        spaces.door(6, 2, "minecraft:oak_door");
        assertEquals(SpaceHierarchyScanner.Status.TOO_LARGE,
                SpaceHierarchyScanner.scan(spaces, SEED,
                        new SpaceHierarchyScanner.Limits(8, 10_000, 8, 2, 100_000)).status());
    }

    @Test
    void failedDefinitionKeepsPreviousRegionAndMask() {
        RegionService regions = new RegionService();
        LibraryRegion previous = region("도서관", 0, 10);
        BuildingMask previousMask = new BuildingMask(1, 1, 1, 1, 1, 1,
                List.of(new int[]{1, 1, 1}));
        regions.put(previous);
        regions.setMask(previous.name(), previousMask);

        SpaceHierarchyScanner.Result failedHierarchy = new SpaceHierarchyScanner.Result(
                SpaceHierarchyScanner.Status.TOO_LARGE, List.of("limit"), "space-0001",
                List.of(), List.of(), java.util.Set.of());
        EnclosureScanner.ScanResult failed = new EnclosureScanner.ScanResult(failedHierarchy, null);
        LibraryRegion replacement = region("도서관", 100, 110);

        assertFalse(regions.replaceBuildingIfReady(replacement, failed));
        assertSame(previous, regions.byName("도서관").orElseThrow());
        assertSame(previousMask, regions.maskForTesting("도서관"));
    }

    private static SpaceHierarchyScanner.Result scan(FakeVoxelSource source) {
        return SpaceHierarchyScanner.scan(source, SEED, DEFAULT_LIMITS);
    }

    private static FakeVoxelSource twoRooms() {
        FakeVoxelSource source = new FakeVoxelSource();
        source.airBox(1, 2, 1, 2, 1, 3);
        source.airBox(4, 5, 1, 2, 1, 3);
        return source;
    }

    private static LibraryRegion region(String name, int min, int max) {
        return new LibraryRegion(name, "world", min, 0, min, max, 10, max,
                null, TakeoutPolicy.READ_ONLY, RegionType.BUILDING, min + 1, 1, min + 1);
    }

    private static final class FakeVoxelSource implements SpaceHierarchyScanner.VoxelSource {
        private static final String STONE = "minecraft:stone";
        private final Map<SpaceHierarchyScanner.Cell, String> blocks = new HashMap<>();

        @Override
        public int minY() {
            return 0;
        }

        @Override
        public int maxYExclusive() {
            return 8;
        }

        @Override
        public String materialAt(SpaceHierarchyScanner.Cell cell) {
            return blocks.getOrDefault(cell, STONE);
        }

        @Override
        public Integer highestNonAirY(int x, int z) {
            for (int y = maxYExclusive() - 1; y >= minY(); y--) {
                String material = materialAt(new SpaceHierarchyScanner.Cell(x, y, z));
                if (!SpaceHierarchyScanner.isAir(material)) return y;
            }
            return minY() - 1;
        }

        void airBox(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) set(x, y, z, "minecraft:air");
                }
            }
        }

        void door(int x, int z, String material) {
            set(x, 1, z, material);
            set(x, 2, z, material);
        }

        void set(int x, int y, int z, String material) {
            blocks.put(new SpaceHierarchyScanner.Cell(x, y, z), material);
        }
    }
}
