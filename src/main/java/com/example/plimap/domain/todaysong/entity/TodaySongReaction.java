package com.example.plimap.domain.todaysong.entity;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.todaysong.enums.ReactionEmoji;
import com.example.plimap.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "today_song_reaction")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TodaySongReaction extends BaseEntity {

    @EmbeddedId
    private TodaySongReactionId id;

    @MapsId("todaySongId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "today_song_id")
    private TodaySong todaySong;

    @MapsId("memberId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(name = "reaction_emoji_id", nullable = false, length = 32)
    private ReactionEmoji emoji;
}
