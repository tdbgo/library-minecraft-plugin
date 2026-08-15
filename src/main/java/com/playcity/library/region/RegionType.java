package com.playcity.library.region;

/** 도서관 영역 판정 방식. */
public enum RegionType {
    /** 고정 직육면체(AABB) 경계. */
    AABB,
    /** 기준점과 문 포털로 연결된 중립 내부 공간 계층. */
    BUILDING;

    public static RegionType parse(String raw) {
        if (raw == null) {
            return AABB;
        }
        try {
            return RegionType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return AABB;
        }
    }
}
