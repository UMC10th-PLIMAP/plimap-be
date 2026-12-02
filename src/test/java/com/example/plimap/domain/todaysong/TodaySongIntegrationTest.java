package com.example.plimap.domain.todaysong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.todaysong.dto.request.TodaySongRequest;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.Slot;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.SlotSource;
import com.example.plimap.domain.todaysong.exception.TodaySongErrorCode;
import com.example.plimap.domain.todaysong.exception.TodaySongException;
import com.example.plimap.domain.todaysong.service.command.TodaySongCommandService;
import com.example.plimap.domain.todaysong.service.query.TodaySongQueryService;
import com.example.plimap.domain.track.dto.SelectedTrackCache;
import com.example.plimap.domain.track.repository.SelectedTrackCacheRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.auditing.AuditingHandler;
import org.springframework.data.auditing.CurrentDateTimeProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = "spring.datasource.hikari.connection-init-sql=SET statement_timeout = '10s'")
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
class TodaySongIntegrationTest {

    private static final Instant BEFORE_KST_MIDNIGHT = Instant.parse("2026-11-30T14:59:59Z");
    private static final Instant KST_MIDNIGHT = BEFORE_KST_MIDNIGHT.plusSeconds(1);
    private static final Instant HOME_SLOT_TIME = Instant.parse("2026-12-10T03:00:00Z");

    private final List<Long> songFixtureMemberIds = new ArrayList<>();

    @Autowired
    private TodaySongCommandService commandService;

    @Autowired
    private TodaySongQueryService queryService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private SelectedTrackCacheRepository selectedTrackCacheRepository;

    @Autowired
    private TrackRepository trackRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AuditingHandler auditingHandler;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void freezeTime() {
        when(clock.instant()).thenReturn(BEFORE_KST_MIDNIGHT);
        auditingHandler.setDateTimeProvider(() -> Optional.of(clock.instant()));
    }

    @AfterEach
    void restoreAuditingTimeProvider() {
        auditingHandler.setDateTimeProvider(CurrentDateTimeProvider.INSTANCE);
        for (Long memberId : songFixtureMemberIds) {
            jdbcTemplate.update("DELETE FROM today_song WHERE member_id = ?", memberId);
        }
    }

    @Test
    void 한_회원의_동시_등록은_하나만_성공한다() throws Exception {
        // given
        Long memberId = createMember();
        TodaySongRequest.Create request = prepareTrack(386_001L, "song-first");

        // when
        List<Result> results = registerConcurrently(memberId, memberId, request);

        // then
        assertThat(results).containsExactlyInAnyOrder(Result.CREATED, Result.CONFLICT);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM today_song WHERE member_id = ?", Long.class, memberId
        )).isEqualTo(1L);
    }

    @Test
    void 서로_다른_회원이_같은_곡을_동시에_등록해도_곡은_하나만_저장한다() throws Exception {
        // given
        TodaySongRequest.Create request = prepareTrack(386_002L, "song-shared");
        Long firstMemberId = createMember();
        Long secondMemberId = createMember();

        // when
        List<Result> results = registerConcurrently(firstMemberId, secondMemberId, request);

        // then
        assertThat(results).containsExactly(Result.CREATED, Result.CREATED);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM track WHERE provider = 'YOUTUBE' AND provider_track_id = 'song-shared'",
                Long.class
        )).isEqualTo(1L);
        var track = trackRepository.findByProviderAndProviderTrackId("YOUTUBE", "song-shared").orElseThrow();
        assertThat(track.getCreatedAt()).isEqualTo(BEFORE_KST_MIDNIGHT);
        assertThat(track.getUpdatedAt()).isEqualTo(BEFORE_KST_MIDNIGHT);
    }

    @Test
    void 삭제하면_같은_날_다시_등록할_수_있고_보관하면_제한된다() {
        // given
        Long memberId = createMember();
        TodaySongRequest.Create request = prepareTrack(386_003L, "song-lived");
        var created = commandService.createTodaySong(memberId, request);
        var detail = queryService.getTodaySong(created.todaySongId());
        var activeHome = queryService.getHomeSlots(memberId);

        // when
        commandService.deleteTodaySong(memberId, created.todaySongId());
        var deletedHome = queryService.getHomeSlots(memberId);
        var second = commandService.createTodaySong(memberId, request);
        commandService.archiveTodaySong(memberId, second.todaySongId());
        var archivedHome = queryService.getHomeSlots(memberId);

        // then
        assertThat(activeHome.myTodaySong()).isEqualTo(created);
        assertThat(activeHome.canRegister()).isFalse();
        assertThat(deletedHome.myTodaySong()).isNull();
        assertThat(deletedHome.canRegister()).isTrue();
        assertThat(archivedHome.myTodaySong()).isNull();
        assertThat(archivedHome.canRegister()).isFalse();
        assertThat(detail.expiresAt()).isEqualTo(detail.createdAt().plus(Duration.ofHours(24)));
        assertThat(detail.track().itunesTrackId()).isEqualTo(request.itunesTrackId());
        assertThat(detail.track().youtubeVideoId()).isEqualTo("song-lived");
        assertThatThrownBy(() -> queryService.getTodaySong(created.todaySongId()))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
        assertThatThrownBy(() -> queryService.getTodaySong(second.todaySongId()))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
        assertThatThrownBy(() -> commandService.createTodaySong(memberId, request))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_REGISTRATION_CONFLICT));
    }

    @Test
    void 보관한_다음_날_한국_시간_자정부터_다시_등록할_수_있다() {
        // given
        Long memberId = createMember();
        TodaySongRequest.Create request = prepareTrack(386_005L, "song-next-day");
        var created = commandService.createTodaySong(memberId, request);
        commandService.archiveTodaySong(memberId, created.todaySongId());
        when(clock.instant()).thenReturn(KST_MIDNIGHT);

        // when
        var home = queryService.getHomeSlots(memberId);
        var next = commandService.createTodaySong(memberId, request);

        // then
        assertThat(home.myTodaySong()).isNull();
        assertThat(home.canRegister()).isTrue();
        assertThat(next.todaySongId()).isNotEqualTo(created.todaySongId());
        assertThat(next.expiresAt()).isEqualTo(KST_MIDNIGHT.plus(Duration.ofHours(24)));
    }

    @Test
    void 만료된_곡은_상세에서_숨기고_새_곡을_등록할_수_있다() {
        // given
        Long memberId = createMember();
        TodaySongRequest.Create request = prepareTrack(386_004L, "song-expired");
        var created = commandService.createTodaySong(memberId, request);
        when(clock.instant()).thenReturn(created.expiresAt());

        // when, then
        assertThat(queryService.getHomeSlots(memberId).myTodaySong()).isNull();
        assertThat(queryService.getHomeSlots(memberId).canRegister()).isTrue();
        assertThatThrownBy(() -> queryService.getTodaySong(created.todaySongId()))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
        assertThat(commandService.createTodaySong(memberId, request).todaySongId()).isNotEqualTo(created.todaySongId());
    }

    @Test
    void 내_보관과_만료_기록을_포함해_삭제되지_않은_최근_이모지_네_개를_반환한다() {
        // given
        Long viewer = createMemberForSongFixture();
        Long otherMember = createMemberForSongFixture();
        long itunesTrackId = 388_001L;
        prepareTrack(itunesTrackId, "mood-history");
        List<String> previousEmojiIds = List.of("cloud", "sun", "leaf", "sun", "sun");
        for (int day = 0; day < previousEmojiIds.size(); day++) {
            when(clock.instant()).thenReturn(HOME_SLOT_TIME.plus(Duration.ofDays(day)));
            commandService.createTodaySong(viewer, new TodaySongRequest.Create(itunesTrackId, 10_000, previousEmojiIds.get(day)));
        }

        when(clock.instant()).thenReturn(HOME_SLOT_TIME.plus(Duration.ofDays(5)));
        var archived = commandService.createTodaySong(viewer, new TodaySongRequest.Create(itunesTrackId, 10_000, "sleepy"));
        commandService.archiveTodaySong(viewer, archived.todaySongId());

        when(clock.instant()).thenReturn(HOME_SLOT_TIME.plus(Duration.ofDays(6)));
        var deleted = commandService.createTodaySong(viewer, new TodaySongRequest.Create(itunesTrackId, 10_000, "storm"));
        commandService.deleteTodaySong(viewer, deleted.todaySongId());
        commandService.createTodaySong(viewer, new TodaySongRequest.Create(itunesTrackId, 10_000, "moon"));
        commandService.createTodaySong(otherMember, new TodaySongRequest.Create(itunesTrackId, 10_000, "fire"));

        // when
        var response = queryService.getMoodEmojis(viewer);

        // then
        assertThat(response.recentEmojiIds()).containsExactly("moon", "sleepy", "sun", "leaf");
    }

    @Test
    void 활성_타인_곡을_팔로잉_장르_추천_최근_등록_순으로_중복_없이_아홉_개_반환한다() {
        // given
        Long viewer = createMemberForSongFixture();
        Long olderFollowing = createMemberForSongFixture();
        Long newerFollowing = createMemberForSongFixture();
        Long twoGenres = createMemberForSongFixture();
        Long oneGenre = createMemberForSongFixture();
        Long expired = createMemberForSongFixture();
        Long suspended = createMemberForSongFixture();
        Long withdrawn = createMemberForSongFixture();
        for (Long followed : List.of(olderFollowing, newerFollowing, expired, suspended)) {
            jdbcTemplate.update("INSERT INTO member_follow (follower_id, following_id) VALUES (?, ?)", viewer, followed);
        }
        for (Long memberId : List.of(viewer, twoGenres, oneGenre, withdrawn)) {
            addGenre(memberId, "K-POP");
        }
        addGenre(viewer, "팝");
        addGenre(twoGenres, "팝");

        TodaySongRequest.Create request = prepareTrack(387_001L, "home-slot");
        createSlot(expired, request, HOME_SLOT_TIME.minus(Duration.ofHours(24)));
        createSlot(olderFollowing, request, HOME_SLOT_TIME.minusSeconds(30));
        createSlot(twoGenres, request, HOME_SLOT_TIME.minusSeconds(25));
        createSlot(newerFollowing, request, HOME_SLOT_TIME.minusSeconds(20));
        createSlot(oneGenre, request, HOME_SLOT_TIME.minusSeconds(15));
        createSlot(suspended, request, HOME_SLOT_TIME.minusSeconds(3));
        createSlot(withdrawn, request, HOME_SLOT_TIME.minusSeconds(2));
        createSlot(viewer, request, HOME_SLOT_TIME.minusSeconds(1));
        jdbcTemplate.update("UPDATE member SET status = 'SUSPENDED', suspended_until = ? WHERE id = ?",
                Timestamp.from(HOME_SLOT_TIME.plusSeconds(600)), suspended);
        Member withdrawnMember = memberRepository.findById(withdrawn).orElseThrow();
        withdrawnMember.withdrawVoluntarily();
        memberRepository.save(withdrawnMember);

        List<Long> recentMembers = new ArrayList<>();
        for (int secondsAgo = 7; secondsAgo >= 1; secondsAgo--) {
            Long memberId = createMemberForSongFixture();
            createSlot(memberId, request, HOME_SLOT_TIME.minusSeconds(secondsAgo));
            recentMembers.addFirst(memberId);
        }
        Long duplicateId = jdbcTemplate.queryForObject("""
                INSERT INTO today_song (member_id, track_id, itunes_track_id, clip_start_ms, mood_emoji_id, created_at, expires_at)
                SELECT member_id, track_id, itunes_track_id, clip_start_ms, mood_emoji_id, created_at, expires_at
                FROM today_song WHERE member_id = ?
                RETURNING id
                """, Long.class, newerFollowing);
        when(clock.instant()).thenReturn(HOME_SLOT_TIME);

        // when
        var home = queryService.getHomeSlots(viewer);

        // then
        List<Long> expected = new ArrayList<>(List.of(newerFollowing, olderFollowing, twoGenres, oneGenre));
        expected.addAll(recentMembers.subList(0, 5));
        assertThat(home.slots()).extracting(slot -> slot.author().memberId()).containsExactlyElementsOf(expected);
        assertThat(home.slots()).extracting(Slot::source).containsExactly(
                SlotSource.FOLLOWING, SlotSource.FOLLOWING, SlotSource.GENRE_RECOMMENDATION,
                SlotSource.GENRE_RECOMMENDATION, SlotSource.RECENT, SlotSource.RECENT, SlotSource.RECENT,
                SlotSource.RECENT, SlotSource.RECENT
        );
        assertThat(home.slots().getFirst().todaySongId()).isEqualTo(duplicateId);
    }

    private Long createMemberForSongFixture() {
        Long memberId = createMember();
        songFixtureMemberIds.add(memberId);
        return memberId;
    }

    private void createSlot(Long memberId, TodaySongRequest.Create request, Instant createdAt) {
        when(clock.instant()).thenReturn(createdAt);
        commandService.createTodaySong(memberId, request);
    }

    private void addGenre(Long memberId, String name) {
        jdbcTemplate.update("""
                INSERT INTO member_genre (member_id, genre_id, display_order, created_at, updated_at)
                SELECT ?, id, display_order, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP FROM genre WHERE name = ?
                """, memberId, name);
    }

    private Long createMember() {
        return memberRepository.save(Member.create(AuthProvider.GOOGLE, MemberRole.USER)).getId();
    }

    private TodaySongRequest.Create prepareTrack(Long itunesTrackId, String videoId) {
        selectedTrackCacheRepository.save(new SelectedTrackCache(
                itunesTrackId, videoId, "곡 제목", "가수 이름", null, "https://image.example/cover.jpg", null, 120_000
        ));
        return new TodaySongRequest.Create(itunesTrackId, 10_000, "sleepy");
    }

    private List<Result> registerConcurrently(Long first, Long second, TodaySongRequest.Create request) throws Exception {
        CountDownLatch start = new CountDownLatch(2);
        ExecutorService workers = Executors.newFixedThreadPool(2, Thread.ofPlatform().daemon().factory());
        try {
            List<Future<Result>> results = workers.invokeAll(List.of(
                    () -> registerTogether(start, first, request),
                    () -> registerTogether(start, second, request)
            ), 15, TimeUnit.SECONDS);
            assertThat(results).as("동시 등록이 15초 안에 완료되어야 한다").noneMatch(Future::isCancelled);
            return List.of(results.get(0).get(), results.get(1).get());
        } finally {
            workers.shutdownNow();
            workers.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private Result registerTogether(CountDownLatch start, Long memberId, TodaySongRequest.Create request)
            throws InterruptedException {
        start.countDown();
        start.await();
        try {
            commandService.createTodaySong(memberId, request);
            return Result.CREATED;
        } catch (TodaySongException exception) {
            if (exception.getErrorCode() == TodaySongErrorCode.TODAY_SONG_REGISTRATION_CONFLICT) {
                return Result.CONFLICT;
            }
            throw exception;
        }
    }

    private enum Result {
        CREATED, CONFLICT
    }
}
