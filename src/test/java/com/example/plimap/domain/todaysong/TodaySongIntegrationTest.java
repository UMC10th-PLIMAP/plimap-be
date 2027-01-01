package com.example.plimap.domain.todaysong;

import static com.example.plimap.domain.todaysong.enums.MoodSelectionSource.GRID;
import static com.example.plimap.domain.todaysong.enums.MoodSelectionSource.SEARCH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.notification.enums.NotificationCategory;
import com.example.plimap.domain.notification.service.query.NotificationQueryService;
import com.example.plimap.domain.todaysong.dto.request.TodaySongRequest;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.EmojiItem;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.EmojiKeyword;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.MySlot;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.Slot;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.SlotSource;
import com.example.plimap.domain.todaysong.entity.TodaySongViewId;
import com.example.plimap.domain.todaysong.exception.TodaySongErrorCode;
import com.example.plimap.domain.todaysong.exception.TodaySongException;
import com.example.plimap.domain.todaysong.repository.TodaySongViewRepository;
import com.example.plimap.domain.todaysong.repository.query.TodaySongReactionQueryRepository;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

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
    private NotificationQueryService notificationQueryService;

    @Autowired
    private MemberCommandService memberCommandService;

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

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private TodaySongViewRepository viewRepository;

    @MockitoBean
    private Clock clock;

    @MockitoSpyBean
    private TodaySongReactionQueryRepository reactionQueryRepository;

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
    void 기분_선택_정보를_오늘의_곡과_함께_저장한다() {
        // given
        Long searchMember = createMemberForSongFixture();
        Long gridMember = createMemberForSongFixture();
        Long legacyMember = createMemberForSongFixture();
        var track = prepareTrack(490_001L, "mood-selection");

        // when
        var search = commandService.createTodaySong(searchMember, new TodaySongRequest.Create(
                track.itunesTrackId(), track.clipStartMs(), SEARCH, "  오늘 피곤해  ", "sleepy"
        ));
        var grid = commandService.createTodaySong(gridMember, new TodaySongRequest.Create(
                track.itunesTrackId(), track.clipStartMs(), GRID, null, "sleepy"
        ));
        var legacy = commandService.createTodaySong(legacyMember, track);

        // then
        String select = "SELECT selected_via, search_keyword FROM today_song WHERE id = ?";
        assertThat(jdbcTemplate.queryForMap(select, search.todaySongId()))
                .containsEntry("selected_via", "SEARCH").containsEntry("search_keyword", "오늘 피곤해");
        assertThat(jdbcTemplate.queryForMap(select, grid.todaySongId()))
                .containsEntry("selected_via", "GRID").containsEntry("search_keyword", null);
        assertThat(jdbcTemplate.queryForMap(select, legacy.todaySongId()))
                .containsEntry("selected_via", null).containsEntry("search_keyword", null);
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
        var detail = queryService.getTodaySong(memberId, created.todaySongId());
        var activeHome = queryService.getHomeSlots(memberId);

        // when
        commandService.deleteTodaySong(memberId, created.todaySongId());
        var deletedHome = queryService.getHomeSlots(memberId);
        var second = commandService.createTodaySong(memberId, request);
        commandService.archiveTodaySong(memberId, second.todaySongId());
        var archivedHome = queryService.getHomeSlots(memberId);

        // then
        assertThat(activeHome.myTodaySong()).isEqualTo(new MySlot(created.todaySongId(), created.albumCoverUrl(),
                created.emojiId(), created.moodLabel(), created.moodAssetUrl(), created.expiresAt(), false));
        assertThat(activeHome.canRegister()).isFalse();
        assertThat(deletedHome.myTodaySong()).isNull();
        assertThat(deletedHome.canRegister()).isTrue();
        assertThat(archivedHome.myTodaySong()).isNull();
        assertThat(archivedHome.canRegister()).isFalse();
        assertThat(detail.expiresAt()).isEqualTo(detail.createdAt().plus(Duration.ofHours(24)));
        assertThat(detail.track().itunesTrackId()).isEqualTo(request.itunesTrackId());
        assertThat(detail.track().youtubeVideoId()).isEqualTo("song-lived");
        assertThatThrownBy(() -> queryService.getTodaySong(memberId, created.todaySongId()))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
        assertThatThrownBy(() -> queryService.getTodaySong(memberId, second.todaySongId()))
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
        assertThatThrownBy(() -> queryService.getTodaySong(memberId, created.todaySongId()))
                .isInstanceOfSatisfying(TodaySongException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
        assertThat(commandService.createTodaySong(memberId, request).todaySongId()).isNotEqualTo(created.todaySongId());
    }

    @Test
    void 엑셀의_활성_기분_스물네_개의_표시_순서와_검색_매핑을_반환한다() {
        // when
        var response = queryService.getMoodEmojis();

        // then
        assertThat(response.emojis()).extracting(EmojiItem::emojiId).containsExactly(
                "happy", "excited_love", "excited", "obsessed", "confident", "proud", "hopeful", "grateful",
                "neutral", "relaxed", "soft", "sleepy", "blank", "need_comfort", "relieved", "exhausted",
                "sentimental", "lonely", "nostalgic", "frustrated", "sad", "hurt", "angry", "anxious"
        );
        assertThat(response.emojis()).allSatisfy(emoji -> assertThat(emoji.assetUrl()).isEqualTo(
                "https://storage.googleapis.com/plimap-prod-profile-images/mood-emojis/v1/" + emoji.emojiId() + ".svg"
        ));
        assertThat(response.emojis().stream().mapToInt(emoji -> emoji.keywords().size()).sum()).isEqualTo(223);
        assertThat(response.emojis().getFirst().keywords()).contains(new EmojiKeyword("행복", 3, "기분이 좋은"));
        assertThat(response.emojis().stream()
                .filter(emoji -> emoji.keywords().stream().anyMatch(keyword -> keyword.keyword().equals("피곤")))
                .map(EmojiItem::emojiId).toList()).containsExactly("sleepy", "exhausted", "frustrated");
        assertThat(queryService.getMoodEmojis().version()).isEqualTo(response.version());
    }

    @Test
    void 키워드나_이미지_URL을_바꾸거나_기분을_비활성화하면_목록_버전이_바뀐다() {
        // given
        String initialVersion = queryService.getMoodEmojis().version();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        // when, then
        transaction.executeWithoutResult(status -> {
            jdbcTemplate.update("UPDATE emotion_keyword SET weight = 2 WHERE emoji_id = 'HAPPY' AND keyword = '행복'");
            assertThat(queryService.getMoodEmojis().version()).isNotEqualTo(initialVersion);
            status.setRollbackOnly();
        });
        transaction.executeWithoutResult(status -> {
            jdbcTemplate.update("UPDATE emotion_emoji SET asset_url = ? WHERE emoji_id = 'HAPPY'",
                    "https://example.com/happy-v2.svg");
            assertThat(queryService.getMoodEmojis().version()).isNotEqualTo(initialVersion);
            status.setRollbackOnly();
        });
        transaction.executeWithoutResult(status -> {
            jdbcTemplate.update("UPDATE emotion_emoji SET is_active = FALSE WHERE emoji_id = 'HAPPY'");
            var catalog = queryService.getMoodEmojis();
            assertThat(catalog.version()).isNotEqualTo(initialVersion);
            assertThat(catalog.emojis()).extracting(EmojiItem::emojiId).doesNotContain("happy");
            status.setRollbackOnly();
        });
    }

    @Test
    void 신규_기분_ID로_등록하고_비활성_기분은_기존_곡에서만_조회할_수_있다() {
        // given
        Long author = createMemberForSongFixture();
        Long viewer = createMemberForSongFixture();
        var request = prepareTrack(489_001L, "mood-registration");

        // when
        var created = commandService.createTodaySong(author,
                new TodaySongRequest.Create(request.itunesTrackId(), 10_000, "happy"));

        // then
        assertThat(created.emojiId()).isEqualTo("happy");
        assertThat(jdbcTemplate.queryForObject("SELECT mood_emoji_id FROM today_song WHERE id = ?",
                String.class, created.todaySongId())).isEqualTo("HAPPY");
        jdbcTemplate.update("UPDATE today_song SET mood_emoji_id = 'SUN' WHERE id = ?", created.todaySongId());
        var detail = queryService.getTodaySong(viewer, created.todaySongId());
        assertThat(detail.emojiId()).isEqualTo("sun");
        assertThat(detail.moodLabel()).isEqualTo("행복");
        assertThat(detail.moodAssetUrl()).isEqualTo("https://cdn.jsdelivr.net/gh/jdecked/twemoji@17.0.2/assets/72x72/2600.png");
        var mySlot = queryService.getHomeSlots(author).myTodaySong();
        assertThat(mySlot.emojiId()).isEqualTo("sun");
        assertThat(mySlot.moodAssetUrl()).isEqualTo(detail.moodAssetUrl());
        assertThat(queryService.getHomeSlots(viewer).slots()).singleElement().satisfies(slot -> {
            assertThat(slot.emojiId()).isEqualTo("sun");
            assertThat(slot.moodLabel()).isEqualTo("행복");
            assertThat(slot.moodAssetUrl()).isEqualTo(detail.moodAssetUrl());
        });
        assertSongError(() -> commandService.createTodaySong(viewer,
                        new TodaySongRequest.Create(request.itunesTrackId(), 10_000, "sun")),
                TodaySongErrorCode.TODAY_SONG_INVALID_MOOD);
    }

    @Test
    void 장르_추천을_먼저_뽑고_선정된_안_읽은_비팔로잉_곡은_합쳐서_등록_최신순으로_표시한다() {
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
        jdbcTemplate.update("UPDATE member SET status = 'WITHDRAWN', deleted_at = ? WHERE id = ?",
                Timestamp.from(HOME_SLOT_TIME), withdrawn);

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
        List<Long> expected = new ArrayList<>(List.of(newerFollowing, olderFollowing));
        expected.addAll(recentMembers.subList(0, 5));
        expected.addAll(List.of(oneGenre, twoGenres));
        assertThat(home.slots()).extracting(slot -> slot.author().memberId()).containsExactlyElementsOf(expected);
        assertThat(home.slots()).extracting(Slot::source).containsExactly(
                SlotSource.FOLLOWING, SlotSource.FOLLOWING, SlotSource.RECENT, SlotSource.RECENT,
                SlotSource.RECENT, SlotSource.RECENT, SlotSource.RECENT,
                SlotSource.GENRE_RECOMMENDATION, SlotSource.GENRE_RECOMMENDATION
        );
        assertThat(home.slots().getFirst().todaySongId()).isEqualTo(duplicateId);
    }

    @Test
    void 차단되거나_신고로_숨겨진_작성자는_모든_홈_슬롯에서_제외한다() {
        // given
        Long viewer = createMemberForSongFixture();
        Long following = createMemberForSongFixture();
        Long recommended = createMemberForSongFixture();
        Long recent = createMemberForSongFixture();
        Long visible = createMemberForSongFixture();
        var request = prepareTrack(387_002L, "home-slot-visibility");
        for (Long author : List.of(following, recommended, recent, visible)) {
            createSlot(author, request, HOME_SLOT_TIME.minusSeconds(1));
        }
        jdbcTemplate.update("INSERT INTO member_follow (follower_id, following_id) VALUES (?, ?)", viewer, following);
        addGenre(viewer, "K-POP");
        addGenre(recommended, "K-POP");
        jdbcTemplate.update("INSERT INTO member_block (blocker_id, blocked_id, source) VALUES (?, ?, 'MANUAL')",
                viewer, following);
        jdbcTemplate.update("INSERT INTO member_block (blocker_id, blocked_id, source) VALUES (?, ?, 'MANUAL')",
                recommended, viewer);
        jdbcTemplate.update("UPDATE member SET report_count = 10 WHERE id = ?", recent);
        when(clock.instant()).thenReturn(HOME_SLOT_TIME);

        // when
        var home = queryService.getHomeSlots(viewer);

        // then
        assertThat(home.slots()).extracting(slot -> slot.author().memberId()).containsExactly(visible);
        assertThat(home.slots().getFirst().source()).isEqualTo(SlotSource.RECENT);
    }

    @Test
    void 상세_미리_조회는_읽음에서_제외하고_다시_본_시각은_다음_목록_조회부터_반영한다() {
        // given
        Long viewer = createMemberForSongFixture();
        Long newerAuthor = createMemberForSongFixture();
        Long olderAuthor = createMemberForSongFixture();
        Long otherViewer = createMemberForSongFixture();
        var request = prepareTrack(488_001L, "view-home-slots");
        Long olderSongId = createSlot(olderAuthor, request, HOME_SLOT_TIME.minusSeconds(30));
        Long newerSongId = createSlot(newerAuthor, request, HOME_SLOT_TIME.minusSeconds(20));
        Long ownSongId = createSlot(viewer, request, HOME_SLOT_TIME.minusSeconds(10));
        when(clock.instant()).thenReturn(HOME_SLOT_TIME);

        // when
        queryService.getTodaySong(viewer, newerSongId);
        queryService.getTodaySong(viewer, ownSongId);
        var before = queryService.getHomeSlots(viewer);
        commandService.recordView(viewer, ownSongId);
        commandService.recordView(viewer, newerSongId);
        when(clock.instant()).thenReturn(HOME_SLOT_TIME.plusSeconds(1));
        var afterFirstView = queryService.getHomeSlots(viewer);
        commandService.recordView(viewer, olderSongId);
        assertThat(queryService.getHomeSlots(viewer).slots()).extracting(Slot::todaySongId)
                .containsExactly(olderSongId, newerSongId);
        when(clock.instant()).thenReturn(HOME_SLOT_TIME.plusSeconds(2));
        commandService.recordView(viewer, newerSongId);
        var after = queryService.getHomeSlots(viewer);

        // then
        assertThat(before.myTodaySong().isViewed()).isFalse();
        assertThat(before.slots()).extracting(Slot::todaySongId).containsExactly(newerSongId, olderSongId);
        assertThat(before.slots()).extracting(Slot::source).containsOnly(SlotSource.RECENT);
        assertThat(before.slots()).extracting(Slot::isViewed).containsExactly(false, false);
        assertThat(afterFirstView.slots()).extracting(Slot::todaySongId).containsExactly(olderSongId, newerSongId);
        assertThat(afterFirstView.slots()).extracting(Slot::isViewed).containsExactly(false, true);
        assertThat(after.myTodaySong().isViewed()).isTrue();
        assertThat(after.slots()).extracting(Slot::todaySongId).containsExactly(newerSongId, olderSongId);
        assertThat(after.slots()).extracting(Slot::isViewed).containsExactly(true, true);
        assertThat(viewRepository.findById(new TodaySongViewId(newerSongId, viewer)))
                .hasValueSatisfying(view -> assertThat(view.getViewedAt()).isEqualTo(HOME_SLOT_TIME.plusSeconds(2)));
        assertThat(queryService.getHomeSlots(otherViewer).slots()).allMatch(slot -> !slot.isViewed());
    }

    @Test
    void 팔로잉이_아홉_곡을_넘어도_모두_표시하고_비팔로잉은_제외한다() {
        // given
        Long viewer = createMemberForSongFixture();
        var request = prepareTrack(488_004L, "all-following-slots");
        List<Long> followingSongs = new ArrayList<>();
        for (int secondsAgo = 1; secondsAgo <= 10; secondsAgo++) {
            Long following = createMemberForSongFixture();
            jdbcTemplate.update("INSERT INTO member_follow (follower_id, following_id) VALUES (?, ?)", viewer, following);
            followingSongs.add(createSlot(following, request, HOME_SLOT_TIME.minusSeconds(secondsAgo)));
        }
        createSlot(createMemberForSongFixture(), request, HOME_SLOT_TIME.minusSeconds(1));
        when(clock.instant()).thenReturn(HOME_SLOT_TIME);
        Long viewedSong = followingSongs.removeFirst();
        commandService.recordView(viewer, viewedSong);
        followingSongs.add(viewedSong);

        // when
        var home = queryService.getHomeSlots(viewer);

        // then
        assertThat(home.slots()).allMatch(Slot::isFollowing)
                .extracting(Slot::todaySongId).containsExactlyElementsOf(followingSongs);
        assertThat(home.slots().getLast().isViewed()).isTrue();
    }

    @Test
    void 빈칸은_안_읽은_비팔로잉을_먼저_뽑고_모자라면_최근에_읽은_곡으로_채운다() {
        // given
        Long viewer = createMemberForSongFixture();
        var request = prepareTrack(488_005L, "viewed-slot-fallback");
        List<Long> followingSongs = new ArrayList<>();
        for (int secondsAgo = 1; secondsAgo <= 7; secondsAgo++) {
            Long following = createMemberForSongFixture();
            jdbcTemplate.update("INSERT INTO member_follow (follower_id, following_id) VALUES (?, ?)", viewer, following);
            followingSongs.add(createSlot(following, request, HOME_SLOT_TIME.minusSeconds(secondsAgo)));
        }
        Long matchingAuthor = createMemberForSongFixture();
        addGenre(viewer, "K-POP");
        addGenre(matchingAuthor, "K-POP");
        Long earlierView = createSlot(matchingAuthor, request, HOME_SLOT_TIME.minusSeconds(2));
        Long latestView = createSlot(createMemberForSongFixture(), request, HOME_SLOT_TIME.minusSeconds(3));
        Long unread = createSlot(createMemberForSongFixture(), request, HOME_SLOT_TIME.minusSeconds(4));
        Long viewedFollowing = followingSongs.removeFirst();
        when(clock.instant()).thenReturn(HOME_SLOT_TIME);
        commandService.recordView(viewer, earlierView);
        when(clock.instant()).thenReturn(HOME_SLOT_TIME.plusSeconds(1));
        commandService.recordView(viewer, viewedFollowing);
        when(clock.instant()).thenReturn(HOME_SLOT_TIME.plusSeconds(2));
        commandService.recordView(viewer, latestView);

        // when
        var home = queryService.getHomeSlots(viewer);

        // then
        followingSongs.addAll(List.of(unread, latestView, viewedFollowing));
        assertThat(home.slots()).hasSize(9).extracting(Slot::todaySongId).containsExactlyElementsOf(followingSongs);
        assertThat(home.slots().subList(6, 9)).extracting(Slot::source)
                .containsExactly(SlotSource.RECENT, SlotSource.RECENT, SlotSource.FOLLOWING);
        assertThat(home.slots().subList(6, 9)).extracting(Slot::isViewed).containsExactly(false, true, true);
    }

    @Test
    void 접근할_수_없거나_비활성인_곡은_읽음으로_저장하지_않는다() {
        // given
        Long viewer = createMemberForSongFixture();
        Long expiredAuthor = createMemberForSongFixture();
        Long archivedAuthor = createMemberForSongFixture();
        Long deletedAuthor = createMemberForSongFixture();
        Long blockedAuthor = createMemberForSongFixture();
        Long blockingAuthor = createMemberForSongFixture();
        Long hiddenAuthor = createMemberForSongFixture();
        var request = prepareTrack(488_002L, "view-inaccessible");
        Instant createdAt = HOME_SLOT_TIME.minusSeconds(10);
        Long expiredSong = createSlot(expiredAuthor, request, HOME_SLOT_TIME.minus(Duration.ofHours(24)));
        Long archivedSong = createSlot(archivedAuthor, request, createdAt);
        Long deletedSong = createSlot(deletedAuthor, request, createdAt);
        Long blockedSong = createSlot(blockedAuthor, request, createdAt);
        Long blockingSong = createSlot(blockingAuthor, request, createdAt);
        Long hiddenSong = createSlot(hiddenAuthor, request, createdAt);
        when(clock.instant()).thenReturn(HOME_SLOT_TIME);
        commandService.archiveTodaySong(archivedAuthor, archivedSong);
        commandService.deleteTodaySong(deletedAuthor, deletedSong);
        jdbcTemplate.update("INSERT INTO member_block (blocker_id, blocked_id, source) VALUES (?, ?, 'MANUAL')",
                viewer, blockedAuthor);
        jdbcTemplate.update("INSERT INTO member_block (blocker_id, blocked_id, source) VALUES (?, ?, 'MANUAL')",
                blockingAuthor, viewer);
        jdbcTemplate.update("UPDATE member SET report_count = 10 WHERE id = ?", hiddenAuthor);
        var unavailableSongs = List.of(expiredSong, archivedSong, deletedSong, blockedSong, blockingSong, hiddenSong, Long.MAX_VALUE);

        // when
        unavailableSongs.forEach(songId -> commandService.recordView(viewer, songId));

        // then
        assertThat(viewRepository.findAllById(
                unavailableSongs.stream().map(songId -> new TodaySongViewId(songId, viewer)).toList())).isEmpty();
    }

    @Test
    void 같은_곡의_동시_읽음_요청도_한_건만_기록한다() throws Exception {
        // given
        Long viewer = createMemberForSongFixture();
        Long author = createMemberForSongFixture();
        Long songId = createSlot(author, prepareTrack(488_003L, "view-concurrent"), HOME_SLOT_TIME.minusSeconds(1));
        when(clock.instant()).thenReturn(HOME_SLOT_TIME);
        CountDownLatch start = new CountDownLatch(2);

        // when
        try (ExecutorService workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> {
                start.countDown();
                start.await();
                commandService.recordView(viewer, songId);
                return null;
            });
            var second = workers.submit(() -> {
                start.countDown();
                start.await();
                commandService.recordView(viewer, songId);
                return null;
            });
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        }

        // then
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM today_song_view WHERE today_song_id = ? AND viewer_id = ?",
                Long.class, songId, viewer)).isOne();
        assertThat(queryService.getHomeSlots(viewer).slots()).singleElement().matches(Slot::isViewed);
    }

    @Test
    void 늦게_저장된_과거_요청은_최신_읽음_시각을_덮어쓰지_않는다() {
        // given
        Long viewer = createMemberForSongFixture();
        Long author = createMemberForSongFixture();
        Long songId = createSlot(author, prepareTrack(488_006L, "view-late-write"), HOME_SLOT_TIME.minusSeconds(10));
        when(clock.instant()).thenReturn(HOME_SLOT_TIME.plusSeconds(1));
        commandService.recordView(viewer, songId);

        // when
        when(clock.instant()).thenReturn(HOME_SLOT_TIME);
        commandService.recordView(viewer, songId);

        // then
        assertThat(viewRepository.findById(new TodaySongViewId(songId, viewer)))
                .hasValueSatisfying(view -> assertThat(view.getViewedAt()).isEqualTo(HOME_SLOT_TIME.plusSeconds(1)));
    }

    @Test
    void 반응_교체와_재전송은_최초_순서를_바꾸지_않고_같은_시각에도_커서가_이어진다() {
        // given
        Long owner = createMemberForSongFixture();
        Long songId = commandService.createTodaySong(owner, prepareTrack(389_001L, "reaction-order")).todaySongId();
        var heart = new TodaySongRequest.Reaction("heart");
        var fire = new TodaySongRequest.Reaction("fire");
        List<Long> reactors = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            when(clock.instant()).thenReturn(BEFORE_KST_MIDNIGHT.plusSeconds(i / 3));
            Long reactor = createMemberForSongFixture();
            reactors.add(reactor);
            commandService.react(reactor, songId, heart);
        }
        var first = queryService.getReactions(owner, songId, null, 20);

        // when
        Instant changedAt = BEFORE_KST_MIDNIGHT.plusSeconds(20);
        when(clock.instant()).thenReturn(changedAt);
        commandService.react(reactors.getFirst(), songId, fire);
        when(clock.instant()).thenReturn(changedAt.plusSeconds(10));
        commandService.react(reactors.getFirst(), songId, fire);
        var second = queryService.getReactions(owner, songId, first.pagination().nextCursor(), 20);
        var refreshed = queryService.getReactions(owner, songId, null, 20);
        var summary = queryService.getTodaySong(owner, songId).reactionSummary();
        var viewer = queryService.getTodaySong(reactors.getFirst(), songId);

        // then
        assertThat(first.count()).isEqualTo(21);
        assertThat(first.pagination().hasNext()).isTrue();
        assertThat(refreshed.reactions()).extracting(item -> item.memberId()).containsExactlyElementsOf(reactors.subList(0, 20));
        assertThat(refreshed.reactions().getFirst().emojiId()).isEqualTo("fire");
        assertThat(refreshed.reactions().getFirst().updatedAt()).isEqualTo(changedAt);
        assertThat(second.count()).isEqualTo(21);
        assertThat(second.reactions()).extracting(item -> item.memberId()).containsExactly(reactors.getLast());
        assertThat(second.pagination().nextCursor()).isNull();
        assertThat(second.pagination().hasNext()).isFalse();
        assertThat(summary.count()).isEqualTo(21);
        assertThat(summary.recentReactors()).extracting(item -> item.memberId())
                .containsExactly(reactors.get(20), reactors.get(19), reactors.get(18));
        assertThat(viewer.isMine()).isFalse();
        assertThat(viewer.reactionSummary()).isNull();
        assertThat(viewer.myReaction().myReactionEmojiId()).isEqualTo("fire");
    }

    @Test
    void 이전_시각의_요청이_뒤늦게_저장되어도_반응_수정_시각은_줄지_않는다() {
        // given
        Long owner = createMemberForSongFixture();
        Long viewer = createMemberForSongFixture();
        Long songId = commandService.createTodaySong(owner, prepareTrack(389_006L, "reaction-timestamps")).todaySongId();
        Instant firstSavedAt = BEFORE_KST_MIDNIGHT.plusSeconds(2);
        when(clock.instant()).thenReturn(firstSavedAt);
        commandService.react(viewer, songId, new TodaySongRequest.Reaction("heart"));

        // when
        when(clock.instant()).thenReturn(firstSavedAt.minusSeconds(1));
        commandService.react(viewer, songId, new TodaySongRequest.Reaction("fire"));

        // then
        assertThat(queryService.getReactions(owner, songId, null, 20).reactions()).singleElement()
                .satisfies(item -> {
                    assertThat(item.emojiId()).isEqualTo("fire");
                    assertThat(item.updatedAt()).isEqualTo(firstSavedAt);
                });
    }

    @Test
    void 상세_반응_집계_직후_저장된_반응은_다음_상세_조회에_반영한다() {
        // given
        Long owner = createMemberForSongFixture();
        Long viewer = createMemberForSongFixture();
        Long songId = commandService.createTodaySong(owner, prepareTrack(389_007L, "reaction-summary")).todaySongId();
        doAnswer(invocation -> {
            long count = (long) invocation.callRealMethod();
            saveReactionInNewTransaction(viewer, songId);
            return count;
        }).doCallRealMethod().when(reactionQueryRepository).countVisible(songId, owner);

        // when
        var first = queryService.getTodaySong(owner, songId).reactionSummary();
        var next = queryService.getTodaySong(owner, songId).reactionSummary();

        // then
        assertThat(first.count()).isZero();
        assertThat(first.recentReactors()).isEmpty();
        assertThat(next.count()).isOne();
        assertThat(next.recentReactors()).extracting(item -> item.memberId()).containsExactly(viewer);
    }

    @Test
    void 반응자_목록_조회_직후_저장된_반응은_다음_목록_조회에_반영한다() {
        // given
        Long owner = createMemberForSongFixture();
        Long viewer = createMemberForSongFixture();
        Long songId = commandService.createTodaySong(owner, prepareTrack(389_008L, "reaction-list")).todaySongId();
        doAnswer(invocation -> {
            var reactions = invocation.callRealMethod();
            saveReactionInNewTransaction(viewer, songId);
            return reactions;
        }).doCallRealMethod().when(reactionQueryRepository).findVisible(songId, owner, null, 21);

        // when
        var first = queryService.getReactions(owner, songId, null, 20);
        var next = queryService.getReactions(owner, songId, null, 20);

        // then
        assertThat(first.count()).isZero();
        assertThat(first.reactions()).isEmpty();
        assertThat(next.count()).isOne();
        assertThat(next.reactions()).extracting(item -> item.memberId()).containsExactly(viewer);
    }

    @Test
    void 본인_반응과_타인의_목록_조회는_거부하고_보관하면_반응을_보존하되_숨긴다() {
        // given
        Long owner = createMemberForSongFixture();
        Long viewer = createMemberForSongFixture();
        Long songId = commandService.createTodaySong(owner, prepareTrack(389_002L, "reaction-owner")).todaySongId();
        var request = new TodaySongRequest.Reaction("thumbs_up");

        // when, then
        assertSongError(() -> commandService.react(owner, songId, request), TodaySongErrorCode.TODAY_SONG_SELF_REACTION_FORBIDDEN);
        assertSongError(() -> queryService.getReactions(viewer, songId, null, 20), TodaySongErrorCode.TODAY_SONG_REACTIONS_FORBIDDEN);
        assertSongError(() -> queryService.getReactions(owner, songId, "bad_1", 20), TodaySongErrorCode.TODAY_SONG_INVALID_CURSOR);
        commandService.react(viewer, songId, request);
        commandService.archiveTodaySong(owner, songId);
        assertSongError(() -> queryService.getReactions(owner, songId, null, 20), TodaySongErrorCode.TODAY_SONG_NOT_FOUND);
        assertSongError(() -> commandService.react(viewer, songId, request), TodaySongErrorCode.TODAY_SONG_NOT_FOUND);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM today_song_reaction WHERE today_song_id = ?",
                Long.class, songId)).isOne();
    }

    @Test
    void 만료_시각에는_반응_전송과_목록_조회를_거부한다() {
        // given
        Long owner = createMemberForSongFixture();
        Long viewer = createMemberForSongFixture();
        var song = commandService.createTodaySong(owner, prepareTrack(389_003L, "reaction-expired"));
        var request = new TodaySongRequest.Reaction("heart");

        // when
        when(clock.instant()).thenReturn(song.expiresAt());

        // then
        assertSongError(() -> commandService.react(viewer, song.todaySongId(), request), TodaySongErrorCode.TODAY_SONG_EXPIRED);
        assertSongError(() -> queryService.getReactions(owner, song.todaySongId(), null, 20), TodaySongErrorCode.TODAY_SONG_NOT_FOUND);
    }

    @Test
    void 양방향_차단과_정지_회원은_반응_집계와_목록에서_제외한다() {
        // given
        Long owner = createMemberForSongFixture();
        Long first = createMemberForSongFixture();
        Long second = createMemberForSongFixture();
        Long suspended = createMemberForSongFixture();
        Long hidden = createMemberForSongFixture();
        Long songId = commandService.createTodaySong(owner, prepareTrack(389_004L, "reaction-block")).todaySongId();
        var request = new TodaySongRequest.Reaction("heart");
        for (Long reactor : List.of(first, second, suspended, hidden)) {
            commandService.react(reactor, songId, request);
        }

        // when
        jdbcTemplate.update("INSERT INTO member_block (blocker_id, blocked_id, source) VALUES (?, ?, 'MANUAL')", owner, first);
        jdbcTemplate.update("INSERT INTO member_block (blocker_id, blocked_id, source) VALUES (?, ?, 'MANUAL')", second, owner);
        jdbcTemplate.update("UPDATE member SET status = 'SUSPENDED', suspended_until = ? WHERE id = ?",
                Timestamp.from(BEFORE_KST_MIDNIGHT.plusSeconds(600)), suspended);
        jdbcTemplate.update("UPDATE member SET report_count = 10 WHERE id = ?", hidden);

        // then
        assertSongError(() -> queryService.getTodaySong(first, songId), TodaySongErrorCode.TODAY_SONG_NOT_FOUND);
        assertSongError(() -> commandService.react(second, songId, request), TodaySongErrorCode.TODAY_SONG_NOT_FOUND);
        assertSongError(() -> commandService.react(hidden, songId, request), TodaySongErrorCode.TODAY_SONG_NOT_FOUND);
        var summary = queryService.getTodaySong(owner, songId).reactionSummary();
        assertThat(summary.count()).isZero();
        assertThat(summary.recentReactors()).isEmpty();
        var list = queryService.getReactions(owner, songId, null, 20);
        assertThat(list.count()).isZero();
        assertThat(list.reactions()).isEmpty();
    }

    @Test
    void 같은_회원이_동시에_반응해도_하나만_저장한다() throws Exception {
        // given
        Long owner = createMemberForSongFixture();
        Long viewer = createMemberForSongFixture();
        Long songId = commandService.createTodaySong(owner, prepareTrack(389_005L, "reaction-concurrent")).todaySongId();
        CountDownLatch start = new CountDownLatch(2);

        // when
        try (ExecutorService workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> {
                start.countDown();
                start.await();
                return commandService.react(viewer, songId, new TodaySongRequest.Reaction("fire"));
            });
            var second = workers.submit(() -> {
                start.countDown();
                start.await();
                return commandService.react(viewer, songId, new TodaySongRequest.Reaction("heart"));
            });
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        }

        // then
        var list = queryService.getReactions(owner, songId, null, 20);
        assertThat(list.count()).isOne();
        assertThat(list.reactions()).singleElement().satisfies(item -> assertThat(item.emojiId()).isIn("heart", "fire"));
    }

    @Test
    void 반응_교체와_재시도는_읽음과_시각을_유지하고_새_반응은_같은_알림을_갱신한다() {
        // given
        Long owner = createMemberForSongFixture();
        Long first = createMemberForSongFixture();
        Long second = createMemberForSongFixture();
        Long songId = commandService.createTodaySong(owner, prepareTrack(491_001L, "notice-group")).todaySongId();
        commandService.react(first, songId, new TodaySongRequest.Reaction("heart"));
        var firstItem = notificationQueryService.findNotifications(owner, null, 20, NotificationCategory.MAJOR)
                .data().getFirst();
        jdbcTemplate.update("UPDATE notification SET read_at = clock_timestamp() WHERE id = ?", firstItem.notificationId());

        // when
        commandService.react(first, songId, new TodaySongRequest.Reaction("fire"));
        commandService.react(first, songId, new TodaySongRequest.Reaction("fire"));

        // then
        assertThat(notificationQueryService.findNotifications(owner, null, 20, NotificationCategory.MAJOR).data())
                .singleElement().satisfies(item -> {
                    assertThat(item.todaySongId()).isEqualTo(songId);
                    assertThat(item.albumImageUrl()).isEqualTo("https://image.example/cover.jpg");
                    assertThat(item.notificationId()).isEqualTo(firstItem.notificationId());
                    assertThat(item.actorCount()).isOne();
                    assertThat(item.reactionEmojiId()).isEqualTo("fire");
                    assertThat(item.createdAt()).isEqualTo(firstItem.createdAt());
                    assertThat(item.read()).isTrue();
                });

        commandService.react(second, songId, new TodaySongRequest.Reaction("heart"));
        assertThat(notificationQueryService.findNotifications(owner, null, 20, NotificationCategory.MAJOR).data())
                .singleElement().satisfies(item -> {
                    assertThat(item.notificationId()).isEqualTo(firstItem.notificationId());
                    assertThat(item.actorId()).isEqualTo(second);
                    assertThat(item.actorCount()).isEqualTo(2);
                    assertThat(item.reactionEmojiId()).isNull();
                    assertThat(item.createdAt()).isAfter(firstItem.createdAt());
                    assertThat(item.read()).isFalse();
                });
    }

    @Test
    void 보관한_곡의_알림은_유지하고_차단된_반응자는_집계에서_제외한다() {
        // given
        Long owner = createMemberForSongFixture();
        Long first = createMemberForSongFixture();
        Long second = createMemberForSongFixture();
        Long songId = commandService.createTodaySong(owner, prepareTrack(491_002L, "notice-block")).todaySongId();
        commandService.react(first, songId, new TodaySongRequest.Reaction("heart"));
        commandService.react(second, songId, new TodaySongRequest.Reaction("fire"));

        // when
        commandService.archiveTodaySong(owner, songId);
        memberCommandService.block(owner, second);

        // then
        assertThat(notificationQueryService.findNotifications(owner, null, 20, NotificationCategory.MAJOR).data())
                .singleElement().satisfies(item -> {
                    assertThat(item.todaySongId()).isEqualTo(songId);
                    assertThat(item.actorId()).isEqualTo(first);
                    assertThat(item.actorCount()).isOne();
                    assertThat(item.reactionEmojiId()).isEqualTo("heart");
                });
        memberCommandService.block(first, owner);
        assertThat(notificationQueryService.findNotifications(owner, null, 20, NotificationCategory.MAJOR).data()).isEmpty();
        assertThat(notificationQueryService.countUnread(owner)).isZero();
    }

    private void saveReactionInNewTransaction(Long viewer, Long songId) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.executeWithoutResult(status ->
                commandService.react(viewer, songId, new TodaySongRequest.Reaction("heart")));
    }

    private void assertSongError(Runnable action, TodaySongErrorCode expected) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(TodaySongException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(expected));
    }

    private Long createMemberForSongFixture() {
        Long memberId = createMember();
        songFixtureMemberIds.add(memberId);
        return memberId;
    }

    private Long createSlot(Long memberId, TodaySongRequest.Create request, Instant createdAt) {
        when(clock.instant()).thenReturn(createdAt);
        return commandService.createTodaySong(memberId, request).todaySongId();
    }

    private void addGenre(Long memberId, String name) {
        jdbcTemplate.update("""
                INSERT INTO member_genre (member_id, genre_id, display_order, created_at, updated_at)
                SELECT ?, id, display_order, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP FROM genre WHERE name = ?
                """, memberId, name);
    }

    private Long createMember() {
        return memberRepository.save(Member.create(MemberRole.USER)).getId();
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
