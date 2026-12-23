package com.example.plimap.domain.home.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.home.entity.MagazinePost;
import com.example.plimap.domain.home.enums.MagazineSlot;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class MagazineSlotPolicyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);

    @Test
    void 오늘은_KST_날짜로_정한다() {
        // given: UTC로는 21일, KST로는 22일 0시
        Clock clock = Clock.fixed(Instant.parse("2026-12-21T15:00:00Z"), ZoneOffset.UTC);

        // when & then
        assertThat(MagazineSlotPolicy.today(clock)).isEqualTo(TODAY);
    }

    @Test
    void 기획_예시대로_우선순위에_따라_겹치지_않게_배정한다() {
        // given: HM-05 '슬롯 배정 예시'
        MagazinePost a = post(1, 1, 120);
        MagazinePost b = post(2, 5, 30);
        MagazinePost c = post(3, 12, 80);
        MagazinePost d = post(4, 20, 50);
        MagazinePost e = post(5, 45, 200);
        MagazinePost f = post(6, 90, 10);

        // when
        Map<MagazineSlot, MagazinePost> slots = assign(f, e, d, c, b, a);

        // then
        assertThat(slots).containsOnly(
                Map.entry(MagazineSlot.NEW, a), Map.entry(MagazineSlot.POPULAR, c), Map.entry(MagazineSlot.STORY, e));
    }

    @Test
    void 칠일째는_NEW이고_팔일째는_아니다() {
        // given
        MagazinePost seventh = post(1, 7, 0);
        MagazinePost eighth = post(2, 8, 0);

        // when & then
        assertThat(assign(seventh)).containsOnlyKeys(MagazineSlot.NEW);
        assertThat(assign(eighth)).containsOnlyKeys(MagazineSlot.POPULAR);
    }

    @Test
    void 삼십일째는_POPULAR이고_삼십일일째는_STORY다() {
        // given
        MagazinePost thirtieth = post(1, 30, 0);
        MagazinePost thirtyFirst = post(2, 31, 0);

        // when & then
        assertThat(assign(thirtieth)).containsOnlyKeys(MagazineSlot.POPULAR);
        assertThat(assign(thirtyFirst)).containsOnlyKeys(MagazineSlot.STORY);
    }

    @Test
    void POPULAR는_좋아요가_같으면_최신_게시물이다() {
        // given
        MagazinePost older = post(1, 20, 50);
        MagazinePost newer = post(2, 10, 50);

        // when & then
        assertThat(assign(older, newer)).containsEntry(MagazineSlot.POPULAR, newer);
    }

    @Test
    void STORY는_재추천한_적_없는_게시물_오래된_순_좋아요_순으로_고른다() {
        // given
        MagazinePost never = post(1, 40, 1);
        MagazinePost neverLiked = post(2, 50, 9);
        MagazinePost longAgo = revisited(post(3, 60, 5), TODAY.minusDays(3));
        MagazinePost yesterday = revisited(post(4, 70, 100), TODAY.minusDays(1));

        // when & then
        assertThat(assign(yesterday, longAgo, never, neverLiked)).containsEntry(MagazineSlot.STORY, neverLiked);
        assertThat(assign(yesterday, longAgo)).containsEntry(MagazineSlot.STORY, longAgo);
    }

    @Test
    void 오늘_정한_STORY는_하루_동안_유지하고_숨기면_다시_고른다() {
        // given
        MagazinePost chosen = revisited(post(1, 40, 1), TODAY);
        MagazinePost other = post(2, 50, 100);

        // when & then
        assertThat(assign(chosen, other)).containsEntry(MagazineSlot.STORY, chosen);
        chosen.updateVisible(false);
        assertThat(assign(chosen, other)).containsEntry(MagazineSlot.STORY, other);
    }

    @Test
    void 숨긴_게시물과_영상은_배정하지_않고_빈_슬롯은_채우지_않는다() {
        // given
        MagazinePost hidden = post(1, 1, 10);
        hidden.updateVisible(false);
        MagazinePost video = post(2, 40, 10, "VIDEO");

        // when & then
        assertThat(assign(hidden, video)).isEmpty();
    }

    private static Map<MagazineSlot, MagazinePost> assign(MagazinePost... posts) {
        return MagazineSlotPolicy.assignFixed(List.of(posts), TODAY);
    }

    private static MagazinePost revisited(MagazinePost post, LocalDate date) {
        post.revisitOn(date);
        return post;
    }

    private static MagazinePost post(long id, int daysAgo, int likeCount) {
        return post(id, daysAgo, likeCount, "IMAGE");
    }

    // KST 23:59에 올린 게시물. 24시간이 아니라 날짜로 세는지 함께 확인한다.
    private static MagazinePost post(long id, int daysAgo, int likeCount, String mediaType) {
        MagazinePost post = MagazinePost.create("ig-" + id, null, "타이틀 " + id, mediaType, null, List.of(),
                "https://www.instagram.com/p/" + id + "/",
                TODAY.minusDays(daysAgo).atTime(14, 59).toInstant(ZoneOffset.UTC), likeCount);
        ReflectionTestUtils.setField(post, "id", id);
        return post;
    }
}
