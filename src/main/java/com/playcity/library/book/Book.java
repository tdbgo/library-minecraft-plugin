package com.playcity.library.book;

import java.time.Instant;
import java.util.UUID;

/**
 * 책 원본 메타데이터 (불변). 페이지 내용은 {@link BookPage}로 별도 관리한다.
 */
public record Book(
        String isbn,
        String title,
        UUID authorUuid,
        String authorName,
        String category,
        int currentVersion,
        TakeoutPolicy takeout,
        BookStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public Book {
        if (isbn == null || isbn.isBlank()) {
            throw new IllegalArgumentException("isbn must not be blank");
        }
        if (title == null) {
            title = "";
        }
        if (category == null || category.isBlank()) {
            category = "general";
        }
        if (takeout == null) {
            takeout = TakeoutPolicy.ALLOW;
        }
        if (status == null) {
            status = BookStatus.PUBLISHED;
        }
    }
}
