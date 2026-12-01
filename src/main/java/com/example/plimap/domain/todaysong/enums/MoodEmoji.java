package com.example.plimap.domain.todaysong.enums;

import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MoodEmoji {
    SUN("sun", "행복"),
    BUTTERFLY("butterfly", "설렘"),
    LIGHTNING("lightning", "신남"),
    FIRE("fire", "과몰입"),
    CLOUD("cloud", "무난"),
    LEAF("leaf", "여유"),
    BUBBLES("bubbles", "몽글"),
    SLEEPY("sleepy", "나른"),
    RAIN("rain", "센치"),
    MOON("moon", "외로움"),
    SUNSET("sunset", "그리움"),
    STORM("storm", "답답");

    private final String emojiId;
    private final String label;

    public static Optional<MoodEmoji> findByEmojiId(String emojiId) {
        return Arrays.stream(values())
                .filter(emoji -> emoji.emojiId.equals(emojiId))
                .findFirst();
    }
}
