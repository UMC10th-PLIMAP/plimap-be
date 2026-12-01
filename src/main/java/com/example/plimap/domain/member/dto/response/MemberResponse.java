package com.example.plimap.domain.member.dto.response;

import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.enums.NicknameCheckFailReason;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.member.enums.WithdrawalReason;
import com.example.plimap.domain.report.enums.ReportCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;

public class MemberResponse {

    @Getter
    @Builder
    public static class Login {
        private String accessToken;
    }

    @Getter
    @Builder
    public static class Onboarding {
        private String nickname;
        private String profileImageObjectKey;
        private Instant onboardingCompletedAt;
    }

    @Getter
    @Builder
    public static class NicknameCheck {
        private String nickname;
        private boolean available;
        private NicknameCheckFailReason reason;
    }

    public record Profile(
            Long id,
            String nickname,
            String name,
            String introduction,
            String profileImageUrl,
            Instant updatedAt
    ) {
    }

    public record MyProfile(
            Long id,
            String nickname,
            String name,
            String introduction,
            String profileImageUrl,
            long followerCount,
            long followingCount,
            Instant onboardingCompletedAt,
            long pinCount,
            // 오늘(KST) 이미 핀을 등록했는지. true면 내일 00:00(KST)까지 등록할 수 없다(정책 2-4).
            boolean pinRegisteredToday,
            MemberStatus status,
            Instant suspendedUntil,
            WithdrawalReason withdrawalReason,
            ReportCategory reasonCategory,
            String reasonDetail,
            int penaltyPoint,
            SuspensionPeriod lastPenaltyPeriod
    ) {
    }

    public record OtherProfile(
            Long id,
            String nickname,
            String name,
            String introduction,
            String profileImageUrl,
            long followerCount,
            long followingCount,
            boolean isFollowing,
            boolean isFollowingViewer,
            long pinCount,
            // 내가 이미 신고한 프로필이면 true(차단 해제 후 "신고 완료" 버튼 상태)
            boolean reportedByMe
    ) {
    }

    public record FollowerItem(
            Long id,
            String nickname,
            String name,
            String profileImageUrl,
            Instant followedAt,
            boolean isFollowing,
            boolean isFollowingViewer
    ) {
    }

    public record FollowingItem(
            Long id,
            String nickname,
            String name,
            String profileImageUrl,
            Instant followedAt,
            boolean isFollowing,
            boolean isFollowingViewer
    ) {
    }

    @Schema(name = "MemberBlockedItem")
    public record BlockedItem(
            Long id,
            String nickname,
            String profileImageUrl
    ) {
    }

    @Schema(name = "MemberSearchItem")
    public record SearchItem(
            Long id,
            String nickname,
            String name,
            String profileImageUrl,
            boolean isFollowing,
            boolean isFollowingViewer,
            Instant joinedAt
    ) {
    }

    public record ProfileImage(
            String objectKey,
            String imageUrl
    ) {
    }

    @Getter
    @Builder
    public static class MemberRecommend {
        Long id;
        String nickname;
        String profileImageUrl;
        List<String> genres;
        String representativeSongTitle;
        String representativeSongSinger;
        boolean isFollowing;
    }
}
