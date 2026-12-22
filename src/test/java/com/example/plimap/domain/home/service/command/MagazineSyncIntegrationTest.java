package com.example.plimap.domain.home.service.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.domain.home.enums.MagazineSlot;
import com.example.plimap.domain.home.enums.MagazineSyncStatus;
import com.example.plimap.domain.home.repository.magazine.MagazinePostRepository;
import com.example.plimap.domain.home.service.query.MagazineQueryService;
import com.example.plimap.global.external.instagram.InstagramClientException;
import com.example.plimap.global.external.instagram.InstagramMediaClient;
import com.example.plimap.global.external.instagram.dto.InstagramMediaResponse;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// 동기화는 외부 호출과 트랜잭션을 나눠 쓰므로 테스트 트랜잭션 없이 실제 커밋으로 검증한다.
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
class MagazineSyncIntegrationTest {

    @MockitoBean
    private InstagramMediaClient instagramMediaClient;
    @Autowired
    private MagazineCommandService magazineCommandService;
    @Autowired
    private MagazineQueryService magazineQueryService;
    @Autowired
    private MagazinePostRepository magazinePostRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @TestBean
    private Clock clock;
    private static final AtomicReference<Instant> NOW = new AtomicReference<>();

    // 슬롯은 경과일로 정해지므로 테스트마다 현재 시각을 고정한다.
    static Clock clock() {
        return new MovableClock(ZoneOffset.UTC);
    }

    @BeforeEach
    void setUp() {
        NOW.set(Instant.parse("2026-12-18T12:00:00Z"));
    }

    @AfterEach
    void tearDown() {
        magazinePostRepository.deleteAll();
        jdbcTemplate.update("UPDATE magazine_sync_state SET last_synced_at = NULL, last_status = NULL, last_error = NULL");
    }

    @Test
    void 동기화는_새_게시물을_노출로_추가하고_기준에_맞는_슬롯을_배정한다() {
        // given: 가장 최신은 캐러셀, 그다음은 영상. 4는 좋아요가 가장 많고 1은 30일이 지났다
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                carousel("6", "- 겨울 플리\n본문", "2026-12-16T10:00:00+0000"),
                video("5", "본문만 있는 캡션", "2026-12-15T10:00:00+0000"),
                image("4", "- 넷째", "2026-12-14T10:00:00+0000", 50),
                image("3", "- 셋째", "2026-12-13T10:00:00+0000"),
                image("2", "- 둘째", "2026-12-12T10:00:00+0000"),
                image("1", "- 첫째", "2026-11-01T10:00:00+0000")));

        // when
        MagazineSyncStatus status = magazineCommandService.sync().status();

        // then
        assertThat(status).isEqualTo(MagazineSyncStatus.SUCCESS);
        MagazineOverview overview = magazineQueryService.getOverview();
        assertThat(overview.sync().status()).isEqualTo(MagazineSyncStatus.SUCCESS);
        assertThat(overview.sync().lastSyncedAt()).isNotNull();
        assertThat(overview.posts()).extracting(MagazineOverview.Post::slot).containsExactly(
                MagazineSlot.NEW, null, MagazineSlot.POPULAR, null, null, MagazineSlot.STORY);
        assertThat(overview.posts()).allMatch(MagazineOverview.Post::visible);
        assertThat(overview.posts().get(0).title()).isEqualTo("겨울 플리");
        assertThat(overview.posts().get(1).captionValid()).isFalse();
        assertThat(overview.posts().get(1).thumbnailUrl()).isEqualTo("https://cdn.test/5-thumb.jpg");

        HomeResponse.Magazine home = magazineQueryService.getHomeMagazine(null);
        assertThat(home.posts()).extracting(HomeResponse.MagazinePost::slot).containsExactly(
                MagazineSlot.NEW, MagazineSlot.POPULAR, MagazineSlot.PICK, MagazineSlot.STORY);
        assertThat(home.posts().get(0).imageUrls())
                .containsExactly("https://cdn.test/6-1.jpg", "https://cdn.test/6-2-thumb.jpg");
        assertThat(home.posts().get(3).imageUrls()).containsExactly("https://cdn.test/1.jpg");
    }

    @Test
    void PICK은_고정_슬롯에_없는_게시물_중에서_조회마다_고르고_직전_PICK을_뺀다() {
        // given: 8은 NEW, 7은 POPULAR(좋아요 1위). 나머지 중 3·2만 후보(영상, 타이틀 없음, 숨김은 제외)
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                image("8", "- 8", "2026-12-18T10:00:00+0000"),
                image("7", "- 7", "2026-12-17T10:00:00+0000", 50),
                image("6", "- 6", "2026-11-01T10:00:00+0000"),
                video("5", "- 영상", "2026-12-15T10:00:00+0000"),
                image("4", null, "2026-12-14T10:00:00+0000"),
                image("3", "- 3", "2026-12-13T10:00:00+0000"),
                carousel("2", "- 2", "2026-12-12T10:00:00+0000"),
                image("1", "- 숨김", "2026-12-11T10:00:00+0000")));
        magazineCommandService.sync();
        List<MagazineOverview.Post> all = magazineQueryService.getOverview().posts();
        magazineCommandService.updateVisible(idOf(all, "숨김"), false);
        Long third = idOf(all, "3");
        Long second = idOf(all, "2");

        // when
        Set<Long> picked = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            picked.add(pickId(null));
        }

        // then
        assertThat(picked).containsExactlyInAnyOrder(third, second);
        for (int i = 0; i < 20; i++) {
            assertThat(pickId(third)).isEqualTo(second);
            assertThat(pickId(second)).isEqualTo(third);
        }
        // 고정 슬롯 게시물이나 없는 ID를 보내도 결과에 영향이 없다.
        assertThat(pickId(all.get(0).id())).isIn(third, second);
        assertThat(pickId(-1L)).isIn(third, second);
        assertThat(magazineQueryService.getHomeMagazine(all.get(0).id()).posts().getFirst().curationId())
                .isEqualTo(all.get(0).id());
    }

    @Test
    void PICK_후보가_하나면_직전_PICK이어도_보여_주고_없으면_생략한다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                image("4", "- 4", "2026-12-14T10:00:00+0000"),
                image("3", "- 3", "2026-12-13T10:00:00+0000", 50),
                image("2", "- 2", "2026-12-12T10:00:00+0000"),
                image("1", "- 1", "2026-11-01T10:00:00+0000")));
        magazineCommandService.sync();
        Long only = idOf(magazineQueryService.getOverview().posts(), "2");

        // when & then
        assertThat(pickId(only)).isEqualTo(only);
        magazineCommandService.updateVisible(only, false);
        assertThat(magazineQueryService.getHomeMagazine(null).posts()).extracting(HomeResponse.MagazinePost::slot)
                .containsExactly(MagazineSlot.NEW, MagazineSlot.POPULAR, MagazineSlot.STORY);
    }

    @Test
    void STORY는_하루_동안_유지하고_날짜가_바뀌면_돌아가며_숨기면_바로_다시_고른다() {
        // given: 30일이 지난 게시물 3개. 좋아요는 3, 2, 1 순
        List<InstagramMediaResponse.Media> media = List.of(
                image("3", "- 3", "2026-11-03T10:00:00+0000", 30),
                image("2", "- 2", "2026-11-02T10:00:00+0000", 20),
                image("1", "- 1", "2026-11-01T10:00:00+0000", 10));
        when(instagramMediaClient.fetchAllMedia()).thenReturn(media);

        // when & then: 첫날은 좋아요 1위, 같은 날 순위가 바뀌어도 유지
        magazineCommandService.sync();
        assertThat(storyTitle()).isEqualTo("3");
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(media.get(0), media.get(1),
                image("1", "- 1", "2026-11-01T10:00:00+0000", 99)));
        magazineCommandService.sync();
        assertThat(storyTitle()).isEqualTo("3");
        assertThat(revisitedOn("3")).isEqualTo(LocalDate.of(2026, 12, 18));
        assertThat(revisitedOn("1")).isNull();

        // KST 날짜가 바뀌면 동기화 전에도 다음 게시물이고, 동기화가 실패해도 날짜를 기록한다
        NOW.set(Instant.parse("2026-12-18T15:00:00Z"));
        assertThat(storyTitle()).isEqualTo("1");
        when(instagramMediaClient.fetchAllMedia()).thenThrow(new InstagramClientException("responded 500"));
        magazineCommandService.sync();
        assertThat(revisitedOn("1")).isEqualTo(LocalDate.of(2026, 12, 19));

        // 오늘의 STORY를 숨기면 동기화를 기다리지 않고 다시 고른다
        magazineCommandService.updateVisible(idOf(magazineQueryService.getOverview().posts(), "1"), false);
        assertThat(storyTitle()).isEqualTo("2");
        assertThat(revisitedOn("2")).isEqualTo(LocalDate.of(2026, 12, 19));

        // 숨긴 게시물을 같은 날 다시 노출해도(좋아요가 더 많아도) 바뀐 STORY를 유지한다
        magazineCommandService.updateVisible(idOf(magazineQueryService.getOverview().posts(), "1"), true);
        assertThat(storyTitle()).isEqualTo("2");
    }

    @Test
    void 날짜가_바뀐_뒤_첫_동기화에서_좋아요_순위가_바뀌어도_이미_나간_STORY를_유지한다() {
        // given: 재추천한 적 없는 게시물 2개. 홈에는 좋아요가 많은 2가 나간다
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                image("2", "- 2", "2026-11-02T10:00:00+0000", 10), image("1", "- 1", "2026-11-01T10:00:00+0000", 9)));
        magazineCommandService.sync();
        jdbcTemplate.update("UPDATE magazine_post SET last_revisited_on = NULL");
        assertThat(storyTitle()).isEqualTo("2");

        // when
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                image("2", "- 2", "2026-11-02T10:00:00+0000", 10), image("1", "- 1", "2026-11-01T10:00:00+0000", 11)));
        magazineCommandService.sync();

        // then
        assertThat(storyTitle()).isEqualTo("2");
        assertThat(revisitedOn("2")).isEqualTo(LocalDate.of(2026, 12, 18));
        assertThat(revisitedOn("1")).isNull();
    }

    @Test
    void 날짜가_바뀐_뒤_동기화_전에_다른_게시물을_노출해도_이미_나간_STORY를_유지한다() {
        // given: 2는 숨김이라 홈에 1이 나간다. 2는 재추천한 적이 없고 좋아요가 더 많다
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                image("2", "- 2", "2026-11-02T10:00:00+0000", 20), image("1", "- 1", "2026-11-01T10:00:00+0000", 10)));
        magazineCommandService.sync();
        Long hiddenId = idOf(magazineQueryService.getOverview().posts(), "2");
        magazineCommandService.updateVisible(hiddenId, false);
        jdbcTemplate.update("UPDATE magazine_post SET last_revisited_on = NULL");
        NOW.set(Instant.parse("2026-12-18T15:00:00Z"));
        assertThat(storyTitle()).isEqualTo("1");

        // when
        magazineCommandService.updateVisible(hiddenId, true);

        // then
        assertThat(storyTitle()).isEqualTo("1");
        assertThat(revisitedOn("2")).isNull();
    }

    @Test
    void 동기화가_돌지_않아도_홈_조회로_STORY를_확정해_날마다_바뀐다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                image("2", "- 2", "2026-11-02T10:00:00+0000", 20), image("1", "- 1", "2026-11-01T10:00:00+0000", 10)));
        magazineCommandService.sync();
        jdbcTemplate.update("UPDATE magazine_post SET last_revisited_on = NULL");

        // when & then: 이후 동기화 없이 홈 조회만 한다
        magazineCommandService.confirmTodayStory();
        assertThat(storyTitle()).isEqualTo("2");
        assertThat(revisitedOn("2")).isEqualTo(LocalDate.of(2026, 12, 18));

        NOW.set(Instant.parse("2026-12-18T15:00:00Z"));
        magazineCommandService.confirmTodayStory();
        magazineCommandService.confirmTodayStory();
        assertThat(storyTitle()).isEqualTo("1");
        assertThat(revisitedOn("1")).isEqualTo(LocalDate.of(2026, 12, 19));
        assertThat(revisitedOn("2")).isEqualTo(LocalDate.of(2026, 12, 18));
    }

    @Test
    void 좋아요_수가_오지_않으면_마지막_값을_유지한다() {
        // given
        when(instagramMediaClient.fetchAllMedia())
                .thenReturn(List.of(image("1", "- 1", "2026-12-11T10:00:00+0000", 7)))
                .thenReturn(List.of(image("1", "- 1", "2026-12-11T10:00:00+0000", null)));

        // when
        magazineCommandService.sync();
        magazineCommandService.sync();

        // then
        assertThat(jdbcTemplate.queryForObject("SELECT like_count FROM magazine_post", Integer.class)).isEqualTo(7);
    }

    @Test
    void 다시_동기화하면_노출_여부는_유지하고_인스타에서_지운_게시물은_지운다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                image("2", "- 둘째", "2026-12-12T10:00:00+0000"),
                image("1", "- 첫째", "2026-12-11T10:00:00+0000")));
        magazineCommandService.sync();
        Long hiddenId = magazineQueryService.getOverview().posts().get(1).id();
        magazineCommandService.updateVisible(hiddenId, false);
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                image("3", "- 셋째", "2026-12-13T10:00:00+0000"),
                image("1", "- 첫째 수정", "2026-12-11T10:00:00+0000")));

        // when
        magazineCommandService.sync();

        // then
        List<MagazineOverview.Post> posts = magazineQueryService.getOverview().posts();
        assertThat(posts).extracting(MagazineOverview.Post::title).containsExactly("셋째", "첫째 수정");
        assertThat(posts.get(1).id()).isEqualTo(hiddenId);
        assertThat(posts.get(1).visible()).isFalse();
        assertThat(posts.get(1).slot()).isNull();
        assertThat(magazineQueryService.getHomeMagazine(null).posts()).extracting(HomeResponse.MagazinePost::title)
                .containsExactly("셋째");
    }

    @Test
    void 같은_게시물이_두_번_와도_한_번만_반영하고_덜_온_게시물은_지우지_않는다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(image("1", "- 첫째", "2026-12-11T10:00:00+0000")));
        magazineCommandService.sync();
        var incomplete = new InstagramMediaResponse.Media("1", "- 첫째", "IMAGE", null, null, null, null, null, null);
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                image("2", "- 둘째", "2026-12-12T10:00:00+0000"),
                image("2", "- 둘째", "2026-12-12T10:00:00+0000"),
                incomplete));

        // when
        MagazineSyncStatus status = magazineCommandService.sync().status();

        // then
        assertThat(status).isEqualTo(MagazineSyncStatus.SUCCESS);
        assertThat(magazineQueryService.getOverview().posts()).extracting(MagazineOverview.Post::title)
                .containsExactly("둘째", "첫째");
    }

    @Test
    void 인스타_호출이_실패하면_기존_게시물을_두고_실패를_기록한다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(image("1", "- 첫째", "2026-12-11T10:00:00+0000")));
        magazineCommandService.sync();
        when(instagramMediaClient.fetchAllMedia()).thenThrow(new InstagramClientException("Instagram media API responded 400"));

        // when
        MagazineSyncStatus status = magazineCommandService.sync().status();

        // then
        assertThat(status).isEqualTo(MagazineSyncStatus.FAILED);
        MagazineOverview overview = magazineQueryService.getOverview();
        assertThat(overview.sync().status()).isEqualTo(MagazineSyncStatus.FAILED);
        assertThat(overview.posts()).hasSize(1);
        assertThat(jdbcTemplate.queryForObject("SELECT last_error FROM magazine_sync_state", String.class))
                .contains("400");
    }

    @Test
    void 늦게_시작한_동기화가_먼저_반영되면_오래된_목록은_반영하지_않는다() {
        // given: A가 목록을 받는 사이 B가 새 게시물 2를 받아 먼저 반영한다.
        AtomicInteger calls = new AtomicInteger();
        when(instagramMediaClient.fetchAllMedia()).thenAnswer(invocation -> {
            if (calls.getAndIncrement() == 0) {
                magazineCommandService.sync();
                return List.of(image("1", "- 첫째", "2026-12-11T10:00:00+0000"));
            }
            return List.of(image("2", "- 둘째", "2026-12-12T10:00:00+0000"),
                    image("1", "- 첫째", "2026-12-11T10:00:00+0000"));
        });

        // when
        magazineCommandService.sync();

        // then
        assertThat(magazineQueryService.getOverview().posts()).extracting(MagazineOverview.Post::title)
                .containsExactly("둘째", "첫째");
    }

    @Test
    void 먼저_시작한_동기화의_실패는_늦게_시작한_동기화의_성공을_덮어쓰지_않는다() {
        // given: A가 목록을 받는 사이 B가 성공을 기록하고, 그 뒤 A는 실패한다.
        AtomicInteger calls = new AtomicInteger();
        when(instagramMediaClient.fetchAllMedia()).thenAnswer(invocation -> {
            if (calls.getAndIncrement() == 0) {
                magazineCommandService.sync();
                throw new InstagramClientException("Instagram media API responded 500");
            }
            return List.of(image("1", "- 첫째", "2026-12-11T10:00:00+0000"));
        });

        // when
        MagazineSyncStatus status = magazineCommandService.sync().status();

        // then: A의 결과는 실패지만, 저장된 상태와 게시물은 B의 성공 그대로다.
        assertThat(status).isEqualTo(MagazineSyncStatus.FAILED);
        MagazineOverview overview = magazineQueryService.getOverview();
        assertThat(overview.sync().status()).isEqualTo(MagazineSyncStatus.SUCCESS);
        assertThat(overview.posts()).hasSize(1);
    }

    @Test
    void id_없는_게시물이_오면_기존_게시물을_두고_실패로_기록한다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(image("1", "- 첫째", "2026-12-11T10:00:00+0000")));
        magazineCommandService.sync();
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(image(null, "- 이상함", "2026-12-12T10:00:00+0000")));

        // when
        MagazineSyncStatus status = magazineCommandService.sync().status();

        // then
        assertThat(status).isEqualTo(MagazineSyncStatus.FAILED);
        assertThat(magazineQueryService.getOverview().posts()).hasSize(1);
    }

    @Test
    void 한_번도_동기화하지_않았으면_상태가_비어_있다() {
        // when
        MagazineOverview overview = magazineQueryService.getOverview();

        // then
        assertThat(overview.posts()).isEmpty();
        assertThat(overview.sync().status()).isNull();
        assertThat(overview.sync().lastSyncedAt()).isNull();
        assertThat(magazineQueryService.getHomeMagazine(null).posts()).isEmpty();
    }

    private Long pickId(Long excludeCurationId) {
        return magazineQueryService.getHomeMagazine(excludeCurationId).posts().stream()
                .filter(post -> post.slot() == MagazineSlot.PICK)
                .map(HomeResponse.MagazinePost::curationId)
                .findFirst().orElseThrow();
    }

    private String storyTitle() {
        return magazineQueryService.getHomeMagazine(null).posts().stream()
                .filter(post -> post.slot() == MagazineSlot.STORY)
                .map(HomeResponse.MagazinePost::title)
                .findFirst().orElseThrow();
    }

    private LocalDate revisitedOn(String instagramId) {
        return jdbcTemplate.queryForObject(
                "SELECT last_revisited_on FROM magazine_post WHERE instagram_id = ?", LocalDate.class, instagramId);
    }

    private static Long idOf(List<MagazineOverview.Post> posts, String title) {
        return posts.stream().filter(post -> title.equals(post.title())).findFirst().orElseThrow().id();
    }

    private static final class MovableClock extends Clock {

        private final ZoneId zone;

        private MovableClock(ZoneId zone) {
            this.zone = zone;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MovableClock(zone);
        }

        @Override
        public Instant instant() {
            Instant now = NOW.get();
            return now == null ? Instant.now() : now;
        }
    }

    private static InstagramMediaResponse.Media image(String id, String caption, String timestamp) {
        return image(id, caption, timestamp, 0);
    }

    private static InstagramMediaResponse.Media image(String id, String caption, String timestamp, Integer likeCount) {
        return new InstagramMediaResponse.Media(id, caption, "IMAGE", "https://cdn.test/" + id + ".jpg", null,
                "https://www.instagram.com/p/" + id + "/", timestamp, likeCount, null);
    }

    private static InstagramMediaResponse.Media video(String id, String caption, String timestamp) {
        return new InstagramMediaResponse.Media(id, caption, "VIDEO", "https://cdn.test/" + id + ".mp4",
                "https://cdn.test/" + id + "-thumb.jpg", "https://www.instagram.com/p/" + id + "/", timestamp, 0, null);
    }

    private static InstagramMediaResponse.Media carousel(String id, String caption, String timestamp) {
        return new InstagramMediaResponse.Media(id, caption, "CAROUSEL_ALBUM", "https://cdn.test/" + id + "-1.jpg",
                null, "https://www.instagram.com/p/" + id + "/", timestamp, 0,
                new InstagramMediaResponse.Children(List.of(
                        new InstagramMediaResponse.Child("IMAGE", "https://cdn.test/" + id + "-1.jpg", null),
                        new InstagramMediaResponse.Child("VIDEO", "https://cdn.test/" + id + "-2.mp4",
                                "https://cdn.test/" + id + "-2-thumb.jpg"))));
    }
}
