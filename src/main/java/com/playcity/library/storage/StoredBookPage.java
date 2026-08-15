package com.playcity.library.storage;

import java.time.Instant;
import java.util.UUID;

/** 마이그레이션용 전체 책 페이지 레코드. */
public record StoredBookPage(
        String isbn,
        int version,
        int pageNo,
        String content,
        UUID editorUuid,
        Instant editedAt
) {
}
