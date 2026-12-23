package com.example.plimap.domain.home.service;

import java.util.regex.Pattern;

// 캡션에서 빈 줄·구분선·이모지만 있는 줄을 건너뛴 첫 문구를 타이틀로 뽑는다(HM-05 타이틀 추출 규칙).
public final class MagazineTitleParser {

    private static final int MAX_TITLE_LENGTH = 200;
    // 인스타그램 줄 간격용으로 쓰는 보이지 않는 문자
    private static final Pattern INVISIBLE = Pattern.compile("[\\x{2800}\\x{3164}\\x{200B}]");
    private static final Pattern SEPARATOR_ONLY = Pattern.compile("[-—–.·_\\s]*");
    // '- 문구'처럼 구분선과 문구를 한 줄에 쓴 캡션도 받는다. '-10도'의 음수 부호는 남긴다.
    private static final Pattern LEADING_DASH = Pattern.compile("^-(?!\\d)\\s*");
    private static final Pattern LEADING_EMOJI =
            Pattern.compile("^(?:[0-9#*]\\x{FE0F}?\\x{20E3}|[\\p{So}\\p{Sk}\\x{FE0F}\\x{200D}\\s])+");

    private MagazineTitleParser() {
    }

    // 문구 줄이 없으면 null
    public static String parse(String caption) {
        if (caption == null) {
            return null;
        }
        return caption.lines()
                .map(line -> INVISIBLE.matcher(line).replaceAll(" ").strip())
                .filter(line -> !SEPARATOR_ONLY.matcher(line).matches())
                .map(line -> LEADING_DASH.matcher(line).replaceFirst(""))
                .map(line -> LEADING_EMOJI.matcher(line).replaceFirst("").strip())
                .filter(line -> !line.isEmpty())
                .findFirst()
                .map(MagazineTitleParser::truncate)
                .orElse(null);
    }

    // 이모지(서로게이트 쌍)가 반으로 잘리지 않도록 코드 포인트 단위로 자른다.
    private static String truncate(String title) {
        return title.codePointCount(0, title.length()) <= MAX_TITLE_LENGTH
                ? title : title.substring(0, title.offsetByCodePoints(0, MAX_TITLE_LENGTH));
    }
}
