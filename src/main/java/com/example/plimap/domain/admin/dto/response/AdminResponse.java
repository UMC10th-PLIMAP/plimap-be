package com.example.plimap.domain.admin.dto.response;

import com.example.plimap.domain.admin.entity.AdminActionLog;
import com.example.plimap.domain.admin.entity.PenaltyHistory;
import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.admin.enums.AdminActionTargetType;
import com.example.plimap.domain.admin.enums.PenaltySanction;
import com.example.plimap.domain.admin.enums.PenaltyTargetType;
import com.example.plimap.domain.auth.dto.SocialAccountSummary;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.inquiry.entity.Inquiry;
import com.example.plimap.domain.inquiry.enums.InquiryCategory;
import com.example.plimap.domain.member.dto.GenreOption;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.report.dto.ReceivedReportSummary;
import com.example.plimap.domain.report.enums.ReportCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public class AdminResponse {

    public record Me(
            Long id,
            String nickname,
            MemberRole role
    ) {
        public static Me from(Member member) {
            return new Me(member.getId(), member.getNickname(), member.getRole());
        }
    }

    public record ReportReasonItem(
            Long reportId,
            ReportCategory category,
            String detail,
            String reporterNickname,
            Instant createdAt
    ) {
    }

    public record ReportedPinItem(
            Long pinId,
            // 기존 관리자 웹 호환용. trackTitle과 같은 값이다.
            String pinTitle,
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
            boolean autoHidden,
            Instant createdAt,
            List<ReportReasonItem> reasons
    ) {
    }

    public record ReportedPinPage(
            List<ReportedPinItem> items,
            long total,
            int page,
            int pageSize
    ) {
    }

    public record ReportedMemberItem(
            Long memberId,
            String nickname,
            String profileImageUrl,
            String bio,
            MemberStatus status,
            int penaltyPoint,
            int reportCount,
            boolean autoHidden,
            List<ReportReasonItem> reasons
    ) {
    }

    public record ReportedMemberPage(
            List<ReportedMemberItem> items,
            long total,
            int page,
            int pageSize
    ) {
    }

    public record MemberSummary(
            Long id,
            String nickname,
            String name,
            MemberStatus status,
            int penaltyPoint,
            Instant suspendedUntil,
            Instant createdAt
    ) {
        public static MemberSummary from(Member member) {
            return new MemberSummary(
                    member.getId(),
                    member.getNickname(),
                    member.getName(),
                    member.getStatus(),
                    member.getPenaltyPoint(),
                    member.getSuspendedUntil(),
                    member.getCreatedAt()
            );
        }
    }

    public record MemberPage(
            List<MemberSummary> items,
            long total,
            int page,
            int pageSize
    ) {
    }

    // v2 회원 목록 행(ADM-05). 이메일은 마스킹해서만 내려 준다.
    public record MemberListItem(
            Long id,
            String nickname,
            String maskedEmail,
            AuthProvider provider,
            MemberStatus status,
            int penaltyPoint,
            Instant suspendedUntil,
            Instant createdAt,
            boolean isInternal
    ) {
        // 소셜 계정이 없으면(account == null) 이메일·가입 경로는 null이다.
        public static MemberListItem of(Member member, SocialAccountSummary account) {
            return new MemberListItem(
                    member.getId(),
                    member.getNickname(),
                    account == null ? null : maskEmail(account.email()),
                    account == null ? null : account.provider(),
                    member.getStatus(),
                    member.getPenaltyPoint(),
                    member.getSuspendedUntil(),
                    member.getCreatedAt(),
                    member.isInternal()
            );
        }
    }

    public record MemberListPage(
            List<MemberListItem> items,
            long total,
            int page,
            int pageSize
    ) {
    }

    public record MemberInternal(Long memberId, boolean isInternal) {
    }

    public record MemberEmail(String email) {
    }

    // v2 회원 상세(ADM-05). 이메일은 마스킹해서만 내려 주고, 원문은 이메일 조회 API로 따로 본다.
    public record MemberDetailV2(
            Long id,
            String nickname,
            String profileImageUrl,
            String introduction,
            List<String> genres,
            String maskedEmail,
            AuthProvider provider,
            Instant createdAt,
            Instant lastActiveAt,
            boolean isInternal,
            long pinCount,
            long followerCount,
            long followingCount,
            MemberStatus status,
            int penaltyPoint,
            Instant suspendedUntil,
            List<PenaltyHistoryItem> penaltyHistory,
            ReceivedReports reportSummary
    ) {
    }

    // adminNickname은 처리 관리자 계정이 지워졌으면 null이다.
    public record PenaltyHistoryItem(
            Long id,
            Instant createdAt,
            PenaltyTargetType targetType,
            Long targetId,
            Long adminId,
            String adminNickname,
            int pointAfter,
            PenaltySanction sanction,
            String memo
    ) {
        public static PenaltyHistoryItem of(PenaltyHistory history, String adminNickname) {
            return new PenaltyHistoryItem(
                    history.getId(),
                    history.getCreatedAt(),
                    history.getTargetType(),
                    history.getTargetId(),
                    history.getAdminId(),
                    adminNickname,
                    history.getPointAfter(),
                    history.getSanction(),
                    history.getMemo()
            );
        }
    }

    // pending: 처리 전, resolved: 처리 완료
    public record ReportCount(long pending, long resolved) {
    }

    public record ReceivedReports(ReportCount pin, ReportCount profile) {
        // penalizedPinReports: 핀 벌점으로 핀과 함께 삭제된 신고 수(벌점 이력에 남긴 값)
        public static ReceivedReports from(ReceivedReportSummary summary, long penalizedPinReports) {
            return new ReceivedReports(
                    new ReportCount(summary.pinPending(), summary.pinResolved() + penalizedPinReports),
                    new ReportCount(summary.profilePending(), summary.profileResolved()));
        }
    }

    // 관리자 활동 로그 행(ADM-08). adminNickname은 관리자 계정이 지워졌으면 null이다.
    public record ActionLogItem(
            Long id,
            Instant createdAt,
            Long adminId,
            String adminNickname,
            AdminAction action,
            AdminActionTargetType targetType,
            String targetId,
            Long targetMemberId,
            String summary,
            String memo
    ) {
        public static ActionLogItem of(AdminActionLog log, String adminNickname) {
            return new ActionLogItem(
                    log.getId(),
                    log.getCreatedAt(),
                    log.getAdminId(),
                    adminNickname,
                    log.getAction(),
                    log.getTargetType(),
                    log.getTargetId(),
                    log.getTargetMemberId(),
                    log.getSummary(),
                    log.getMemo()
            );
        }
    }

    // from·to는 실제로 적용한 조회 기간(KST 날짜, 양 끝 포함)이다.
    public record ActionLogPage(
            List<ActionLogItem> items,
            long total,
            int page,
            int pageSize,
            LocalDate from,
            LocalDate to
    ) {
    }

    // 관리자 대시보드(ADM-01). 날짜 기준은 KST이고, 회원·핀·정지·탈퇴 지표는 내부 계정과 관리자를 뺀다.
    public record Dashboard(
            TargetCount pendingReports,
            TargetCount autoHidden,
            MemberCount members,
            PinActivity pins,
            long suspendedNow,
            WithdrawalCount withdrawnThisMonth,
            Instant generatedAt
    ) {
    }

    // 신고가 쌓인 대상 수. 핀·프로필 신고 목록(ADM-02·04)의 전체·자동 숨김 필터 결과 수와 같다.
    public record TargetCount(long pin, long profile) {
    }

    public record MemberCount(long total, long todayJoined) {
    }

    // daily는 오늘을 포함한 최근 7일, 오래된 날부터. 등록이 없는 날은 0이다.
    public record PinActivity(long today, List<DailyCount> daily) {
    }

    public record DailyCount(LocalDate date, long count) {
    }

    public record WithdrawalCount(long voluntary, long penalty) {
    }

    // 아이디 앞 두 글자만 남긴다. 아이디가 두 글자 이하면 첫 글자만 남긴다.
    // 예: hyerim@gmail.com → hy***@gmail.com, ab@b.com → a***@b.com
    public static String maskEmail(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        if (at < 0) {
            return "***";
        }
        int visible = at > 2 ? 2 : Math.min(1, at);
        return email.substring(0, visible) + "***" + email.substring(at);
    }

    public record MemberDetail(
            Long id,
            String nickname,
            String name,
            String email,
            MemberStatus status,
            MemberRole role,
            int penaltyPoint,
            Instant suspendedUntil,
            Instant createdAt
    ) {
        public static MemberDetail from(Member member, String email) {
            return new MemberDetail(
                    member.getId(),
                    member.getNickname(),
                    member.getName(),
                    email,
                    member.getStatus(),
                    member.getRole(),
                    member.getPenaltyPoint(),
                    member.getSuspendedUntil(),
                    member.getCreatedAt()
            );
        }
    }

    public record InquirySummary(
            Long id,
            InquiryCategory category,
            String title,
            Long memberId,
            String memberNickname,
            String contactEmail,
            Instant createdAt
    ) {
        public static InquirySummary from(Inquiry inquiry) {
            Member member = inquiry.getMember();
            return new InquirySummary(
                    inquiry.getId(),
                    inquiry.getCategory(),
                    inquiry.getTitle(),
                    member != null ? member.getId() : null,
                    member != null ? member.getNickname() : null,
                    inquiry.getContactEmail(),
                    inquiry.getCreatedAt()
            );
        }
    }

    public record InquiryPage(
            List<InquirySummary> items,
            String nextCursor,
            boolean hasNext,
            int pageSize
    ) {
    }

    public record InquiryDetail(
            Long id,
            InquiryCategory category,
            String title,
            String content,
            Long memberId,
            String memberNickname,
            String contactEmail,
            Instant createdAt
    ) {
        public static InquiryDetail from(Inquiry inquiry) {
            Member member = inquiry.getMember();
            return new InquiryDetail(
                    inquiry.getId(),
                    inquiry.getCategory(),
                    inquiry.getTitle(),
                    inquiry.getContent(),
                    member != null ? member.getId() : null,
                    member != null ? member.getNickname() : null,
                    inquiry.getContactEmail(),
                    inquiry.getCreatedAt()
            );
        }
    }

    // 벌점 처리 후 작성자 상태. 이번 처리로 자동 탈퇴했으면 WITHDRAWN이고 정지 해제 일시는 없다.
    public record PinReportResult(
            int authorPenaltyPoint,
            MemberStatus authorStatus,
            Instant suspendedUntil
    ) {
        public static PinReportResult of(Member author, boolean withdrawn) {
            return new PinReportResult(
                    author.getPenaltyPoint(),
                    withdrawn ? MemberStatus.WITHDRAWN : author.getStatus(),
                    withdrawn ? null : author.getSuspendedUntil()
            );
        }
    }

    public record ProfileReportResult(
            String newNickname,
            int penaltyPoint,
            MemberStatus status,
            Instant suspendedUntil
    ) {
        public static ProfileReportResult of(Member member, boolean withdrawn) {
            return new ProfileReportResult(
                    member.getNickname(),
                    member.getPenaltyPoint(),
                    withdrawn ? MemberStatus.WITHDRAWN : member.getStatus(),
                    withdrawn ? null : member.getSuspendedUntil()
            );
        }
    }

    // 장르 매핑(ADM-07). genres는 선택지, mappings는 정한 매핑(genre가 null이면 '매핑 안 함'),
    // unmappedGenres는 곡에는 있지만 아직 정하지 않은 iTunes 장르다. 두 목록 모두 곡 수 많은 순이다.
    public record GenreMappings(
            List<GenreOption> genres,
            List<GenreMappingItem> mappings,
            List<UnmappedGenre> unmappedGenres
    ) {
    }

    public record GenreMappingItem(
            @Schema(description = "iTunes 장르명", example = "R&B/Soul") String itunesGenre,
            @Schema(description = "매핑한 플리맵 장르. null이면 '매핑 안 함'", nullable = true) GenreOption genre,
            @Schema(description = "이 iTunes 장르의 곡 수") long trackCount
    ) {
    }

    public record UnmappedGenre(
            @Schema(description = "iTunes 장르명", example = "Children's Music") String itunesGenre,
            @Schema(description = "이 iTunes 장르의 곡 수") long trackCount
    ) {
    }

    // 곡 상세(ADM-07). 최종 장르는 곡 단위 지정 → 매핑 표 → 없음 순으로 정한다.
    public record TrackDetail(
            Long trackId,
            String title,
            String artist,
            @Schema(nullable = true) String albumTitle,
            @Schema(nullable = true) String albumImageUrl,
            @Schema(description = "YouTube 영상 ID") String youtubeVideoId,
            @Schema(description = "곡에 연결된 iTunes 곡 ID(오름차순). 저장을 시작하기 전에 만든 곡은 다음 핀 등록 전까지 빈 목록")
            List<Long> itunesTrackIds,
            @Schema(description = "iTunes 장르명", nullable = true) String itunesGenre,
            @Schema(description = "매핑 표로 정해진 장르", nullable = true) GenreOption mappedGenre,
            @Schema(description = "곡 단위로 지정한 장르", nullable = true) GenreOption genreOverride,
            @Schema(description = "최종 장르. 비활성 장르는 건너뛰며, 없으면 장르 집계에서 빠진다", nullable = true) GenreOption resolvedGenre,
            @Schema(description = "지금 영상의 재생 실패 캐시가 있는지(있으면 24시간 동안 이 곡을 새로 고를 수 없다)")
            boolean playbackFailureCached,
            @Schema(description = "활성 핀 수") long pinCount
    ) {
    }
}
