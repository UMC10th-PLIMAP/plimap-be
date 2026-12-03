package com.example.plimap.domain.pin.dto;

import com.example.plimap.domain.member.enums.MemberStatus;
import java.time.Instant;

public record ReportedPinInfo(
        Long pinId,
        String trackTitle,
        String artist,
        String comment,
        Integer clipStartMs,
        String pinLocation,
        Long authorMemberId,
        String authorNickname,
        MemberStatus authorStatus,
        int authorPenaltyPoint,
        int reportCount,
        Instant createdAt
) {}
