package com.example.plimap.domain.home.enums;

import java.util.List;

// 홈 매거진(HM-05) 슬롯. 선언 순서가 화면 표시 순서다.
// PICK은 조회할 때마다 랜덤으로 고르고, 나머지는 노출 게시물 최신순으로 배정한다.
// ponytail: NEW·POPULAR·STORY는 선정 기준을 적용하기 전(#474)까지 최신순으로 채운다.
public enum MagazineSlot {
    NEW,
    POPULAR,
    PICK,
    STORY;

    private static final List<MagazineSlot> FIXED = List.of(NEW, POPULAR, STORY);

    // 노출 게시물 중 최신순 index번째의 고정 슬롯. 고정 슬롯 수를 넘으면 null(PICK 후보)
    public static MagazineSlot ofIndex(int index) {
        return index < FIXED.size() ? FIXED.get(index) : null;
    }
}
