package com.playcity.library.region;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Discovers a neutral hierarchy of door-bounded connected-air components.
 *
 * <p>No semantic room/corridor labels are inferred. The component containing the supplied seed is
 * {@code space-0001}; door, trapdoor, and fence-gate boundaries recursively reveal additional
 * spaces. Access depth is the minimum number of portal crossings from the root.
 */
public final class SpaceHierarchyScanner {

    public static final String ALGORITHM_VERSION = "library-space-hierarchy-v1";

    private static final int[][] DIRECTIONS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };
    private static final int[][] HORIZONTAL_DIRECTIONS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}
    };
    private static final int[][] VERTICAL_DIRECTIONS = {
            {0, 1, 0}, {0, -1, 0}
    };

    private SpaceHierarchyScanner() {
    }

    /** Read-only voxel source. A null material/highest value means the chunk is unavailable. */
    public interface VoxelSource {
        int minY();

        int maxYExclusive();

        String materialAt(Cell cell);

        Integer highestNonAirY(int x, int z);
    }

    public enum Status {
        READY,
        INCOMPLETE,
        TOO_LARGE,
        OPEN_TO_OUTSIDE,
        FAILED
    }

    public enum PortalType {
        INTERSPACE,
        EXTERIOR,
        BLOCKED_OR_DECORATIVE
    }

    public record Cell(int x, int y, int z) implements Comparable<Cell> {
        Cell moved(int[] direction) {
            return new Cell(x + direction[0], y + direction[1], z + direction[2]);
        }

        ChunkCell chunk() {
            return new ChunkCell(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
        }

        @Override
        public int compareTo(Cell other) {
            int byX = Integer.compare(x, other.x);
            if (byX != 0) return byX;
            int byY = Integer.compare(y, other.y);
            return byY != 0 ? byY : Integer.compare(z, other.z);
        }
    }

    public record ChunkCell(int x, int z) implements Comparable<ChunkCell> {
        @Override
        public int compareTo(ChunkCell other) {
            int byX = Integer.compare(x, other.x);
            return byX != 0 ? byX : Integer.compare(z, other.z);
        }
    }

    public record Limits(
            int maxChunks,
            int maxVoxels,
            int maxHeight,
            int maxSpaces,
            long maxBoundingVolume
    ) {
        public Limits {
            if (maxChunks < 1 || maxVoxels < 1 || maxHeight < 1 || maxSpaces < 1
                    || maxBoundingVolume < 1) {
                throw new IllegalArgumentException("All hierarchy scan limits must be positive");
            }
        }
    }

    public record SpaceNode(
            String spaceId,
            Set<Cell> cells,
            Integer accessDepth,
            String parentSpaceId,
            String parentPortalId
    ) {
        public SpaceNode {
            cells = immutableSortedSet(cells);
        }
    }

    public record PortalNode(
            String portalId,
            Set<Cell> blocks,
            Set<String> materials,
            List<String> connectedSpaceIds,
            boolean exterior,
            PortalType type
    ) {
        public PortalNode {
            blocks = immutableSortedSet(blocks);
            materials = immutableSortedSet(materials);
            connectedSpaceIds = List.copyOf(connectedSpaceIds);
        }
    }

    public record Result(
            Status status,
            List<String> reasons,
            String rootSpaceId,
            List<SpaceNode> spaces,
            List<PortalNode> portals,
            Set<ChunkCell> encounteredChunks
    ) {
        public Result {
            reasons = List.copyOf(reasons);
            spaces = List.copyOf(spaces);
            portals = List.copyOf(portals);
            encounteredChunks = immutableSortedSet(encounteredChunks);
        }

        public boolean ready() {
            return status == Status.READY;
        }

        public Set<Cell> allCells() {
            TreeSet<Cell> all = new TreeSet<>();
            for (SpaceNode space : spaces) {
                all.addAll(space.cells());
            }
            return Collections.unmodifiableSet(new LinkedHashSet<>(all));
        }

        public int rootCellCount() {
            return spaces.stream()
                    .filter(space -> space.spaceId().equals(rootSpaceId))
                    .findFirst().map(space -> space.cells().size()).orElse(0);
        }

        public int maxAccessDepth() {
            return spaces.stream().map(SpaceNode::accessDepth).filter(java.util.Objects::nonNull)
                    .max(Integer::compareTo).orElse(0);
        }

        public long portalCount(PortalType type) {
            return portals.stream().filter(portal -> portal.type() == type).count();
        }

        /** Stable checksum for determinism regression tests and diagnostics. */
        public String checksum() {
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                update(digest, ALGORITHM_VERSION);
                update(digest, status.name());
                for (SpaceNode space : spaces.stream()
                        .sorted(Comparator.comparing(SpaceNode::spaceId)).toList()) {
                    update(digest, "S", space.spaceId(), space.accessDepth(),
                            space.parentSpaceId(), space.parentPortalId());
                    for (Cell cell : space.cells()) {
                        updateInt(digest, cell.x());
                        updateInt(digest, cell.y());
                        updateInt(digest, cell.z());
                    }
                }
                for (PortalNode portal : portals.stream()
                        .sorted(Comparator.comparing(PortalNode::portalId)).toList()) {
                    update(digest, "P", portal.portalId(), portal.type().name(), portal.exterior());
                    for (String id : portal.connectedSpaceIds()) update(digest, id);
                    for (Cell cell : portal.blocks()) {
                        updateInt(digest, cell.x());
                        updateInt(digest, cell.y());
                        updateInt(digest, cell.z());
                    }
                    for (String material : portal.materials()) update(digest, material);
                }
                return HexFormat.of().formatHex(digest.digest());
            } catch (Exception e) {
                throw new IllegalStateException("Hierarchy checksum failed", e);
            }
        }
    }

    public static Result scan(VoxelSource source, Cell seed, Limits limits) {
        ComponentScan rootScan = scanAirComponent(
                source, seed, limits.maxChunks(), limits.maxVoxels(), limits.maxHeight());
        if (rootScan.status != Status.READY) {
            return new Result(rootScan.status,
                    rootScan.reason == null ? List.of() : List.of(rootScan.reason),
                    "space-0001", List.of(), List.of(), rootScan.encounteredChunks);
        }

        MutableSpace root = new MutableSpace("space-0001", rootScan.cells, rootScan.boundary);
        List<MutableSpace> spaces = new ArrayList<>();
        spaces.add(root);
        Map<String, MutableSpace> spaceById = new HashMap<>();
        spaceById.put(root.id, root);
        Map<Cell, String> cellToSpace = new HashMap<>();
        for (Cell cell : root.cells) cellToSpace.put(cell, root.id);

        Set<Cell> outsideCells = new HashSet<>();
        Set<Cell> unresolvedCandidates = new HashSet<>();
        Map<DoorKey, MutableDoorUnit> doorUnits = new TreeMap<>();
        Set<ChunkCell> encounteredChunks = new TreeSet<>(rootScan.encounteredChunks);
        Status hierarchyStatus = Status.READY;
        List<String> reasons = new ArrayList<>();

        int processingIndex = 0;
        while (processingIndex < spaces.size()) {
            MutableSpace space = spaces.get(processingIndex++);
            Map<DoorKey, ExpandedUnit> componentUnits = new TreeMap<>();
            for (Map.Entry<Cell, String> boundary : space.boundary.entrySet()) {
                if (!isPortalMaterial(boundary.getValue())) continue;
                ExpandedUnit expanded = expandedDoorUnit(source, boundary.getKey(), boundary.getValue());
                componentUnits.computeIfAbsent(expanded.key, ignored -> new ExpandedUnit(expanded.key))
                        .merge(expanded);
            }

            for (Map.Entry<DoorKey, ExpandedUnit> entry : componentUnits.entrySet()) {
                ExpandedUnit expanded = entry.getValue();
                MutableDoorUnit unit = doorUnits.computeIfAbsent(entry.getKey(), ignored -> new MutableDoorUnit());
                unit.blocks.addAll(expanded.blocks);
                unit.materials.addAll(expanded.materials);
                unit.adjacentSpaceIds.add(space.id);

                Set<Cell> candidates = new TreeSet<>();
                for (Cell block : unit.blocks) {
                    String material = source.materialAt(block);
                    if (material == null) continue;
                    for (int[] direction : portalCandidateDirections(material)) {
                        Cell candidate = block.moved(direction);
                        if (candidate.y() < source.minY() || candidate.y() >= source.maxYExclusive()) {
                            unit.exterior = true;
                            continue;
                        }
                        if (isAir(source.materialAt(candidate))) candidates.add(candidate);
                    }
                }

                for (Cell candidate : candidates) {
                    String existingSpace = cellToSpace.get(candidate);
                    if (existingSpace != null) {
                        unit.adjacentSpaceIds.add(existingSpace);
                        continue;
                    }
                    if (outsideCells.contains(candidate)) {
                        unit.exterior = true;
                        continue;
                    }
                    if (unresolvedCandidates.contains(candidate)) continue;
                    if (spaces.size() >= limits.maxSpaces()) {
                        hierarchyStatus = higherSeverity(hierarchyStatus, Status.TOO_LARGE);
                        addReason(reasons, "Hierarchy exceeds " + limits.maxSpaces() + " spaces");
                        unresolvedCandidates.add(candidate);
                        continue;
                    }

                    int remainingVoxels = limits.maxVoxels() - cellToSpace.size();
                    ComponentScan component = scanAirComponent(source, candidate,
                            limits.maxChunks(), remainingVoxels, limits.maxHeight());
                    Set<ChunkCell> combinedChunks = new TreeSet<>(encounteredChunks);
                    combinedChunks.addAll(component.encounteredChunks);
                    if (combinedChunks.size() > limits.maxChunks()) {
                        hierarchyStatus = higherSeverity(hierarchyStatus, Status.TOO_LARGE);
                        addReason(reasons, "Hierarchy requires more than " + limits.maxChunks() + " chunks");
                        unresolvedCandidates.addAll(component.cells);
                        unresolvedCandidates.add(candidate);
                        continue;
                    }
                    encounteredChunks = combinedChunks;

                    if (component.status == Status.OPEN_TO_OUTSIDE) {
                        unit.exterior = true;
                        outsideCells.addAll(component.cells);
                        continue;
                    }
                    if (component.status != Status.READY) {
                        hierarchyStatus = higherSeverity(hierarchyStatus, component.status);
                        addReason(reasons, component.reason == null
                                ? "Could not scan component from " + candidate : component.reason);
                        unresolvedCandidates.addAll(component.cells);
                        unresolvedCandidates.add(candidate);
                        continue;
                    }

                    String newSpaceId = "space-%04d".formatted(spaces.size() + 1);
                    MutableSpace child = new MutableSpace(newSpaceId, component.cells, component.boundary);
                    spaces.add(child);
                    spaceById.put(newSpaceId, child);
                    for (Cell cell : component.cells) cellToSpace.put(cell, newSpaceId);
                    unit.adjacentSpaceIds.add(newSpaceId);
                }
            }
        }

        List<MutableDoorUnit> units = doorUnits.values().stream()
                .sorted(Comparator.comparing(MutableDoorUnit::firstBlock)).toList();
        int[] parents = new int[units.size()];
        for (int i = 0; i < parents.length; i++) parents[i] = i;
        for (int left = 0; left < units.size(); left++) {
            for (int right = left + 1; right < units.size(); right++) {
                if (shouldMerge(units.get(left), units.get(right))) union(parents, left, right);
            }
        }

        Map<Integer, MutableDoorUnit> merged = new TreeMap<>();
        for (int i = 0; i < units.size(); i++) {
            MutableDoorUnit target = merged.computeIfAbsent(find(parents, i), ignored -> new MutableDoorUnit());
            target.merge(units.get(i));
        }

        List<PortalNode> portals = new ArrayList<>();
        List<MutableDoorUnit> mergedUnits = merged.values().stream()
                .sorted(Comparator.comparing(MutableDoorUnit::firstBlock)).toList();
        for (MutableDoorUnit unit : mergedUnits) {
            List<String> connected = List.copyOf(unit.adjacentSpaceIds);
            PortalType type = unit.exterior
                    ? PortalType.EXTERIOR
                    : connected.size() >= 2 ? PortalType.INTERSPACE : PortalType.BLOCKED_OR_DECORATIVE;
            portals.add(new PortalNode("portal-%04d".formatted(portals.size() + 1),
                    unit.blocks, unit.materials, connected, unit.exterior, type));
        }

        Map<String, List<PortalNode>> adjacency = new TreeMap<>();
        for (MutableSpace space : spaces) adjacency.put(space.id, new ArrayList<>());
        for (PortalNode portal : portals) {
            for (String spaceId : portal.connectedSpaceIds()) {
                List<PortalNode> edges = adjacency.get(spaceId);
                if (edges != null) edges.add(portal);
            }
        }
        root.accessDepth = 0;
        ArrayDeque<String> hierarchyQueue = new ArrayDeque<>();
        hierarchyQueue.add(root.id);
        while (!hierarchyQueue.isEmpty()) {
            String currentId = hierarchyQueue.removeFirst();
            MutableSpace current = spaceById.get(currentId);
            List<PortalNode> edges = adjacency.get(currentId);
            edges.sort(Comparator.comparing(PortalNode::portalId));
            for (PortalNode portal : edges) {
                for (String neighborId : portal.connectedSpaceIds()) {
                    if (neighborId.equals(currentId)) continue;
                    MutableSpace neighbor = spaceById.get(neighborId);
                    if (neighbor.accessDepth == null) {
                        neighbor.accessDepth = current.accessDepth + 1;
                        neighbor.parentSpaceId = currentId;
                        neighbor.parentPortalId = portal.portalId();
                        hierarchyQueue.add(neighborId);
                    }
                }
            }
        }

        for (MutableSpace space : spaces) {
            if (space.accessDepth == null) {
                hierarchyStatus = higherSeverity(hierarchyStatus, Status.INCOMPLETE);
                addReason(reasons, space.id + " is not reachable from the root portal graph");
            }
        }

        long boundingVolume = boundingVolume(cellToSpace.keySet());
        if (boundingVolume > limits.maxBoundingVolume()) {
            hierarchyStatus = higherSeverity(hierarchyStatus, Status.TOO_LARGE);
            addReason(reasons, "Hierarchy bounding volume " + boundingVolume
                    + " exceeds " + limits.maxBoundingVolume());
        }

        List<SpaceNode> immutableSpaces = spaces.stream()
                .map(space -> new SpaceNode(space.id, space.cells, space.accessDepth,
                        space.parentSpaceId, space.parentPortalId))
                .toList();
        return new Result(hierarchyStatus, reasons, root.id, immutableSpaces, portals, encounteredChunks);
    }

    public static boolean isAir(String material) {
        String name = materialName(material);
        return name.equals("air") || name.equals("cave_air") || name.equals("void_air");
    }

    public static boolean isPortalMaterial(String material) {
        String name = materialName(material);
        return name.endsWith("_door") || name.endsWith("_trapdoor") || name.endsWith("_fence_gate");
    }

    private static ComponentScan scanAirComponent(VoxelSource source, Cell seed, int maxChunks,
                                                   int maxVoxels, int maxHeight) {
        if (maxVoxels <= 0) {
            return ComponentScan.failure(Status.TOO_LARGE, "No total voxel budget remains");
        }
        if (seed.y() < source.minY() || seed.y() >= source.maxYExclusive()) {
            return ComponentScan.failure(Status.FAILED, "Component seed Y is outside world height");
        }

        int worldHeight = source.maxYExclusive() - source.minY();
        int allowedMinY;
        int allowedMaxY;
        if (maxHeight >= worldHeight) {
            allowedMinY = source.minY();
            allowedMaxY = source.maxYExclusive() - 1;
        } else {
            allowedMinY = Math.max(source.minY(), seed.y() - maxHeight / 2);
            allowedMaxY = allowedMinY + maxHeight - 1;
            if (allowedMaxY >= source.maxYExclusive()) {
                allowedMaxY = source.maxYExclusive() - 1;
                allowedMinY = allowedMaxY - maxHeight + 1;
            }
        }

        ChunkCell seedChunk = seed.chunk();
        String seedMaterial = source.materialAt(seed);
        if (seedMaterial == null) {
            return new ComponentScan(Status.INCOMPLETE, "Component seed chunk is unavailable",
                    Set.of(), Map.of(), Set.of(seedChunk), Set.of(seedChunk));
        }
        if (!isAir(seedMaterial)) {
            return new ComponentScan(Status.FAILED, "Component seed is " + seedMaterial + ", not air",
                    Set.of(), Map.of(), Set.of(seedChunk), Set.of());
        }
        Integer seedHighest = source.highestNonAirY(seed.x(), seed.z());
        if (seedHighest == null) {
            return new ComponentScan(Status.INCOMPLETE, "Cannot determine component sky exposure",
                    Set.of(), Map.of(), Set.of(seedChunk), Set.of(seedChunk));
        }
        if (seed.y() > seedHighest) {
            return new ComponentScan(Status.OPEN_TO_OUTSIDE, "Component seed is open to the sky",
                    Set.of(seed), Map.of(), Set.of(seedChunk), Set.of());
        }

        Set<Cell> visited = new HashSet<>();
        Map<Cell, String> boundary = new TreeMap<>();
        Set<ChunkCell> encountered = new TreeSet<>();
        Set<ChunkCell> missing = new TreeSet<>();
        ArrayDeque<Cell> queue = new ArrayDeque<>();
        visited.add(seed);
        encountered.add(seedChunk);
        queue.add(seed);

        while (!queue.isEmpty()) {
            Cell current = queue.removeFirst();
            for (int[] direction : DIRECTIONS) {
                Cell candidate = current.moved(direction);
                if (visited.contains(candidate)) continue;
                if (candidate.y() < source.minY() || candidate.y() >= source.maxYExclusive()) {
                    return new ComponentScan(Status.OPEN_TO_OUTSIDE,
                            "Component touches the world vertical boundary",
                            visited, boundary, encountered, missing);
                }
                ChunkCell chunk = candidate.chunk();
                encountered.add(chunk);
                if (encountered.size() > maxChunks) {
                    return new ComponentScan(Status.TOO_LARGE,
                            "Component requires more than " + maxChunks + " chunks",
                            visited, boundary, encountered, missing);
                }
                String material = source.materialAt(candidate);
                if (material == null) {
                    missing.add(chunk);
                    continue;
                }
                if (candidate.y() < allowedMinY || candidate.y() > allowedMaxY) {
                    if (isAir(material)) {
                        return new ComponentScan(Status.TOO_LARGE,
                                "Component exceeds configured height " + maxHeight,
                                visited, boundary, encountered, missing);
                    }
                    boundary.putIfAbsent(candidate, normalizeMaterial(material));
                    continue;
                }
                if (!isAir(material)) {
                    boundary.putIfAbsent(candidate, normalizeMaterial(material));
                    continue;
                }
                Integer highest = source.highestNonAirY(candidate.x(), candidate.z());
                if (highest == null) {
                    missing.add(chunk);
                    continue;
                }
                if (candidate.y() > highest) {
                    return new ComponentScan(Status.OPEN_TO_OUTSIDE,
                            "Component is open to the sky at " + candidate,
                            visited, boundary, encountered, missing);
                }
                if (visited.size() >= maxVoxels) {
                    return new ComponentScan(Status.TOO_LARGE,
                            "Component exceeds remaining limit of " + maxVoxels + " cells",
                            visited, boundary, encountered, missing);
                }
                visited.add(candidate);
                queue.add(candidate);
            }
        }

        if (!missing.isEmpty()) {
            return new ComponentScan(Status.INCOMPLETE,
                    "Component reaches unavailable chunks: " + missing,
                    visited, boundary, encountered, missing);
        }
        return new ComponentScan(Status.READY, null, visited, boundary, encountered, missing);
    }

    private static ExpandedUnit expandedDoorUnit(VoxelSource source, Cell position, String material) {
        String normalized = normalizeMaterial(material);
        String family = portalFamily(normalized);
        Set<Cell> blocks = new TreeSet<>();
        blocks.add(position);
        if (family.equals("door")) {
            for (int offset : new int[]{-1, 1}) {
                Cell neighbor = new Cell(position.x(), position.y() + offset, position.z());
                if (neighbor.y() >= source.minY() && neighbor.y() < source.maxYExclusive()
                        && normalized.equals(normalizeMaterial(source.materialAt(neighbor)))) {
                    blocks.add(neighbor);
                }
            }
        }
        int minY = blocks.stream().mapToInt(Cell::y).min().orElse(position.y());
        int maxY = blocks.stream().mapToInt(Cell::y).max().orElse(position.y());
        DoorKey key = new DoorKey(family, normalized, position.x(), position.z(), minY, maxY);
        ExpandedUnit result = new ExpandedUnit(key);
        result.blocks.addAll(blocks);
        result.materials.add(normalized);
        return result;
    }

    private static int[][] portalCandidateDirections(String material) {
        return portalFamily(material).equals("trapdoor") ? VERTICAL_DIRECTIONS : HORIZONTAL_DIRECTIONS;
    }

    private static String portalFamily(String material) {
        String name = materialName(material);
        if (name.endsWith("_trapdoor")) return "trapdoor";
        if (name.endsWith("_fence_gate")) return "fence_gate";
        return "door";
    }

    private static boolean shouldMerge(MutableDoorUnit left, MutableDoorUnit right) {
        if (left.exterior != right.exterior
                || !left.adjacentSpaceIds.equals(right.adjacentSpaceIds)
                || left.adjacentSpaceIds.isEmpty()) {
            return false;
        }
        Set<String> leftFamilies = new TreeSet<>();
        for (String material : left.materials) leftFamilies.add(portalFamily(material));
        Set<String> rightFamilies = new TreeSet<>();
        for (String material : right.materials) rightFamilies.add(portalFamily(material));
        if (!leftFamilies.equals(rightFamilies)) return false;

        boolean adjacent = false;
        outer:
        for (Cell leftBlock : left.blocks) {
            for (Cell rightBlock : right.blocks) {
                if (Math.abs(leftBlock.x() - rightBlock.x())
                        + Math.abs(leftBlock.z() - rightBlock.z()) == 1) {
                    adjacent = true;
                    break outer;
                }
            }
        }
        if (!adjacent) return false;
        Set<Integer> leftYs = new HashSet<>();
        for (Cell block : left.blocks) leftYs.add(block.y());
        return right.blocks.stream().anyMatch(block -> leftYs.contains(block.y()));
    }

    private static int find(int[] parents, int index) {
        while (parents[index] != index) {
            parents[index] = parents[parents[index]];
            index = parents[index];
        }
        return index;
    }

    private static void union(int[] parents, int left, int right) {
        int leftRoot = find(parents, left);
        int rightRoot = find(parents, right);
        if (leftRoot != rightRoot) parents[rightRoot] = leftRoot;
    }

    private static Status higherSeverity(Status current, Status candidate) {
        return severity(candidate) > severity(current) ? candidate : current;
    }

    private static int severity(Status status) {
        return switch (status) {
            case READY -> 0;
            case INCOMPLETE -> 1;
            case TOO_LARGE -> 2;
            case OPEN_TO_OUTSIDE -> 3;
            case FAILED -> 4;
        };
    }

    private static long boundingVolume(Collection<Cell> cells) {
        if (cells.isEmpty()) return 0L;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Cell cell : cells) {
            minX = Math.min(minX, cell.x());
            minY = Math.min(minY, cell.y());
            minZ = Math.min(minZ, cell.z());
            maxX = Math.max(maxX, cell.x());
            maxY = Math.max(maxY, cell.y());
            maxZ = Math.max(maxZ, cell.z());
        }
        return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
    }

    private static String normalizeMaterial(String material) {
        return material == null ? "" : material.toLowerCase(java.util.Locale.ROOT);
    }

    private static String materialName(String material) {
        String normalized = normalizeMaterial(material);
        int colon = normalized.indexOf(':');
        return colon >= 0 ? normalized.substring(colon + 1) : normalized;
    }

    private static void addReason(List<String> reasons, String reason) {
        if (!reasons.contains(reason)) reasons.add(reason);
    }

    private static <T extends Comparable<? super T>> Set<T> immutableSortedSet(Collection<T> values) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(new TreeSet<>(values)));
    }

    private static void update(MessageDigest digest, Object... values) {
        for (Object value : values) {
            byte[] bytes = String.valueOf(value).getBytes(StandardCharsets.UTF_8);
            updateInt(digest, bytes.length);
            digest.update(bytes);
        }
    }

    private static void updateInt(MessageDigest digest, int value) {
        digest.update((byte) (value >>> 24));
        digest.update((byte) (value >>> 16));
        digest.update((byte) (value >>> 8));
        digest.update((byte) value);
    }

    private record ComponentScan(
            Status status,
            String reason,
            Set<Cell> cells,
            Map<Cell, String> boundary,
            Set<ChunkCell> encounteredChunks,
            Set<ChunkCell> missingChunks
    ) {
        static ComponentScan failure(Status status, String reason) {
            return new ComponentScan(status, reason, Set.of(), Map.of(), Set.of(), Set.of());
        }
    }

    private static final class MutableSpace {
        private final String id;
        private final Set<Cell> cells;
        private final Map<Cell, String> boundary;
        private Integer accessDepth;
        private String parentSpaceId;
        private String parentPortalId;

        private MutableSpace(String id, Collection<Cell> cells, Map<Cell, String> boundary) {
            this.id = id;
            this.cells = new TreeSet<>(cells);
            this.boundary = new TreeMap<>(boundary);
        }
    }

    private record DoorKey(
            String family,
            String material,
            int x,
            int z,
            int minY,
            int maxY
    ) implements Comparable<DoorKey> {
        @Override
        public int compareTo(DoorKey other) {
            int result = family.compareTo(other.family);
            if (result != 0) return result;
            result = material.compareTo(other.material);
            if (result != 0) return result;
            result = Integer.compare(x, other.x);
            if (result != 0) return result;
            result = Integer.compare(z, other.z);
            if (result != 0) return result;
            result = Integer.compare(minY, other.minY);
            return result != 0 ? result : Integer.compare(maxY, other.maxY);
        }
    }

    private static final class ExpandedUnit {
        private final DoorKey key;
        private final Set<Cell> blocks = new TreeSet<>();
        private final Set<String> materials = new TreeSet<>();

        private ExpandedUnit(DoorKey key) {
            this.key = key;
        }

        private void merge(ExpandedUnit other) {
            blocks.addAll(other.blocks);
            materials.addAll(other.materials);
        }
    }

    private static final class MutableDoorUnit {
        private final Set<Cell> blocks = new TreeSet<>();
        private final Set<String> materials = new TreeSet<>();
        private final Set<String> adjacentSpaceIds = new TreeSet<>();
        private boolean exterior;

        private Cell firstBlock() {
            return blocks.iterator().next();
        }

        private void merge(MutableDoorUnit other) {
            blocks.addAll(other.blocks);
            materials.addAll(other.materials);
            adjacentSpaceIds.addAll(other.adjacentSpaceIds);
            exterior |= other.exterior;
        }
    }
}
