package com.example.plimap.domain.home.service.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.domain.home.entity.MagazinePost;
import com.example.plimap.domain.home.enums.MagazineSlot;
import com.example.plimap.domain.home.repository.magazine.MagazinePostRepository;
import com.example.plimap.domain.home.repository.magazine.MagazineSyncStateRepository;
import com.example.plimap.domain.home.service.query.impl.MagazineQueryServiceImpl;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MagazineQueryServiceImplTest {

    private static final int RANDOM_REPEAT = 20;
    private static final Instant NOW = Instant.parse("2026-12-22T03:00:00Z");

    @Mock
    private MagazinePostRepository posts;

    @Mock
    private MagazineSyncStateRepository syncStates;

    @Mock
    private ProfileImageStorage storage;

    private MagazineQueryServiceImpl magazineQueryService;

    @BeforeEach
    void setUp() {
        magazineQueryService = new MagazineQueryServiceImpl(posts, syncStates, storage, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void PICK_후보가_없으면_PICK_슬롯을_생략한다() {
        // given: 고정 슬롯 3개를 뺀 나머지는 영상과 타이틀 없는 게시물뿐
        givenVisible(newest(5), popular(4), post(2, "영상", "VIDEO", 10, 0), post(1, null, "IMAGE", 10, 0), story(3));

        // when
        List<HomeResponse.MagazinePost> result = magazineQueryService.getHomeMagazine(null).posts();

        // then
        assertThat(result).extracting(HomeResponse.MagazinePost::slot)
                .containsExactly(MagazineSlot.NEW, MagazineSlot.POPULAR, MagazineSlot.STORY);
        assertThat(result).extracting(HomeResponse.MagazinePost::curationId).containsExactly(5L, 4L, 3L);
    }

    @Test
    void PICK_후보가_하나면_제외_ID와_같아도_노출한다() {
        // given
        givenVisible(newest(4), popular(3), image(1), story(2));

        // when
        Long pick = pickId(1L);

        // then
        assertThat(pick).isEqualTo(1L);
    }

    @RepeatedTest(RANDOM_REPEAT)
    void PICK_후보가_여러_개면_제외_ID를_뺀_나머지에서_고른다() {
        // given
        givenVisible(newest(6), popular(5), image(3), image(2), image(1), story(4));

        // when
        Long pick = pickId(2L);

        // then
        assertThat(pick).isIn(3L, 1L);
    }

    @RepeatedTest(RANDOM_REPEAT)
    void 제외_ID가_후보에_없으면_고정_슬롯은_그대로_두고_후보에서_고른다() {
        // given
        givenVisible(newest(5), popular(4), image(2), image(1), story(3));

        // when: 고정 슬롯(NEW) 게시물의 ID를 제외 ID로 보낸다
        List<HomeResponse.MagazinePost> result = magazineQueryService.getHomeMagazine(5L).posts();

        // then
        assertThat(result).extracting(HomeResponse.MagazinePost::slot).containsExactly(
                MagazineSlot.NEW, MagazineSlot.POPULAR, MagazineSlot.PICK, MagazineSlot.STORY);
        assertThat(result.get(0).curationId()).isEqualTo(5L);
        assertThat(result.get(1).curationId()).isEqualTo(4L);
        assertThat(result.get(2).curationId()).isIn(2L, 1L);
        assertThat(result.get(3).curationId()).isEqualTo(3L);
    }

    @RepeatedTest(RANDOM_REPEAT)
    void 고정_슬롯과_PICK에_같은_게시물을_배정하지_않는다() {
        // given
        givenVisible(newest(5), popular(4), image(2), image(1), story(3));

        // when
        List<HomeResponse.MagazinePost> result = magazineQueryService.getHomeMagazine(null).posts();

        // then
        assertThat(result).hasSize(4);
        assertThat(result).extracting(HomeResponse.MagazinePost::curationId).doesNotHaveDuplicates();
    }

    @Test
    void 썸네일은_저장한_주소를_쓰고_아직_옮기지_못한_게시물은_CDN_주소를_쓴다() {
        // given
        MagazinePost stored = newest(2);
        stored.storeThumbnail("magazine/key.jpg");
        givenVisible(stored, story(1));
        when(storage.getPublicUrlOrNull(null)).thenReturn(null);
        when(storage.getPublicUrlOrNull("magazine/key.jpg")).thenReturn("https://storage.test/magazine/key.jpg");

        // when
        List<HomeResponse.MagazinePost> result = magazineQueryService.getHomeMagazine(null).posts();

        // then
        assertThat(result).extracting(HomeResponse.MagazinePost::thumbnailUrl)
                .containsExactly("https://storage.test/magazine/key.jpg", "https://cdn.test/1.jpg");
    }

    private void givenVisible(MagazinePost... visible) {
        when(posts.findAllByVisibleTrueOrderByPostedAtDescIdDesc()).thenReturn(List.of(visible));
    }

    private Long pickId(Long excludeCurationId) {
        return magazineQueryService.getHomeMagazine(excludeCurationId).posts().stream()
                .filter(post -> post.slot() == MagazineSlot.PICK)
                .findFirst()
                .orElseThrow()
                .curationId();
    }

    private static MagazinePost newest(long id) {
        return post(id, "타이틀 " + id, "IMAGE", 1, 0);
    }

    private static MagazinePost popular(long id) {
        return post(id, "타이틀 " + id, "IMAGE", 9, 100);
    }

    private static MagazinePost story(long id) {
        return post(id, "타이틀 " + id, "IMAGE", 40, 0);
    }

    // 고정 슬롯에 들지 않는 PICK 후보
    private static MagazinePost image(long id) {
        return post(id, "타이틀 " + id, "IMAGE", 10, 0);
    }

    private static MagazinePost post(long id, String title, String mediaType, int daysAgo, int likeCount) {
        MagazinePost post = MagazinePost.create("ig-" + id, null, title, mediaType, "https://cdn.test/" + id + ".jpg",
                List.of("https://cdn.test/" + id + ".jpg"), "https://www.instagram.com/p/" + id + "/",
                NOW.minus(Duration.ofDays(daysAgo)), likeCount);
        ReflectionTestUtils.setField(post, "id", id);
        return post;
    }
}
