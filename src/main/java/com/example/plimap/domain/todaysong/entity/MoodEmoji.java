package com.example.plimap.domain.todaysong.entity;

import com.example.plimap.global.entity.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.List;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "emotion_emoji")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MoodEmoji extends BaseEntity {

    @Id
    @Column(name = "emoji_id", nullable = false, length = 32)
    private String id;

    @Column(nullable = false, length = 20)
    private String label;

    @Column(name = "asset_url", nullable = false, length = 255)
    private String assetUrl;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @ElementCollection
    @CollectionTable(name = "emotion_keyword", joinColumns = @JoinColumn(name = "emoji_id"))
    @OrderBy("weight DESC, keyword ASC")
    private List<MoodKeyword> keywords;

    // 기존 곡에 저장된 대문자 코드를 유지하고 API에서는 소문자 ID를 사용한다.
    public String getEmojiId() {
        return id.toLowerCase(Locale.ROOT);
    }
}
