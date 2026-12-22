package com.example.plimap.domain.home.service;

import com.example.plimap.domain.home.entity.MagazinePost;
import com.example.plimap.domain.home.enums.MagazineSlot;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// 홈 매거진(HM-05) 고정 슬롯 선정 기준. PICK은 조회할 때마다 랜덤이라 여기서 정하지 않는다.
// 경과일은 KST 날짜로 세어, 하루 안에서는 후보 구간이 바뀌지 않는다.
public final class MagazineSlotPolicy {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int NEW_DAYS = 7;
    private static final int POPULAR_DAYS = 30;

    private static final Comparator<MagazinePost> LATEST_FIRST = Comparator
            .comparing(MagazinePost::getPostedAt).reversed()
            .thenComparing(MagazinePost::getId, Comparator.reverseOrder());
    private static final Comparator<MagazinePost> MOST_LIKED_FIRST = Comparator
            .comparingInt(MagazinePost::getLikeCount).reversed()
            .thenComparing(LATEST_FIRST);
    private static final Comparator<MagazinePost> LEAST_REVISITED_FIRST = Comparator
            .comparing(MagazinePost::getLastRevisitedOn, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(MOST_LIKED_FIRST);

    private MagazineSlotPolicy() {
    }

    public static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(KST));
    }

    // 우선순위(NEW → POPULAR → STORY)대로 배정한다. 조건에 맞는 게시물이 없는 슬롯은 넣지 않는다.
    public static Map<MagazineSlot, MagazinePost> assignFixed(Collection<MagazinePost> posts, LocalDate today) {
        List<MagazinePost> candidates = posts.stream().filter(MagazinePost::isAssignable).toList();
        Map<MagazineSlot, MagazinePost> slots = new EnumMap<>(MagazineSlot.class);
        candidates.stream()
                .filter(post -> daysSincePosted(post, today) <= NEW_DAYS)
                .min(LATEST_FIRST)
                .ifPresent(post -> slots.put(MagazineSlot.NEW, post));
        candidates.stream()
                .filter(post -> daysSincePosted(post, today) <= POPULAR_DAYS)
                .filter(post -> post != slots.get(MagazineSlot.NEW))
                .min(MOST_LIKED_FIRST)
                .ifPresent(post -> slots.put(MagazineSlot.POPULAR, post));
        // STORY 후보(30일 초과)는 NEW·POPULAR 후보와 겹치지 않는다.
        selectStory(candidates.stream().filter(post -> daysSincePosted(post, today) > POPULAR_DAYS).toList(), today)
                .ifPresent(post -> slots.put(MagazineSlot.STORY, post));
        return slots;
    }

    // 오늘 이미 재추천한 게시물이 있으면 하루 동안 유지한다. 없으면 재추천한 지 가장 오래된 게시물을 고른다.
    // 동기화가 늦어 오늘 날짜가 아직 기록되지 않았어도 같은 기준으로 고르므로 조회 결과가 비지 않는다.
    private static Optional<MagazinePost> selectStory(List<MagazinePost> candidates, LocalDate today) {
        return candidates.stream()
                .filter(post -> today.equals(post.getLastRevisitedOn()))
                .min(MOST_LIKED_FIRST)
                .or(() -> candidates.stream().min(LEAST_REVISITED_FIRST));
    }

    private static long daysSincePosted(MagazinePost post, LocalDate today) {
        return ChronoUnit.DAYS.between(post.getPostedAt().atZone(KST).toLocalDate(), today);
    }
}
