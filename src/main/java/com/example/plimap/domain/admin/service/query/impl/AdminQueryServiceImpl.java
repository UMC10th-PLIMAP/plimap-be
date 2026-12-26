package com.example.plimap.domain.admin.service.query.impl;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.entity.AdminActionLog;
import com.example.plimap.domain.admin.entity.PenaltyHistory;
import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.admin.enums.PenaltyTargetType;
import com.example.plimap.domain.admin.exception.AdminErrorCode;
import com.example.plimap.domain.admin.exception.AdminException;
import com.example.plimap.domain.admin.repository.PenaltyHistoryRepository;
import com.example.plimap.domain.admin.repository.query.AdminActionLogQueryRepository;
import com.example.plimap.domain.auth.dto.SocialAccountSummary;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import com.example.plimap.domain.auth.service.query.AuthQueryService;
import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.dto.WeeklyRankingOverview;
import com.example.plimap.domain.home.service.query.MagazineQueryService;
import com.example.plimap.domain.home.service.query.WeeklyTrackRankingQueryService;
import com.example.plimap.domain.inquiry.dto.Pagination;
import com.example.plimap.domain.inquiry.entity.Inquiry;
import com.example.plimap.domain.inquiry.enums.InquiryCategory;
import com.example.plimap.domain.inquiry.service.query.InquiryQueryService;
import com.example.plimap.domain.member.dto.GenreOption;
import com.example.plimap.domain.member.dto.response.MemberResponse;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.exception.MemberErrorCode;
import com.example.plimap.domain.member.exception.MemberException;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.pin.dto.ReportedPinInfo;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.report.dto.MemberReportReason;
import com.example.plimap.domain.report.dto.ReportReason;
import com.example.plimap.domain.report.service.query.ReportQueryService;
import com.example.plimap.domain.admin.service.query.AdminQueryService;
import com.example.plimap.domain.track.dto.GenreMappingSummary;
import com.example.plimap.domain.track.dto.TrackManagementInfo;
import com.example.plimap.domain.track.service.query.TrackManagementQueryService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * pin/member/report/auth/inquiry 도메인 QueryService만 조합하는 최상위 조회 오케스트레이터.
 * AdminCommandServiceImpl과 동일한 이유(순환 빈 의존 회피)로 admin 도메인에 둔다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminQueryServiceImpl implements AdminQueryService {

    private static final int REPORT_HIDE_THRESHOLD = 10;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int DEFAULT_LOG_PERIOD_DAYS = 30;
    private static final int DASHBOARD_DAYS = 7;

    private final PinQueryService pinQueryService;
    private final MemberQueryService memberQueryService;
    private final ReportQueryService reportQueryService;
    private final AuthQueryService authQueryService;
    private final InquiryQueryService inquiryQueryService;
    private final ProfileImageStorage profileImageStorage;
    private final PenaltyHistoryRepository penaltyHistoryRepository;
    private final AdminActionLogQueryRepository adminActionLogQueryRepository;
    private final Clock clock;
    private final WeeklyTrackRankingQueryService weeklyTrackRankingQueryService;
    private final MagazineQueryService magazineQueryService;
    private final TrackManagementQueryService trackManagementQueryService;

    @Override
    public AdminResponse.ReportedPinPage getReportedPins(PinReportFilter filter, int page, int pageSize) {
        Pageable pageable = PageRequest.of(page - 1, pageSize);
        Page<ReportedPinInfo> pinPage = pinQueryService.findReportedPins(filter, pageable);

        List<Long> pinIds = pinPage.getContent().stream()
                .map(ReportedPinInfo::pinId)
                .toList();
        Map<Long, List<ReportReason>> reasonsByPin = reportQueryService.findReasonsByPinIds(pinIds);

        List<AdminResponse.ReportedPinItem> items = pinPage.getContent().stream()
                .map(info -> toReportedPinItem(info, reasonsByPin.getOrDefault(info.pinId(), List.of())))
                .toList();

        return new AdminResponse.ReportedPinPage(items, pinPage.getTotalElements(), page, pageSize);
    }

    @Override
    public AdminResponse.ReportedMemberPage getReportedMembers(PinReportFilter filter, int page, int pageSize) {
        Page<Member> memberPage = memberQueryService.findReportedMembers(filter, PageRequest.of(page - 1, pageSize));

        List<Long> memberIds = memberPage.getContent().stream()
                .map(Member::getId)
                .toList();
        Map<Long, List<MemberReportReason>> reasonsByMember = reportQueryService.findReasonsByMemberIds(memberIds);

        List<AdminResponse.ReportedMemberItem> items = memberPage.getContent().stream()
                .map(member -> toReportedMemberItem(member, reasonsByMember.getOrDefault(member.getId(), List.of())))
                .toList();

        return new AdminResponse.ReportedMemberPage(items, memberPage.getTotalElements(), page, pageSize);
    }

    @Override
    public AdminResponse.MemberPage getMembers(String query, MemberStatus status, int page, int pageSize) {
        Pageable pageable = PageRequest.of(page - 1, pageSize);
        Page<Member> memberPage = memberQueryService.searchMembers(query, status, pageable);

        List<AdminResponse.MemberSummary> items = memberPage.getContent().stream()
                .map(AdminResponse.MemberSummary::from)
                .toList();

        return new AdminResponse.MemberPage(items, memberPage.getTotalElements(), page, pageSize);
    }

    @Override
    public AdminResponse.MemberListPage searchMembers(String query, MemberStatus status, AuthProvider provider,
                                                      boolean includeInternal, int page, int pageSize) {
        Page<Member> memberPage = memberQueryService.searchMembersForAdmin(
                query, status, provider, includeInternal, PageRequest.of(page - 1, pageSize));
        List<Long> memberIds = memberPage.getContent().stream().map(Member::getId).toList();
        Map<Long, SocialAccountSummary> accounts = authQueryService.findAccountsByMemberIds(memberIds);

        List<AdminResponse.MemberListItem> items = memberPage.getContent().stream()
                .map(member -> AdminResponse.MemberListItem.of(member, accounts.get(member.getId())))
                .toList();
        return new AdminResponse.MemberListPage(items, memberPage.getTotalElements(), page, pageSize);
    }

    // 벌점 이력과 신고 요약을 한 시점에서 읽는다. 사이에 핀 벌점이 커밋되면 삭제된 신고가 양쪽에서 모두 빠질 수 있다.
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminResponse.MemberDetailV2 getMemberDetailV2(Long memberId) {
        Member member = memberQueryService.getMemberById(memberId);
        // 탈퇴는 하드 삭제라 조회할 수 없다(ADM-05 정책 1). 이전 정책으로 남은 탈퇴·삭제 회원도 뺀다.
        if (member.getDeletedAt() != null || member.getStatus() == MemberStatus.WITHDRAWN) {
            throw new MemberException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
        MemberResponse.MyProfile profile = memberQueryService.getMyProfile(memberId);
        SocialAccountSummary account = authQueryService.findAccountsByMemberIds(List.of(memberId)).get(memberId);

        List<PenaltyHistory> histories = penaltyHistoryRepository.findByMemberIdOrderByCreatedAtDescIdDesc(memberId);
        Map<Long, String> adminNicknames = memberQueryService.findNicknamesByIds(
                histories.stream().map(PenaltyHistory::getAdminId).collect(Collectors.toSet()));
        List<AdminResponse.PenaltyHistoryItem> historyItems = histories.stream()
                .map(history -> AdminResponse.PenaltyHistoryItem.of(history, adminNicknames.get(history.getAdminId())))
                .toList();

        return new AdminResponse.MemberDetailV2(
                member.getId(),
                member.getNickname(),
                profile.profileImageUrl(),
                member.getIntroduction(),
                memberQueryService.findGenreNames(memberId),
                account == null ? null : AdminResponse.maskEmail(account.email()),
                account == null ? null : account.provider(),
                member.getCreatedAt(),
                member.getLastActiveAt(),
                member.isInternal(),
                profile.pinCount(),
                profile.followerCount(),
                profile.followingCount(),
                member.getStatus(),
                member.getPenaltyPoint(),
                member.getSuspendedUntil(),
                historyItems,
                AdminResponse.ReceivedReports.from(reportQueryService.summarizeReceivedReports(memberId),
                        penalizedPinReports(histories))
        );
    }

    // 핀 벌점으로 핀과 함께 삭제된 신고도 처리 완료로 센다.
    private static long penalizedPinReports(List<PenaltyHistory> histories) {
        return histories.stream()
                .filter(history -> history.getTargetType() == PenaltyTargetType.PIN)
                .mapToLong(PenaltyHistory::getResolvedReportCount)
                .sum();
    }

    @Override
    public AdminResponse.Dashboard getDashboard() {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, KST);
        Instant todayStart = today.atStartOfDay(KST).toInstant();
        Instant monthStart = today.withDayOfMonth(1).atStartOfDay(KST).toInstant();
        Instant nextMonthStart = today.withDayOfMonth(1).plusMonths(1).atStartOfDay(KST).toInstant();

        // 신고 지표는 목록 API와 같은 조건으로 세어 숫자가 어긋나지 않게 한다.
        AdminResponse.TargetCount pendingReports = new AdminResponse.TargetCount(
                countReportedPins(PinReportFilter.ALL), countReportedMembers(PinReportFilter.ALL));
        AdminResponse.TargetCount autoHidden = new AdminResponse.TargetCount(
                countReportedPins(PinReportFilter.AUTO_HIDDEN), countReportedMembers(PinReportFilter.AUTO_HIDDEN));

        LocalDate weekStart = today.minusDays(DASHBOARD_DAYS - 1);
        Map<LocalDate, Long> pinsByDay = pinQueryService.countRegisteredPinsByDay(weekStart, today);
        List<AdminResponse.DailyCount> daily = weekStart.datesUntil(today.plusDays(1))
                .map(date -> new AdminResponse.DailyCount(date, pinsByDay.getOrDefault(date, 0L)))
                .toList();

        return new AdminResponse.Dashboard(
                pendingReports,
                autoHidden,
                new AdminResponse.MemberCount(
                        memberQueryService.countRealMembersJoinedSince(Instant.EPOCH),
                        memberQueryService.countRealMembersJoinedSince(todayStart)),
                new AdminResponse.PinActivity(pinsByDay.getOrDefault(today, 0L), daily),
                memberQueryService.countSuspendedRealMembers(now),
                new AdminResponse.WithdrawalCount(
                        memberQueryService.countWithdrawals(WithdrawnBanReason.VOLUNTARY, monthStart, nextMonthStart),
                        memberQueryService.countWithdrawals(WithdrawnBanReason.PENALTY, monthStart, nextMonthStart)),
                now
        );
    }

    @Override
    public WeeklyRankingOverview getWeeklyRanking() {
        return weeklyTrackRankingQueryService.getRankingOverview();
    }

    @Override
    public MagazineOverview getMagazine() {
        return magazineQueryService.getOverview();
    }

    @Override
    public MagazineDetail getMagazineDetail(Long postId) {
        return magazineQueryService.getDetail(postId);
    }

    @Override
    public AdminResponse.GenreMappings getGenreMappings() {
        List<GenreOption> genres = memberQueryService.findActiveGenres();
        Map<Long, GenreOption> genreById = genreById(genres);
        List<GenreMappingSummary> summaries = trackManagementQueryService.findGenreMappingSummaries();
        return new AdminResponse.GenreMappings(
                genres,
                summaries.stream().filter(GenreMappingSummary::mapped)
                        .map(s -> new AdminResponse.GenreMappingItem(
                                s.itunesGenre(), genreOf(genreById, s.genreId()), s.trackCount()))
                        .toList(),
                summaries.stream().filter(s -> !s.mapped())
                        .map(s -> new AdminResponse.UnmappedGenre(s.itunesGenre(), s.trackCount()))
                        .toList());
    }

    @Override
    public AdminResponse.TrackDetail getTrackDetail(Long trackId) {
        TrackManagementInfo track = trackManagementQueryService.getTrackInfo(trackId);
        Map<Long, GenreOption> genreById = genreById(memberQueryService.findActiveGenres());
        return new AdminResponse.TrackDetail(track.trackId(), track.title(), track.artistName(), track.albumTitle(),
                track.albumImageUrl(), track.youtubeVideoId(), track.itunesTrackIds(), track.itunesGenre(),
                genreOf(genreById, track.mappedGenreId()), genreOf(genreById, track.genreOverrideId()),
                genreOf(genreById, track.resolvedGenreId(genreById.keySet())), track.playbackFailureCached(),
                pinQueryService.countActivePinsByTrackId(trackId));
    }

    private static Map<Long, GenreOption> genreById(List<GenreOption> genres) {
        return genres.stream().collect(Collectors.toMap(GenreOption::genreId, Function.identity()));
    }

    // 지정한 뒤 비활성화된 장르는 이름 없이 ID만 돌려준다.
    private static GenreOption genreOf(Map<Long, GenreOption> genreById, Long genreId) {
        return genreId == null ? null : genreById.getOrDefault(genreId, new GenreOption(genreId, null));
    }

    private long countReportedPins(PinReportFilter filter) {
        return pinQueryService.findReportedPins(filter, PageRequest.of(0, 1)).getTotalElements();
    }

    private long countReportedMembers(PinReportFilter filter) {
        return memberQueryService.findReportedMembers(filter, PageRequest.of(0, 1)).getTotalElements();
    }

    @Override
    public AdminResponse.ActionLogPage searchActionLogs(LocalDate from, LocalDate to, Long adminId, AdminAction action,
                                                        Long targetMemberId, int page, int pageSize) {
        LocalDate end = to != null ? to : LocalDate.now(clock.withZone(KST));
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_LOG_PERIOD_DAYS - 1);
        // 조회 기간은 최대 1년이다(ADM-08 예외 처리).
        if (start.isAfter(end) || start.isBefore(end.minusYears(1))) {
            throw new AdminException(AdminErrorCode.INVALID_ACTION_LOG_PERIOD);
        }

        Page<AdminActionLog> logPage = adminActionLogQueryRepository.searchLogs(
                start.atStartOfDay(KST).toInstant(), end.plusDays(1).atStartOfDay(KST).toInstant(),
                adminId, action, targetMemberId, PageRequest.of(page - 1, pageSize));
        Map<Long, String> adminNicknames = memberQueryService.findNicknamesByIds(
                logPage.getContent().stream().map(AdminActionLog::getAdminId).collect(Collectors.toSet()));
        List<AdminResponse.ActionLogItem> items = logPage.getContent().stream()
                .map(log -> AdminResponse.ActionLogItem.of(log, adminNicknames.get(log.getAdminId())))
                .toList();
        return new AdminResponse.ActionLogPage(items, logPage.getTotalElements(), page, pageSize, start, end);
    }

    @Override
    public AdminResponse.MemberDetail getMemberDetail(Long memberId) {
        Member member = memberQueryService.getMemberById(memberId);
        String email = authQueryService.findEmailByMemberId(memberId).orElse(null);
        return AdminResponse.MemberDetail.from(member, email);
    }

    @Override
    public AdminResponse.InquiryPage getInquiries(InquiryCategory category, String cursor, Integer pageSize) {
        Pagination<Inquiry> inquiryPage = inquiryQueryService.getInquiries(category, cursor, pageSize);

        List<AdminResponse.InquirySummary> items = inquiryPage.data().stream()
                .map(AdminResponse.InquirySummary::from)
                .toList();

        return new AdminResponse.InquiryPage(items, inquiryPage.nextCursor(), inquiryPage.hasNext(), pageSize);
    }

    @Override
    public AdminResponse.InquiryDetail getInquiryDetail(Long inquiryId) {
        return AdminResponse.InquiryDetail.from(inquiryQueryService.getInquiry(inquiryId));
    }

    private AdminResponse.ReportedMemberItem toReportedMemberItem(Member member, List<MemberReportReason> reasons) {
        List<AdminResponse.ReportReasonItem> reasonItems = reasons.stream()
                .map(reason -> new AdminResponse.ReportReasonItem(
                        reason.reportId(), reason.category(), reason.detail(), reason.reporterNickname(), reason.createdAt()))
                .toList();

        return new AdminResponse.ReportedMemberItem(
                member.getId(),
                member.getNickname(),
                profileImageStorage.getPublicUrlOrNull(member.getProfileImageObjectKey()),
                member.getIntroduction(),
                member.getStatus(),
                member.getPenaltyPoint(),
                member.getReportCount(),
                member.getReportCount() >= REPORT_HIDE_THRESHOLD,
                reasonItems
        );
    }

    private AdminResponse.ReportedPinItem toReportedPinItem(ReportedPinInfo info, List<ReportReason> reasons) {
        List<AdminResponse.ReportReasonItem> reasonItems = reasons.stream()
                .map(reason -> new AdminResponse.ReportReasonItem(
                        reason.reportId(), reason.category(), reason.detail(), reason.reporterNickname(), reason.createdAt()))
                .toList();

        return new AdminResponse.ReportedPinItem(
                info.pinId(),
                info.trackTitle(),
                info.trackTitle(),
                info.artist(),
                info.comment(),
                info.clipStartMs(),
                info.pinLocation(),
                info.authorMemberId(),
                info.authorNickname(),
                info.authorStatus(),
                info.authorPenaltyPoint(),
                info.reportCount(),
                info.reportCount() >= REPORT_HIDE_THRESHOLD,
                info.createdAt(),
                reasonItems
        );
    }
}
