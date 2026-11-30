package com.example.plimap.domain.member;

import java.util.Comparator;

// 차단 목록 정렬 기준: 한글(가나다) → 영문(ABC, 대소문자 무시) → 숫자·기호. 같은 그룹 안에서는 사전순.
// 온보딩 전 회원은 닉네임이 null일 수 있어 맨 뒤로 보낸다.
public final class NicknameOrder {

    public static final Comparator<String> KOREAN_FIRST =
            Comparator.comparingInt(NicknameOrder::group)
                    .thenComparing(Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    private NicknameOrder() {
    }

    static int group(String nickname) {
        if (nickname == null) {
            return 3;
        }
        if (nickname.isEmpty()) {
            return 2;
        }
        char c = nickname.charAt(0);
        if ((c >= '가' && c <= '힣') || (c >= 'ㄱ' && c <= 'ㆎ')) {
            return 0;
        }
        if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
            return 1;
        }
        return 2;
    }
}
