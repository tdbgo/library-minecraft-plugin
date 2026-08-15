package com.playcity.library.book;

/** 책의 공개 상태. */
public enum BookStatus {
    /** 정상 발행되어 열람 가능. */
    PUBLISHED,
    /** 관리자가 검열로 비활성화(열람 불가, 원본은 보존). */
    DISABLED,
    /** 초안(발행 전). */
    DRAFT;

    public static BookStatus parse(String raw) {
        if (raw == null) {
            return PUBLISHED;
        }
        try {
            return BookStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return PUBLISHED;
        }
    }
}
