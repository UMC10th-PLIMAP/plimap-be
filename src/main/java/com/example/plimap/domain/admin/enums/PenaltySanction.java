package com.example.plimap.domain.admin.enums;

import com.example.plimap.domain.member.enums.SuspensionPeriod;

public enum PenaltySanction {
    SUSPEND_1D,
    SUSPEND_3D,
    SUSPEND_5D,
    AUTO_WITHDRAW,
    // v1 제재 API에서 관리자가 영구 제재를 고른 경우
    PERMANENT_WITHDRAW;

    // 벌점 단계로 정해진 제재(v2). 4점째는 기간이 PERMANENT로 기록되지만 자동 탈퇴다.
    public static PenaltySanction byPenalty(SuspensionPeriod period, boolean withdrawn) {
        if (withdrawn) {
            return AUTO_WITHDRAW;
        }
        return switch (period) {
            case ONE_DAY -> SUSPEND_1D;
            case THREE_DAYS -> SUSPEND_3D;
            case FIVE_DAYS -> SUSPEND_5D;
            case PERMANENT -> AUTO_WITHDRAW;
        };
    }

    // 관리자가 기간을 고른 제재(v1).
    public static PenaltySanction bySanction(SuspensionPeriod period, boolean withdrawn) {
        return period.isPermanent() ? PERMANENT_WITHDRAW : byPenalty(period, withdrawn);
    }
}
