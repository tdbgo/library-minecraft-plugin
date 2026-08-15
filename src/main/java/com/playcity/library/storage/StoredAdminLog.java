package com.playcity.library.storage;

import java.time.Instant;

/** 마이그레이션용 감사 로그 레코드. */
public record StoredAdminLog(
        long id,
        String action,
        String isbn,
        String actor,
        String source,
        String detail,
        Instant actedAt
) {
}
