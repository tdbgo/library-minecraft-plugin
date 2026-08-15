package com.playcity.library.book;

/**
 * ISBN 포맷 유틸. 예: prefix="LIB-", padWidth=6, seq=42 -> "LIB-000042".
 * 값 자체는 문자열로 다루며, 이 클래스는 포맷/검증만 담당한다.
 */
public final class Isbn {

    private final String prefix;
    private final int padWidth;

    public Isbn(String prefix, int padWidth) {
        this.prefix = prefix == null ? "LIB-" : prefix;
        this.padWidth = Math.max(1, padWidth);
    }

    /** 시퀀스 번호로 ISBN 문자열을 만든다. */
    public String format(long seq) {
        return prefix + padLeft(Long.toString(seq), padWidth);
    }

    /** 형식이 이 설정과 맞는지 대략 검증한다(신뢰 판단은 DB 조회로 확정). */
    public boolean looksValid(String isbn) {
        if (isbn == null || !isbn.startsWith(prefix)) {
            return false;
        }
        String num = isbn.substring(prefix.length());
        if (num.isEmpty()) {
            return false;
        }
        for (int i = 0; i < num.length(); i++) {
            if (!Character.isDigit(num.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static String padLeft(String s, int width) {
        if (s.length() >= width) {
            return s;
        }
        StringBuilder sb = new StringBuilder(width);
        for (int i = s.length(); i < width; i++) {
            sb.append('0');
        }
        return sb.append(s).toString();
    }
}
