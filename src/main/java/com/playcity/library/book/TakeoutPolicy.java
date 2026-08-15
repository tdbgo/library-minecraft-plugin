package com.playcity.library.book;

/** 반출 정책: 책을 도서관 밖으로 가져갈 수 있는지. */
public enum TakeoutPolicy {
    /** 반출 허용 — 일반 소지품처럼 소지 가능. */
    ALLOW,
    /** 열람 전용 — 도서관 영역 밖으로 나가면 소멸. */
    READ_ONLY;

    public static TakeoutPolicy parse(String raw) {
        if (raw == null) {
            return ALLOW;
        }
        String v = raw.trim().toUpperCase();
        // 사용자 편의 별칭
        if (v.equals("READONLY") || v.equals("READ-ONLY")) {
            return READ_ONLY;
        }
        try {
            return TakeoutPolicy.valueOf(v);
        } catch (IllegalArgumentException e) {
            return ALLOW;
        }
    }
}
