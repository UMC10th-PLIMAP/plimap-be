package com.example.plimap.domain.home.service;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

// 인스타그램 캡션을 타이틀(HM-05 타이틀 추출 규칙), 본문, 해시태그(HM-05-01)로 나눈다.
public final class MagazineCaptionParser {

    private static final int MAX_TITLE_LENGTH = 200;
    // 인스타그램 줄 간격용으로 쓰는 보이지 않는 문자
    private static final Pattern INVISIBLE = Pattern.compile("[\\x{2800}\\x{3164}\\x{200B}]");
    private static final Pattern SEPARATOR_ONLY = Pattern.compile("[-—–.·_\\s]*");
    // '- 문구'처럼 구분선과 문구를 한 줄에 쓴 캡션도 받는다. '-10도'의 음수 부호는 남긴다.
    private static final Pattern LEADING_DASH = Pattern.compile("^-(?!\\d)\\s*");
    private static final Pattern LEADING_EMOJI =
            Pattern.compile("^(?:[0-9#*]\\x{FE0F}?\\x{20E3}|[\\p{So}\\p{Sk}\\x{FE0F}\\x{200D}\\s])+");

    // '#존박#맥날랩'처럼 붙여 쓴 태그도 한 번에 잡는다. 인스타그램처럼 숫자만 있는 '#1'은 태그로 보지 않고, 링크에 든 '#abc'도 뺀다.
    private static final Pattern HASHTAGS =
            Pattern.compile("[ \\t]*(?=#)(?<![\\p{L}\\p{N}_&/])(?<!https?://\\S{0,500})(?:#(?=\\p{N}*[\\p{L}_])[\\p{L}\\p{M}\\p{N}_]+)+");

    private MagazineCaptionParser() {
    }

    // 빈 줄·구분선·이모지만 있는 줄을 건너뛴 첫 문구. 문구 줄이 없으면 null
    public static String title(String caption) {
        return caption == null ? null : caption.lines()
                .map(MagazineCaptionParser::titleOf)
                .filter(title -> !title.isEmpty())
                .findFirst()
                .map(MagazineCaptionParser::truncate)
                .orElse(null);
    }

    // 타이틀 줄까지와 해시태그를 뺀 나머지. 줄바꿈과 이모지는 그대로 두고, 앞뒤 빈 줄만 지운다.
    public static String body(String caption) {
        if (caption == null) {
            return "";
        }
        List<String> lines = caption.lines()
                .dropWhile(line -> titleOf(line).isEmpty())
                .skip(1)
                .map(MagazineCaptionParser::removeHashtags)
                .flatMap(Optional::stream)
                .toList();
        int start = 0;
        int end = lines.size();
        while (start < end && isBlank(lines.get(start))) {
            start++;
        }
        while (end > start && isBlank(lines.get(end - 1))) {
            end--;
        }
        return String.join("\n", lines.subList(start, end));
    }

    // 적힌 순서대로, '#' 없이. 같은 태그는 한 번만 담는다.
    public static List<String> hashtags(String caption) {
        return caption == null ? List.of() : HASHTAGS.matcher(caption).results()
                .flatMap(run -> Arrays.stream(run.group().split("#")))
                .filter(tag -> !tag.isBlank())
                .distinct()
                .toList();
    }

    // 문구가 없는 줄이면 빈 문자열
    private static String titleOf(String rawLine) {
        String line = INVISIBLE.matcher(rawLine).replaceAll(" ").strip();
        if (SEPARATOR_ONLY.matcher(line).matches()) {
            return "";
        }
        return LEADING_EMOJI.matcher(LEADING_DASH.matcher(line).replaceFirst("")).replaceFirst("").strip();
    }

    // 해시태그만 있던 줄은 통째로 뺀다(empty).
    private static Optional<String> removeHashtags(String line) {
        String removed = HASHTAGS.matcher(line).replaceAll("");
        if (removed.equals(line)) {
            return Optional.of(line);
        }
        return isBlank(removed) ? Optional.empty() : Optional.of(removed.strip());
    }

    private static boolean isBlank(String line) {
        return INVISIBLE.matcher(line).replaceAll(" ").isBlank();
    }

    // 이모지(서로게이트 쌍)가 반으로 잘리지 않도록 코드 포인트 단위로 자른다.
    private static String truncate(String title) {
        return title.codePointCount(0, title.length()) <= MAX_TITLE_LENGTH
                ? title : title.substring(0, title.offsetByCodePoints(0, MAX_TITLE_LENGTH));
    }
}
