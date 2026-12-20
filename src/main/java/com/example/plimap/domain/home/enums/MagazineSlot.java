package com.example.plimap.domain.home.enums;

// 홈 매거진(HM-05) 슬롯. 노출 중인 게시물을 최신순으로 이 순서대로 하나씩 배정한다.
// ponytail: 슬롯 배정 규칙이 정해지지 않아 최신순으로 채운다. 규칙이 정해지면 ofIndex 대신 배정 로직을 둔다.
public enum MagazineSlot {
    NEW,
    POPULAR,
    PICK,
    STORY;

    // 노출 게시물 중 최신순 index번째의 슬롯. 슬롯 수를 넘으면 null(홈에 나가지 않음)
    public static MagazineSlot ofIndex(int index) {
        return index < values().length ? values()[index] : null;
    }
}
