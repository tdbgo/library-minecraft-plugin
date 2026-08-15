package com.playcity.library.region;

/**
 * 블록 좌표(x,y,z)를 long 하나로 패킹한다. 밀폐 공간 판정/멤버십 조회의 집합 키로 사용.
 *
 * <p>동일 좌표는 항상 동일 키로 매핑되므로 포함 판정에 안전하다. 음수 좌표는 하위 비트만
 * 취하지만, 한 건물 내에서 충돌하려면 2^26(x,z)/2^12(y)만큼 떨어져야 하므로 실질적으로 무해하다.
 */
public final class BlockKey {

    private BlockKey() {
    }

    public static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38)
                | ((long) (y & 0xFFF) << 26)
                | (long) (z & 0x3FFFFFF);
    }
}
