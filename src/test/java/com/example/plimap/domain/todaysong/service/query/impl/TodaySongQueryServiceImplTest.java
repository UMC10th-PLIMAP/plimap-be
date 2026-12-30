package com.example.plimap.domain.todaysong.service.query.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.EmojiItem;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.Slot;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.SlotSource;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.entity.TodaySongViewId;
import com.example.plimap.domain.todaysong.enums.MoodEmoji;
import com.example.plimap.domain.todaysong.enums.TodaySongStatus;
import com.example.plimap.domain.todaysong.repository.TodaySongReactionRepository;
import com.example.plimap.domain.todaysong.repository.TodaySongRepository;
import com.example.plimap.domain.todaysong.repository.TodaySongViewRepository;
import com.example.plimap.domain.todaysong.repository.query.TodaySongQueryRepository;
import com.example.plimap.domain.todaysong.repository.query.TodaySongQueryRepository.SlotRow;
import com.example.plimap.domain.todaysong.repository.query.TodaySongReactionQueryRepository;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TodaySongQueryServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");
    private static final Long VIEWER = 1L;

    @Mock
    private TodaySongRepository todaySongRepository;

    @Mock
    private TodaySongQueryRepository slotQueryRepository;

    @Mock
    private ProfileImageStorage profileImageStorage;

    @Mock
    private TodaySongReactionRepository reactionRepository;

    @Mock
    private TodaySongReactionQueryRepository reactionQueryRepository;

    @Mock
    private TodaySongViewRepository viewRepository;

    private TodaySongQueryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TodaySongQueryServiceImpl(
                todaySongRepository, slotQueryRepository, profileImageStorage, Clock.fixed(NOW, ZoneOffset.UTC),
                reactionRepository, reactionQueryRepository, viewRepository
        );
    }

    @Test
    void 등록할_수_있는_기분_이모지_열두_종을_표시_순서대로_반환한다() {
        // when
        var response = service.getMoodEmojis(VIEWER);

        // then
        assertThat(response.emojis()).extracting(EmojiItem::emojiId).containsExactly(
                "sun", "butterfly", "lightning", "fire", "cloud", "leaf", "bubbles", "sleepy", "rain", "moon", "sunset", "storm"
        );
        assertThat(response.emojis()).extracting(EmojiItem::displayOrder).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
        assertThat(response.emojis()).allSatisfy(emoji -> {
            assertThat(MoodEmoji.findByEmojiId(emoji.emojiId())).isPresent();
            assertThat(emoji.imageUrl()).startsWith("https://").endsWith(".png");
            assertThat(emoji.keywords()).isNotEmpty();
        });
        assertThat(response.recentEmojiIds()).isEmpty();
    }

    @Test
    void 활성_곡과_보관_기록이_없으면_빈_슬롯과_등록_가능을_반환한다() {
        // when
        var response = service.getHomeSlots(VIEWER);

        // then
        assertThat(response.myTodaySong()).isNull();
        assertThat(response.canRegister()).isTrue();
        assertThat(response.slots()).isEmpty();
        verifyNoInteractions(viewRepository);
    }

    @Test
    void 읽은_팔로잉과_비팔로잉은_출처에_관계없이_최근_읽은_순으로_정렬한다() {
        // given
        when(todaySongRepository.findFirstByMember_IdAndStatusAndExpiresAtAfterOrderByCreatedAtDescIdDesc(
                VIEWER, TodaySongStatus.ACTIVE, NOW
        )).thenReturn(Optional.of(songBy(VIEWER)));
        when(viewRepository.existsById(new TodaySongViewId(VIEWER, VIEWER))).thenReturn(true);
        when(slotQueryRepository.findFollowingSlots(VIEWER, NOW))
                .thenReturn(List.of(new SlotRow(songBy(2L), NOW.minusSeconds(2))));
        when(slotQueryRepository.findRecentlyViewedSlots(VIEWER, NOW, List.of(2L), 8))
                .thenReturn(List.of(new SlotRow(songBy(3L), NOW.minusSeconds(1))));

        // when
        var response = service.getHomeSlots(VIEWER);

        // then
        assertThat(response.myTodaySong().isViewed()).isTrue();
        assertThat(response.slots()).extracting(Slot::todaySongId).containsExactly(3L, 2L);
        assertThat(response.slots()).extracting(Slot::isViewed).containsExactly(true, true);
        verify(viewRepository).existsById(new TodaySongViewId(VIEWER, VIEWER));
        verifyNoMoreInteractions(viewRepository);
    }

    @Test
    void 팔로잉_곡_아홉_개로_채우면_추천과_최근_곡을_조회하지_않는다() {
        // given
        when(slotQueryRepository.findFollowingSlots(VIEWER, NOW))
                .thenReturn(LongStream.rangeClosed(2, 10).mapToObj(id -> new SlotRow(songBy(id), null)).toList());

        // when
        var response = service.getHomeSlots(VIEWER);

        // then
        assertThat(response.slots()).hasSize(9).allMatch(Slot::isFollowing);
        verify(slotQueryRepository).findFollowingSlots(VIEWER, NOW);
        verifyNoMoreInteractions(slotQueryRepository);
    }

    @Test
    void 추천_조회가_실패하면_이미_선택한_회원을_제외하고_최근_곡을_채운다() {
        // given
        when(slotQueryRepository.findFollowingSlots(VIEWER, NOW)).thenReturn(List.of(new SlotRow(songBy(2L), null)));
        when(slotQueryRepository.findUnreadGenreRecommendedSlots(VIEWER, NOW, List.of(2L), 8))
                .thenThrow(new QueryTimeoutException("recommendation query timed out"));
        when(slotQueryRepository.findUnreadRecentSlots(VIEWER, NOW, List.of(2L), 8))
                .thenReturn(List.of(new SlotRow(songBy(3L), null)));

        // when
        var response = service.getHomeSlots(VIEWER);

        // then
        assertThat(response.slots()).extracting(Slot::source).containsExactly(SlotSource.FOLLOWING, SlotSource.RECENT);
        assertThat(response.slots()).extracting(slot -> slot.author().memberId()).containsExactly(2L, 3L);
    }

    @Test
    void 내_곡에_반응이_없으면_빈_요약만_내려준다() {
        // given
        when(slotQueryRepository.findVisibleById(3L, VIEWER, NOW)).thenReturn(Optional.of(songBy(VIEWER)));

        // when
        var detail = service.getTodaySong(VIEWER, 3L);

        // then
        assertThat(detail.isMine()).isTrue();
        assertThat(detail.reactionSummary().count()).isZero();
        assertThat(detail.reactionSummary().recentReactors()).isEmpty();
        assertThat(detail.myReaction()).isNull();
        verifyNoMoreInteractions(reactionRepository);
    }

    private TodaySong songBy(Long memberId) {
        Member author = Member.builder().build();
        ReflectionTestUtils.setField(author, "id", memberId);
        Track track = Track.create("YOUTUBE", "video", "노래", "가수", null, null, null, 120_000);
        TodaySong song = TodaySong.create(author, track, 1L, 0, MoodEmoji.findByEmojiId("sun").orElseThrow());
        ReflectionTestUtils.setField(song, "id", memberId);
        ReflectionTestUtils.setField(song, "createdAt", NOW.minusSeconds(memberId));
        return song;
    }
}
