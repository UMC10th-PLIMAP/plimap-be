package com.example.plimap.domain.todaysong.enums;

import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ReactionEmoji {
    HOT_FACE("hot_face"),
    HUNDRED("hundred"),
    FIRE("fire"),
    HEART("heart"),
    THUMBS_UP("thumbs_up"),
    PARTYING_FACE("partying_face"),
    SLIGHTLY_SMILING_FACE("slightly_smiling_face");

    private final String emojiId;

    public static Optional<ReactionEmoji> findByEmojiId(String emojiId) {
        return Arrays.stream(values()).filter(emoji -> emoji.emojiId.equals(emojiId)).findFirst();
    }
}
