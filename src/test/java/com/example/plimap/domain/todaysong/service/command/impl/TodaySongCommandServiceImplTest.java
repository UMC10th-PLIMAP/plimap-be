package com.example.plimap.domain.todaysong.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.todaysong.dto.request.TodaySongRequest;
import com.example.plimap.domain.todaysong.entity.MoodEmoji;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.enums.TodaySongStatus;
import com.example.plimap.domain.todaysong.exception.TodaySongErrorCode;
import com.example.plimap.domain.todaysong.exception.TodaySongException;
import com.example.plimap.domain.todaysong.repository.MoodEmojiRepository;
import com.example.plimap.domain.todaysong.repository.TodaySongReactionRepository;
import com.example.plimap.domain.todaysong.repository.TodaySongRepository;
import com.example.plimap.domain.todaysong.repository.TodaySongViewRepository;
import com.example.plimap.domain.todaysong.repository.query.TodaySongQueryRepository;
import com.example.plimap.domain.track.dto.request.TrackCommand;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.service.command.TrackCommandService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TodaySongCommandServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-29T15:00:00Z");
    private static final Long MEMBER_ID = 1L;
    private static final Long ITUNES_TRACK_ID = 2L;
    private static final Long TODAY_SONG_ID = 3L;

    @Mock
    private TodaySongRepository todaySongRepository;

    @Mock
    private MemberCommandService memberCommandService;

    @Mock
    private TrackCommandService trackCommandService;

    @Mock
    private Member member;

    @Mock
    private TodaySongQueryRepository songQueryRepository;

    @Mock
    private TodaySongReactionRepository reactionRepository;

    @Mock
    private MoodEmojiRepository moodEmojiRepository;

    @Mock
    private MoodEmoji mood;

    @Mock
    private TodaySongViewRepository viewRepository;

    @Mock
    private MemberInteractionLock memberInteractionLock;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private TodaySongCommandServiceImpl service;
    private Track track;

    @BeforeEach
    void setUp() {
        service = new TodaySongCommandServiceImpl(
                todaySongRepository, memberCommandService, trackCommandService, Clock.fixed(NOW, ZoneOffset.UTC),
                songQueryRepository, reactionRepository, moodEmojiRepository, viewRepository,
                memberInteractionLock, eventPublisher
        );
        track = Track.create("YOUTUBE", "video", "제목", "가수", null, "https://example.com/cover", null, 45_000);
    }

    @Test
    void 등록용_기분_이모지를_반응으로_보낼_수_없다() {
        // given
        var request = new TodaySongRequest.Reaction("happy");

        // when, then
        assertThatThrownBy(() -> service.react(MEMBER_ID, TODAY_SONG_ID, request))
                .isInstanceOfSatisfying(TodaySongException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_INVALID_REACTION_EMOJI));
        verifyNoInteractions(reactionRepository, songQueryRepository);
    }

    @Test
    void 재생_종점이_곡_길이와_같으면_등록한다() {
        // given
        stubActiveMood();
        when(mood.getLabel()).thenReturn("행복해");
        when(memberCommandService.getActiveMemberForUpdate(MEMBER_ID)).thenReturn(member);
        when(trackCommandService.getOrCreateTrack(new TrackCommand.Create(ITUNES_TRACK_ID))).thenReturn(track);
        when(todaySongRepository.save(any(TodaySong.class))).thenAnswer(invocation -> {
            TodaySong song = invocation.getArgument(0);
            assertThat(song.getItunesTrackId()).isEqualTo(ITUNES_TRACK_ID);
            assertThat(song.getClipStartMs()).isEqualTo(15_000);
            assertThat(song.getMoodEmoji()).isSameAs(mood);
            ReflectionTestUtils.setField(song, "id", TODAY_SONG_ID);
            ReflectionTestUtils.setField(song, "createdAt", NOW);
            ReflectionTestUtils.invokeMethod(song, "setExpiryFromCreatedAt");
            return song;
        });

        // when
        var result = service.createTodaySong(MEMBER_ID, request(15_000, "happy"));

        // then
        assertThat(result.todaySongId()).isEqualTo(TODAY_SONG_ID);
        assertThat(result.emojiId()).isEqualTo("happy");
        assertThat(result.moodLabel()).isEqualTo("행복해");
        assertThat(result.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
    }

    @Test
    void 재생_종점이_곡_길이를_넘으면_등록할_수_없다() {
        // given
        stubActiveMood();
        when(trackCommandService.getOrCreateTrack(new TrackCommand.Create(ITUNES_TRACK_ID))).thenReturn(track);

        // when, then
        assertThatThrownBy(() -> service.createTodaySong(MEMBER_ID, request(15_001, "happy")))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_INVALID_CLIP));
    }

    @Test
    void 알_수_없는_기분으로_등록할_수_없다() {
        // when, then
        assertThatThrownBy(() -> service.createTodaySong(MEMBER_ID, request(0, "unknown")))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_INVALID_MOOD));
        verifyNoInteractions(memberCommandService, todaySongRepository, trackCommandService);
    }

    @Test
    void 활성_곡이_있으면_다시_등록할_수_없다() {
        // given
        stubActiveMood();
        when(todaySongRepository.existsByMember_IdAndStatusAndExpiresAtAfter(MEMBER_ID, TodaySongStatus.ACTIVE, NOW))
                .thenReturn(true);

        // when, then
        assertThatThrownBy(() -> service.createTodaySong(MEMBER_ID, request(0, "happy")))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_REGISTRATION_CONFLICT));
        verifyNoInteractions(trackCommandService);
    }

    @Test
    void 한국_시간_자정에_보관한_곡도_당일_재등록을_제한한다() {
        // given
        stubActiveMood();
        when(todaySongRepository.existsByMember_IdAndStatusAndArchivedAtGreaterThanEqual(
                MEMBER_ID, TodaySongStatus.ARCHIVED, NOW
        )).thenReturn(true);

        // when, then
        assertThatThrownBy(() -> service.createTodaySong(MEMBER_ID, request(0, "happy")))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_REGISTRATION_CONFLICT));
        verifyNoInteractions(trackCommandService);
    }

    @Test
    void 작성자는_활성_곡을_보관할_수_있다() {
        // given
        TodaySong song = songExpiringAt(NOW.plusSeconds(1));
        when(member.getId()).thenReturn(MEMBER_ID);
        when(todaySongRepository.findById(TODAY_SONG_ID)).thenReturn(Optional.of(song));

        // when
        service.archiveTodaySong(MEMBER_ID, TODAY_SONG_ID);

        // then
        assertThat(song.getStatus()).isEqualTo(TodaySongStatus.ARCHIVED);
        assertThat(song.getArchivedAt()).isEqualTo(NOW);
    }

    @Test
    void 작성자가_아니면_활성_곡을_삭제할_수_없다() {
        // given
        TodaySong song = songExpiringAt(NOW.plusSeconds(1));
        when(member.getId()).thenReturn(9L);
        when(todaySongRepository.findById(TODAY_SONG_ID)).thenReturn(Optional.of(song));

        // when, then
        assertThatThrownBy(() -> service.deleteTodaySong(MEMBER_ID, TODAY_SONG_ID))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_FORBIDDEN));
        assertThat(song.getStatus()).isEqualTo(TodaySongStatus.ACTIVE);
    }

    @Test
    void 만료_시각과_같은_시각에는_곡을_삭제할_수_없다() {
        // given
        when(todaySongRepository.findById(TODAY_SONG_ID)).thenReturn(Optional.of(songExpiringAt(NOW)));

        // when, then
        assertThatThrownBy(() -> service.deleteTodaySong(MEMBER_ID, TODAY_SONG_ID))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
    }

    private TodaySongRequest.Create request(int clipStartMs, String emojiId) {
        return new TodaySongRequest.Create(ITUNES_TRACK_ID, clipStartMs, emojiId);
    }

    private void stubActiveMood() {
        when(moodEmojiRepository.findByIdAndActiveTrue("HAPPY")).thenReturn(Optional.of(mood));
        when(mood.getEmojiId()).thenReturn("happy");
    }

    private TodaySong songExpiringAt(Instant expiresAt) {
        TodaySong song = TodaySong.create(member, track, ITUNES_TRACK_ID, 0, mood);
        ReflectionTestUtils.setField(song, "expiresAt", expiresAt);
        return song;
    }
}
