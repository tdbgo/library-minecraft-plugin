package com.playcity.library.region;

/** 서가: 특정 좌표의 서가 블록(Lectern)에 바인딩된 책(ISBN). */
public record Shelf(String world, int x, int y, int z, String isbn) {

    /** 좌표 기반 캐시 키. */
    public String key() {
        return key(world, x, y, z);
    }

    public static String key(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }
}
