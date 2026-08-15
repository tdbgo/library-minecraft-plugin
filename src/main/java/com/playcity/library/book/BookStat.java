package com.playcity.library.book;

/** 인기 도서 랭킹 항목: 책 요약 + 열람 수. */
public record BookStat(String isbn, String title, String authorName, long reads) {
}
