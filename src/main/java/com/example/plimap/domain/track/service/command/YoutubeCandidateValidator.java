package com.example.plimap.domain.track.service.command;

import com.example.plimap.domain.track.dto.TrackMetadataCache;
import com.example.plimap.global.external.youtube.dto.YoutubeSearchResponse;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

public final class YoutubeCandidateValidator {

    private static final String WORD_CHARACTERS = "\\p{L}\\p{N}\\p{M}";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern ANNOTATION = Pattern.compile(
            "\\(([^()]*)\\)|\\[([^\\[\\]]*)\\]| [-–—|] (.*)"
    );
    private static final Pattern BRACKET = Pattern.compile("\\(([^()]*)\\)|\\[([^\\[\\]]*)\\]");
    private static final Pattern VERSION = bounded("instrumental|inst|cover|remix|sped up|live clip|live");
    private static final Pattern VIDEO_TYPE = bounded("full album|playlist");

    private YoutubeCandidateValidator() {
    }

    public static boolean matches(TrackMetadataCache metadata, YoutubeSearchResponse.Item candidate) {
        if (candidate == null || candidate.id() == null
                || candidate.id().videoId() == null || candidate.id().videoId().isBlank()
                || candidate.snippet() == null) {
            return false;
        }

        String title = normalize(metadata.title());
        String artist = normalize(metadata.artistName());
        String videoTitle = normalize(candidate.snippet().title());
        if (title.isEmpty() || artist.isEmpty()) {
            return false;
        }
        List<TextRange> titleRanges = findTitleRanges(videoTitle, title);
        if (titleRanges.isEmpty()) {
            return false;
        }

        Pattern artistPattern = bounded(Pattern.quote(artist));
        if (!artistPattern.matcher(videoTitle).find()
                && !artistPattern.matcher(normalize(candidate.snippet().channelTitle())).find()) {
            return false;
        }

        List<TextRange> protectedRanges = findProtectedRanges(videoTitle, titleRanges);
        Set<String> selectedVersions = findVersions(title, List.of(), title.length());
        // 원래 판별 영역과 경계를 유지하면서 실제 제목에 완전히 포함된 키워드만 보호함
        Set<String> videoVersions = new HashSet<>(selectedVersions);
        videoVersions.addAll(findVersions(videoTitle, protectedRanges, titleRanges.getFirst().end()));
        return selectedVersions.equals(videoVersions)
                && findKeywords(videoTitle, VIDEO_TYPE, protectedRanges).isEmpty();
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String decoded = HtmlUtils.htmlUnescape(value);
        String normalized = Normalizer.normalize(decoded, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        return WHITESPACE.matcher(normalized).replaceAll(" ").strip();
    }

    private static Set<String> findVersions(String title, List<TextRange> protectedRanges, int titleEnd) {
        Set<String> keywords = findKeywords(title, VERSION, protectedRanges);
        if (titleEnd < title.length()) {
            // 문자열을 자르지 않고 제목 끝과 키워드 사이의 원래 단어 경계를 유지
            Matcher suffixVersions = VERSION.matcher(title);
            while (suffixVersions.find()) {
                if (suffixVersions.start() >= titleEnd
                        && !isProtected(protectedRanges, suffixVersions.start(), suffixVersions.end())) {
                    keywords.add(suffixVersions.group());
                }
            }
        }
        Set<String> versions = new HashSet<>();
        for (String version : keywords) {
            versions.add(switch (version) {
                case "inst" -> "instrumental";
                case "live clip" -> "live";
                default -> version;
            });
        }
        return versions;
    }

    private static Set<String> findKeywords(String title, Pattern pattern, List<TextRange> protectedRanges) {
        Set<String> result = new HashSet<>();
        Matcher annotations = ANNOTATION.matcher(title);
        while (annotations.find()) {
            int group = annotationGroup(annotations);
            Matcher keywords = pattern.matcher(annotations.group(group));
            while (keywords.find()) {
                int start = annotations.start(group) + keywords.start();
                int end = annotations.start(group) + keywords.end();
                if (!isProtected(protectedRanges, start, end)) {
                    result.add(keywords.group());
                }
            }
        }
        return result;
    }

    private static List<TextRange> findTitleRanges(String text, String title) {
        List<TextRange> ranges = new ArrayList<>();
        Matcher titles = bounded(Pattern.quote(title)).matcher(text);
        int from = 0;
        while (titles.find(from)) {
            ranges.add(new TextRange(titles.start(), titles.end()));
            from = titles.start() + 1;
        }
        return ranges;
    }

    private static List<TextRange> findProtectedRanges(String text, List<TextRange> titleRanges) {
        List<TextRange> bracketRanges = new ArrayList<>();
        // 구분자 뒤 접미부에 포함된 괄호도 독립적으로 확인함
        Matcher brackets = BRACKET.matcher(text);
        while (brackets.find()) {
            int group = annotationGroup(brackets);
            bracketRanges.add(new TextRange(brackets.start(group), brackets.end(group)));
        }
        List<TextRange> outsideRanges = titleRanges.stream()
                .filter(range -> !isProtected(bracketRanges, range.start(), range.end()))
                .toList();
        // 괄호 안에만 제목이 있으면 보호하며, 선택 제목 자체의 괄호는 전체 제목에 포함시킴
        return outsideRanges.isEmpty() ? titleRanges : outsideRanges;
    }

    private static boolean isProtected(List<TextRange> ranges, int start, int end) {
        return ranges.stream().anyMatch(range -> range.start() <= start && end <= range.end());
    }

    private record TextRange(int start, int end) {
    }

    private static int annotationGroup(Matcher matcher) {
        for (int group = 1; group <= matcher.groupCount(); group++) {
            if (matcher.group(group) != null) {
                return group;
            }
        }
        throw new IllegalStateException("판별 영역이 존재하지 않습니다.");
    }

    private static Pattern bounded(String expression) {
        return Pattern.compile("(?<![" + WORD_CHARACTERS + "])(?:" + expression
                + ")(?![" + WORD_CHARACTERS + "])");
    }
}
