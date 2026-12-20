package com.example.plimap.domain.todaysong.enums;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MoodEmoji {
    SUN("sun", "행복", "2600", List.of("기쁨", "즐거움", "뿌듯")),
    BUTTERFLY("butterfly", "설렘", "1f98b", List.of("두근두근", "기대", "사랑")),
    LIGHTNING("lightning", "신남", "26a1", List.of("흥겨움", "들뜸", "에너지")),
    FIRE("fire", "과몰입", "1f525", List.of("몰입", "열정", "집중")),
    CLOUD("cloud", "무난", "2601", List.of("평범", "덤덤", "보통")),
    LEAF("leaf", "여유", "1f343", List.of("편안", "평온", "힐링")),
    BUBBLES("bubbles", "몽글", "1fae7", List.of("포근", "따뜻", "감동")),
    SLEEPY("sleepy", "나른", "1f634", List.of("졸림", "피곤", "느긋")),
    RAIN("rain", "센치", "1f327", List.of("감성", "울적", "쓸쓸")),
    MOON("moon", "외로움", "1f319", List.of("고독", "혼자", "쓸쓸")),
    SUNSET("sunset", "그리움", "1f307", List.of("추억", "보고 싶음", "아련")),
    STORM("storm", "답답", "1f329", List.of("스트레스", "짜증", "막막"));

    private static final String IMAGE_BASE_URL = "https://cdn.jsdelivr.net/gh/jdecked/twemoji@17.0.2/assets/72x72/";

    private final String emojiId;
    private final String label;
    private final String imageCodePoint;
    private final List<String> keywords;

    public String getImageUrl() {
        return IMAGE_BASE_URL + imageCodePoint + ".png";
    }

    public int getDisplayOrder() {
        return ordinal() + 1;
    }

    public static Optional<MoodEmoji> findByEmojiId(String emojiId) {
        return Arrays.stream(values())
                .filter(emoji -> emoji.emojiId.equals(emojiId))
                .findFirst();
    }
}
