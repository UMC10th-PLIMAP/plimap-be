package com.example.plimap.domain.home.service.command;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.home.exception.HomeErrorCode;
import com.example.plimap.domain.home.exception.HomeException;
import com.example.plimap.domain.home.entity.MagazinePost;
import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.domain.home.enums.MagazineSlot;
import com.example.plimap.domain.home.enums.MagazineSyncStatus;
import com.example.plimap.domain.home.repository.magazine.MagazinePostRepository;
import com.example.plimap.domain.home.service.query.MagazineQueryService;
import com.example.plimap.global.external.instagram.InstagramClientException;
import com.example.plimap.global.external.instagram.InstagramMediaClient;
import com.example.plimap.global.external.instagram.dto.InstagramImage;
import com.example.plimap.global.external.instagram.dto.InstagramMediaResponse;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.mockito.InOrder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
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
    @MockitoBean
    private ProfileImageStorage storage;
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
        when(instagramMediaClient.downloadImage(anyString()))
                .thenReturn(new InstagramImage(new byte[]{1}, MediaType.IMAGE_JPEG));
        when(storage.getPublicUrlOrNull(startsWith("magazine/")))
                .thenAnswer(invocation -> "https://storage.test/" + invocation.getArgument(0));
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
                video("5", "🎧", "2026-12-15T10:00:00+0000"),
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
        assertThat(overview.posts().get(1).thumbnailUrl()).startsWith("https://storage.test/magazine/");

        HomeResponse.Magazine home = magazineQueryService.getHomeMagazine(null);
        assertThat(home.posts()).extracting(HomeResponse.MagazinePost::slot).containsExactly(
                MagazineSlot.NEW, MagazineSlot.POPULAR, MagazineSlot.PICK, MagazineSlot.STORY);
        assertThat(home.posts().get(0).imageUrls()).hasSize(2)
                .allMatch(url -> url.startsWith("https://storage.test/magazine/"));
        assertThat(home.posts().get(3).imageUrls()).containsExactly(home.posts().get(3).thumbnailUrl());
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
    void 썸네일_저장에_실패한_새_게시물은_다음_동기화_때_등록하고_저장한_썸네일은_다시_받지_않는다() {
        // given: 2의 다운로드만 실패
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                image("2", "- 2", "2026-12-12T10:00:00+0000"), image("1", "- 1", "2026-12-11T10:00:00+0000")));
        when(instagramMediaClient.downloadImage("https://cdn.test/2.jpg"))
                .thenThrow(new InstagramClientException("Instagram image download responded 403"))
                .thenReturn(new InstagramImage(new byte[]{1}, MediaType.IMAGE_JPEG));

        // when & then
        assertThat(magazineCommandService.sync().status()).isEqualTo(MagazineSyncStatus.SUCCESS);
        assertThat(magazineQueryService.getOverview().posts()).extracting(MagazineOverview.Post::title)
                .containsExactly("1");
        magazineCommandService.sync();
        assertThat(magazineQueryService.getOverview().posts()).extracting(MagazineOverview.Post::title)
                .containsExactly("2", "1");
        verify(instagramMediaClient, times(1)).downloadImage("https://cdn.test/1.jpg");
    }

    @Test
    void 썸네일을_옮기지_못한_기존_게시물은_CDN_주소로_남기고_다음_동기화_때_옮긴다() {
        // given: 배포 전에 들어온 게시물(객체 키 없음)
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(image("1", "- 1", "2026-12-11T10:00:00+0000")));
        magazineCommandService.sync();
        jdbcTemplate.update("UPDATE magazine_post SET thumbnail_object_key = NULL");
        when(instagramMediaClient.downloadImage("https://cdn.test/1.jpg"))
                .thenThrow(new InstagramClientException("Instagram image download responded 500"))
                .thenReturn(new InstagramImage(new byte[]{1}, MediaType.IMAGE_JPEG));

        // when & then
        magazineCommandService.sync();
        assertThat(magazineQueryService.getOverview().posts().getFirst().thumbnailUrl())
                .isEqualTo("https://cdn.test/1.jpg");
        magazineCommandService.sync();
        assertThat(magazineQueryService.getOverview().posts().getFirst().thumbnailUrl())
                .startsWith("https://storage.test/magazine/");
    }

    @Test
    void 카드뉴스_사진은_영상을_빼고_올린_순서대로_저장하고_다시_받지_않는다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                carousel("2", "- 겨울 플리\n\n본문 첫 줄\n둘째 줄 🎧\n\n#플리맵 #plimap", "2026-12-16T10:00:00+0000")));

        // when
        magazineCommandService.sync();
        magazineCommandService.sync();

        // then: 썸네일 1번, 사진 2번만 받는다
        InOrder inOrder = inOrder(instagramMediaClient);
        inOrder.verify(instagramMediaClient, times(2)).downloadImage("https://cdn.test/2-1.jpg");
        inOrder.verify(instagramMediaClient).downloadImage("https://cdn.test/2-3.jpg");
        verify(storage, times(3)).upload(anyString(), any(), any());
        MagazinePost post = magazinePostRepository.findAll().getFirst();
        MagazineDetail detail = magazineQueryService.getHomeMagazineDetail(post.getId());
        assertThat(detail.imageUrls()).containsExactlyElementsOf(
                post.getImageObjectKeys().stream().map(key -> "https://storage.test/" + key).toList()).hasSize(2);
        assertThat(detail.title()).isEqualTo("겨울 플리");
        assertThat(detail.body()).isEqualTo("본문 첫 줄\n둘째 줄 🎧");
        assertThat(detail.hashtags()).containsExactly("플리맵", "plimap");
    }

    @Test
    void 사진을_다_저장하지_못하면_CDN_주소로_보여_주고_다음_동기화_때_이어서_저장한다() {
        // given: 첫 장은 되고 마지막 장만 실패한다
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(carousel("2", "- 2", "2026-12-16T10:00:00+0000")));
        when(instagramMediaClient.downloadImage("https://cdn.test/2-3.jpg"))
                .thenThrow(new IllegalStateException("일시 오류"))
                .thenReturn(new InstagramImage(new byte[]{1}, MediaType.IMAGE_JPEG));

        // when
        magazineCommandService.sync();

        // then: 게시물은 등록되고, 먼저 저장한 첫 장은 남긴다
        MagazinePost partial = magazinePostRepository.findAll().getFirst();
        Long id = partial.getId();
        assertThat(partial.getImageObjectKeys()).hasSize(1);
        assertThat(magazineQueryService.getDetail(id).imageUrls())
                .containsExactly("https://cdn.test/2-1.jpg", "https://cdn.test/2-3.jpg");
        verify(storage, never()).delete(anyString());

        // when
        magazineCommandService.sync();

        // then: 첫 장은 다시 받지 않고(썸네일 1번, 사진 1번) 마지막 장만 이어서 저장한다
        verify(instagramMediaClient, times(2)).downloadImage("https://cdn.test/2-1.jpg");
        assertThat(magazinePostRepository.findAll().getFirst().getImageObjectKeys()).hasSize(2)
                .startsWith(partial.getImageObjectKeys().getFirst());
        assertThat(magazineQueryService.getDetail(id).imageUrls()).hasSize(2)
                .allMatch(url -> url.startsWith("https://storage.test/magazine/"));
        verify(storage, never()).delete(anyString());
    }

    @Test
    void 저장하다_만_게시물의_장수가_바뀌면_저장해_둔_사진을_버리고_처음부터_저장한다() {
        // given: 사진 3장 중 첫 장만 저장된 뒤, 그 첫 장이 인스타그램에서 빠진다
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(photos("a", "b", "c")), List.of(photos("b", "c")));
        when(instagramMediaClient.downloadImage("https://cdn.test/b.jpg")).thenThrow(new IllegalStateException("오류"));
        magazineCommandService.sync();
        String stale = magazinePostRepository.findAll().getFirst().getImageObjectKeys().getFirst();

        // when & then: 다시 실패해도 예전 첫 장을 새 첫 장으로 착각하지 않는다
        magazineCommandService.sync();
        assertThat(magazinePostRepository.findAll().getFirst().getImageObjectKeys()).isEmpty();
        verify(storage).delete(stale);
    }

    @Test
    void 겹친_동기화가_먼저_이어서_저장했으면_나중_실행이_저장한_사진만_지운다() {
        // given: 첫 장만 저장된 상태에서, A가 남은 장을 받는 사이 B가 먼저 끝낸다
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(photos("a", "b")));
        InstagramImage downloaded = new InstagramImage(new byte[]{1}, MediaType.IMAGE_JPEG);
        AtomicInteger calls = new AtomicInteger();
        when(instagramMediaClient.downloadImage("https://cdn.test/b.jpg")).thenAnswer(invocation -> {
            int call = calls.getAndIncrement();
            if (call == 0) {
                throw new IllegalStateException("일시 오류");
            }
            if (call == 1) {
                magazineCommandService.sync();
            }
            return downloaded;
        });
        magazineCommandService.sync();

        // when
        magazineCommandService.sync();

        // then
        List<String> objectKeys = magazinePostRepository.findAll().getFirst().getImageObjectKeys();
        assertThat(objectKeys).hasSize(2);
        objectKeys.forEach(key -> verify(storage, never()).delete(key));
        verify(storage, times(1)).delete(anyString());
    }

    @Test
    void 사진이_빠지거나_게시물이_지워지면_쓰지_않는_사진을_정리한다() {
        // given
        InstagramMediaResponse.Media full = carousel("2", "- 2", "2026-12-16T10:00:00+0000");
        InstagramMediaResponse.Media trimmed = new InstagramMediaResponse.Media(full.id(), full.caption(),
                full.mediaType(), full.mediaUrl(), null, full.permalink(), full.timestamp(), 0,
                new InstagramMediaResponse.Children(full.children().data().subList(0, 2)));
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(full), List.of(trimmed), List.of());
        magazineCommandService.sync();
        List<String> before = magazinePostRepository.findAll().getFirst().getImageObjectKeys();

        // when & then: 한 장이 빠지면 다시 저장하고 예전 사진을 지운다
        magazineCommandService.sync();
        MagazinePost post = magazinePostRepository.findAll().getFirst();
        assertThat(post.getImageObjectKeys()).hasSize(1).doesNotContainAnyElementsOf(before);
        before.forEach(key -> verify(storage).delete(key));

        // when & then: 게시물이 지워지면 썸네일과 사진을 모두 지운다
        magazineCommandService.sync();
        post.storedObjectKeys().forEach(key -> verify(storage).delete(key));
    }

    @Test
    void 첫_칸이_영상인_카드뉴스는_첫_사진을_썸네일로_쓴다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(new InstagramMediaResponse.Media("2", "- 2",
                "CAROUSEL_ALBUM", "https://cdn.test/2-1.mp4", null, "https://www.instagram.com/p/2/",
                "2026-12-16T10:00:00+0000", 0, new InstagramMediaResponse.Children(List.of(
                new InstagramMediaResponse.Child("VIDEO", "https://cdn.test/2-1.mp4", null),
                new InstagramMediaResponse.Child("IMAGE", "https://cdn.test/2-2.jpg", null))))));

        // when
        magazineCommandService.sync();

        // then
        verify(instagramMediaClient, never()).downloadImage("https://cdn.test/2-1.mp4");
        assertThat(magazinePostRepository.findAll()).extracting(MagazinePost::getThumbnailUrl)
                .containsExactly("https://cdn.test/2-2.jpg");
    }

    @Test
    void 숨긴_게시물_상세는_관리자만_조회한다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(image("1", "- 숨김", "2026-12-16T10:00:00+0000")));
        magazineCommandService.sync();
        Long id = magazinePostRepository.findAll().getFirst().getId();
        magazineCommandService.updateVisible(id, false);

        // when & then
        assertThat(magazineQueryService.getDetail(id).title()).isEqualTo("숨김");
        assertThatThrownBy(() -> magazineQueryService.getHomeMagazineDetail(id))
                .isInstanceOf(HomeException.class)
                .extracting("errorCode").isEqualTo(HomeErrorCode.MAGAZINE_POST_NOT_FOUND);
        assertThatThrownBy(() -> magazineQueryService.getDetail(-1L)).isInstanceOf(HomeException.class);
    }

    @Test
    void 지운_게시물의_썸네일과_겹친_동기화가_만든_썸네일은_정리한다() {
        // given: A가 목록을 받는 사이 B가 같은 게시물을 먼저 저장한다
        AtomicInteger calls = new AtomicInteger();
        when(instagramMediaClient.downloadImage("https://cdn.test/1.jpg")).thenAnswer(invocation -> {
            if (calls.getAndIncrement() == 0) {
                magazineCommandService.sync();
            }
            return new InstagramImage(new byte[]{1}, MediaType.IMAGE_JPEG);
        });
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(image("1", "- 1", "2026-12-11T10:00:00+0000")));
        magazineCommandService.sync();
        String used = jdbcTemplate.queryForObject("SELECT thumbnail_object_key FROM magazine_post", String.class);
        verify(storage, times(2)).upload(anyString(), any(), any());
        verify(storage, times(1)).delete(anyString());
        verify(storage, never()).delete(used);

        // when: 인스타에서 게시물이 지워진다
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of());
        magazineCommandService.sync();

        // then
        verify(storage).delete(used);
    }

    @Test
    void 타이틀이_없는_게시물은_홈에서_빠지고_노출_설정은_그대로이며_캡션을_고치면_다시_나온다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(image("1", "-\n🎧", "2026-12-17T10:00:00+0000")));

        // when & then
        magazineCommandService.sync();
        assertThat(magazineQueryService.getHomeMagazine(null).posts()).isEmpty();
        MagazineOverview.Post post = magazineQueryService.getOverview().posts().getFirst();
        assertThat(post.visible()).isTrue();
        assertThat(post.captionValid()).isFalse();

        when(instagramMediaClient.fetchAllMedia())
                .thenReturn(List.of(image("1", "-\n🎧 고친 문구", "2026-12-17T10:00:00+0000")));
        magazineCommandService.sync();
        assertThat(magazineQueryService.getHomeMagazine(null).posts()).extracting(HomeResponse.MagazinePost::title)
                .containsExactly("고친 문구");
    }

    @Test
    void 덜_온_응답_뒤에_같은_게시물이_다시_와도_쓰지_않는_썸네일을_남기지_않는다() {
        // given
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(
                new InstagramMediaResponse.Media("1", null, null, null, null, null, null, null, null),
                image("1", "- 1", "2026-12-11T10:00:00+0000")));

        // when
        magazineCommandService.sync();

        // then: 이번에는 등록하지 않고 업로드도 하지 않는다
        assertThat(magazineQueryService.getOverview().posts()).isEmpty();
        verify(storage, never()).upload(anyString(), any(), any());
    }

    @Test
    void 반영에_실패하면_방금_저장한_썸네일을_지운다() {
        // given: 게시 시각을 읽지 못해 트랜잭션이 되돌아간다
        when(instagramMediaClient.fetchAllMedia()).thenReturn(List.of(image("1", "- 1", "잘못된 시각")));

        // when & then
        assertThat(magazineCommandService.sync().status()).isEqualTo(MagazineSyncStatus.FAILED);
        verify(storage).upload(anyString(), any(), any());
        verify(storage).delete(startsWith("magazine/"));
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

    private static InstagramMediaResponse.Media photos(String... names) {
        return new InstagramMediaResponse.Media("2", "- 2", "CAROUSEL_ALBUM", null, null,
                "https://www.instagram.com/p/2/", "2026-12-16T10:00:00+0000", 0,
                new InstagramMediaResponse.Children(Arrays.stream(names)
                        .map(name -> new InstagramMediaResponse.Child("IMAGE", "https://cdn.test/" + name + ".jpg", null))
                        .toList()));
    }

    private static InstagramMediaResponse.Media carousel(String id, String caption, String timestamp) {
        return new InstagramMediaResponse.Media(id, caption, "CAROUSEL_ALBUM", "https://cdn.test/" + id + "-1.jpg",
                null, "https://www.instagram.com/p/" + id + "/", timestamp, 0,
                new InstagramMediaResponse.Children(List.of(
                        new InstagramMediaResponse.Child("IMAGE", "https://cdn.test/" + id + "-1.jpg", null),
                        new InstagramMediaResponse.Child("VIDEO", "https://cdn.test/" + id + "-2.mp4",
                                "https://cdn.test/" + id + "-2-thumb.jpg"),
                        new InstagramMediaResponse.Child("IMAGE", "https://cdn.test/" + id + "-3.jpg", null))));
    }
}
