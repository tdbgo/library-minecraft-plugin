package com.playcity.library.region;

import java.util.BitSet;
import java.util.List;

/**
 * 계층 판독에서 발견한 모든 내부 공간 셀의 합집합을 경계상자 기준 {@link BitSet}으로 표현한다.
 *
 * <p>{@code HashSet<Long>} 대비 메모리를 크게 절약한다(2만 칸 기준 ~1MB → ~수 KB). 멤버십은
 * 경계상자 포함 검사 후 비트 조회로 여전히 O(1). 좌표는 경계상자 오프셋으로 인덱싱:
 * {@code index = dx + dy*width + dz*width*height}.
 */
public final class BuildingMask {

    private final int minX, minY, minZ;
    private final int maxX, maxY, maxZ;
    private final int width, height;
    private final BitSet bits;
    private final int count;

    public BuildingMask(int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                        List<int[]> cells) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
        this.width = maxX - minX + 1;
        this.height = maxY - minY + 1;
        int depth = maxZ - minZ + 1;
        this.bits = new BitSet(width * height * depth);
        for (int[] c : cells) {
            bits.set(index(c[0], c[1], c[2]));
        }
        this.count = cells.size();
    }

    private int index(int x, int y, int z) {
        return (x - minX) + (y - minY) * width + (z - minZ) * width * height;
    }

    public boolean contains(int x, int y, int z) {
        if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) {
            return false;
        }
        return bits.get(index(x, y, z));
    }

    /** 내부 공기 블록 개수. */
    public int size() {
        return count;
    }

    public int minX() { return minX; }
    public int minY() { return minY; }
    public int minZ() { return minZ; }
    public int maxX() { return maxX; }
    public int maxY() { return maxY; }
    public int maxZ() { return maxZ; }
}
