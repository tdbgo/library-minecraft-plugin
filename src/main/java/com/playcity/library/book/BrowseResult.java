package com.playcity.library.book;

import java.util.List;

/**
 * GUI 브라우저 한 페이지의 조회 결과.
 *
 * @param libraryName 소장 범위로 제한할 도서관(null이면 전체 카탈로그)
 * @param category 현재 필터(null이면 전체)
 * @param page     0-based 페이지 번호
 * @param books    이 페이지에 표시할 책들
 * @param categories 존재하는 카테고리 목록(필터 순환용)
 * @param hasNext  다음 페이지 존재 여부
 */
public record BrowseResult(
        String libraryName,
        String category,
        int page,
        List<Book> books,
        List<String> categories,
        boolean hasNext
) {
}
