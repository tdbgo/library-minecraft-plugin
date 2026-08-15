package com.playcity.library.book;

/** {@code /lib info} 응답: 책 메타 + 누적 열람 수. */
public record BookInfo(Book book, long reads) {
}
