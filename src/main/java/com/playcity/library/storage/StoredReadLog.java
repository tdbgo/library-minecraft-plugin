package com.playcity.library.storage;

import java.time.Instant;
import java.util.UUID;

/** 마이그레이션용 열람 로그 레코드. */
public record StoredReadLog(
        long id,
        String isbn,
        UUID readerUuid,
        String library,
        Instant readAt
) {
}
