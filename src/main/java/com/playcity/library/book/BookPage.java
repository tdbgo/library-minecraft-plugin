package com.playcity.library.book;

/** 책의 한 페이지. content는 Minecraft 색코드/개행을 포함한 원문. */
public record BookPage(int pageNo, String content) {
    public BookPage {
        if (content == null) {
            content = "";
        }
    }
}
