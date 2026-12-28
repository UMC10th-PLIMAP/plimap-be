package com.example.plimap.domain.admin.controller;

import com.example.plimap.domain.admin.controller.docs.AdminControllerDocsV2;
import com.example.plimap.domain.admin.dto.request.AdminReqDTO;
import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.admin.exception.AdminSuccessCode;
import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.admin.service.query.AdminQueryService;
import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.dto.WeeklyRankingOverview;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import com.example.plimap.global.apiPayload.ApiResponse;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v2/admin")
@RequiredArgsConstructor
public class AdminControllerV2 implements AdminControllerDocsV2 {

    private final AdminQueryService adminQueryService;
    private final AdminCommandService adminCommandService;

    @Override
    @PostMapping("/pins/{pinId}/penalty")
    public ApiResponse<AdminResponse.PinReportResult> processPinReport(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long pinId,
            @RequestBody @Valid AdminReqDTO.ReportDecision request
    ) {
        return ApiResponse.success(
                AdminSuccessCode.PIN_REPORT_PROCESSED,
                adminCommandService.processPinReport(authMember.getMember().getId(), pinId,
                        request.grantPenalty(), request.category(), request.detail(), request.memo())
        );
    }

    @Override
    @PostMapping("/members/{memberId}/penalty")
    public ApiResponse<AdminResponse.ProfileReportResult> processProfileReport(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long memberId,
            @RequestBody @Valid AdminReqDTO.ReportDecision request
    ) {
        return ApiResponse.success(
                AdminSuccessCode.PROFILE_REPORT_PROCESSED,
                adminCommandService.processProfileReport(authMember.getMember().getId(), memberId,
                        request.grantPenalty(), request.category(), request.detail(), request.memo())
        );
    }

    @Override
    @GetMapping("/members/reports")
    public ApiResponse<AdminResponse.ReportedMemberPage> getReportedMembers(
            @RequestParam(defaultValue = "ALL") PinReportFilter filter,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize
    ) {
        return ApiResponse.success(
                AdminSuccessCode.REPORTED_MEMBERS_FETCHED,
                adminQueryService.getReportedMembers(filter, page, pageSize)
        );
    }

    @Override
    @GetMapping("/members")
    public ApiResponse<AdminResponse.MemberListPage> searchMembers(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) MemberStatus status,
            @RequestParam(required = false) AuthProvider provider,
            @RequestParam(defaultValue = "false") boolean includeInternal,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize
    ) {
        return ApiResponse.success(
                AdminSuccessCode.MEMBERS_FETCHED,
                adminQueryService.searchMembers(query, status, provider, includeInternal, page, pageSize)
        );
    }

    @Override
    @PatchMapping("/members/{memberId}/internal")
    public ApiResponse<AdminResponse.MemberInternal> changeMemberInternal(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long memberId,
            @RequestBody @Valid AdminReqDTO.ChangeInternal request
    ) {
        return ApiResponse.success(
                AdminSuccessCode.MEMBER_INTERNAL_CHANGED,
                adminCommandService.changeMemberInternal(authMember.getMember().getId(), memberId, request.isInternal())
        );
    }

    @Override
    @GetMapping("/members/{memberId}")
    public ApiResponse<AdminResponse.MemberDetailV2> getMemberDetail(@PathVariable Long memberId) {
        return ApiResponse.success(
                AdminSuccessCode.MEMBER_DETAIL_FETCHED,
                adminQueryService.getMemberDetailV2(memberId)
        );
    }

    @Override
    @GetMapping("/members/{memberId}/email")
    public ApiResponse<AdminResponse.MemberEmail> getMemberEmail(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long memberId
    ) {
        return ApiResponse.success(
                AdminSuccessCode.MEMBER_EMAIL_FETCHED,
                adminCommandService.viewMemberEmail(authMember.getMember().getId(), memberId)
        );
    }

    @Override
    @GetMapping("/action-logs")
    public ApiResponse<AdminResponse.ActionLogPage> searchActionLogs(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long adminId,
            @RequestParam(required = false) AdminAction action,
            @RequestParam(required = false) Long targetMemberId,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "50") Integer pageSize
    ) {
        return ApiResponse.success(
                AdminSuccessCode.ACTION_LOGS_FETCHED,
                adminQueryService.searchActionLogs(from, to, adminId, action, targetMemberId, page, pageSize)
        );
    }

    @Override
    @GetMapping("/dashboard")
    public ApiResponse<AdminResponse.Dashboard> getDashboard() {
        return ApiResponse.success(AdminSuccessCode.DASHBOARD_FETCHED, adminQueryService.getDashboard());
    }

    @Override
    @GetMapping("/home/weekly-top-tracks")
    public ApiResponse<WeeklyRankingOverview> getWeeklyRanking() {
        return ApiResponse.success(AdminSuccessCode.WEEKLY_RANKING_FETCHED, adminQueryService.getWeeklyRanking());
    }

    @Override
    @PutMapping("/home/weekly-top-tracks/excluded/{trackId}")
    public ApiResponse<Void> excludeRankingTrack(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long trackId,
            @RequestBody(required = false) @Valid AdminReqDTO.RankingExclusion request
    ) {
        adminCommandService.excludeRankingTrack(authMember.getMember().getId(), trackId,
                request == null ? null : request.reason());
        return ApiResponse.success(AdminSuccessCode.RANKING_TRACK_EXCLUDED, null);
    }

    @Override
    @DeleteMapping("/home/weekly-top-tracks/excluded/{trackId}")
    public ApiResponse<Void> includeRankingTrack(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long trackId
    ) {
        adminCommandService.includeRankingTrack(authMember.getMember().getId(), trackId);
        return ApiResponse.success(AdminSuccessCode.RANKING_TRACK_INCLUDED, null);
    }

    @Override
    @GetMapping("/home/magazine")
    public ApiResponse<MagazineOverview> getMagazine() {
        return ApiResponse.success(AdminSuccessCode.MAGAZINE_FETCHED, adminQueryService.getMagazine());
    }

    @Override
    @GetMapping("/home/magazine/{postId}")
    public ApiResponse<MagazineDetail> getMagazineDetail(@PathVariable Long postId) {
        return ApiResponse.success(AdminSuccessCode.MAGAZINE_DETAIL_FETCHED,
                adminQueryService.getMagazineDetail(postId));
    }

    @Override
    @PatchMapping("/home/magazine/{postId}")
    public ApiResponse<Void> updateMagazineVisible(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long postId,
            @RequestBody @Valid AdminReqDTO.MagazineVisibility request
    ) {
        adminCommandService.updateMagazineVisible(authMember.getMember().getId(), postId, request.visible());
        return ApiResponse.success(AdminSuccessCode.MAGAZINE_VISIBILITY_CHANGED, null);
    }

    @Override
    @PostMapping("/home/magazine/sync")
    public ApiResponse<MagazineOverview> syncMagazine(@AuthenticationPrincipal AuthMember authMember) {
        MagazineOverview.Sync result = adminCommandService.syncMagazine(authMember.getMember().getId());
        // 다른 동기화가 그사이 끝나도 이번 실행의 시각과 결과를 돌려준다.
        return ApiResponse.success(AdminSuccessCode.MAGAZINE_SYNCED,
                new MagazineOverview(adminQueryService.getMagazine().posts(), result));
    }

    @Override
    @GetMapping("/genre-mappings")
    public ApiResponse<AdminResponse.GenreMappings> getGenreMappings() {
        return ApiResponse.success(AdminSuccessCode.GENRE_MAPPINGS_FETCHED, adminQueryService.getGenreMappings());
    }

    @Override
    @PutMapping("/genre-mappings")
    public ApiResponse<Void> saveGenreMapping(
            @AuthenticationPrincipal AuthMember authMember,
            @RequestBody @Valid AdminReqDTO.GenreMappingSave request
    ) {
        adminCommandService.saveGenreMapping(authMember.getMember().getId(), request.itunesGenre(), request.genreId());
        return ApiResponse.success(AdminSuccessCode.GENRE_MAPPING_SAVED, null);
    }

    @Override
    @GetMapping("/tracks/{trackId}")
    public ApiResponse<AdminResponse.TrackDetail> getTrackDetail(@PathVariable Long trackId) {
        return ApiResponse.success(AdminSuccessCode.TRACK_DETAIL_FETCHED, adminQueryService.getTrackDetail(trackId));
    }

    @Override
    @PutMapping("/tracks/{trackId}/genre")
    public ApiResponse<Void> overrideTrackGenre(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long trackId,
            @RequestBody @Valid AdminReqDTO.TrackGenre request
    ) {
        adminCommandService.overrideTrackGenre(authMember.getMember().getId(), trackId, request.genreId());
        return ApiResponse.success(AdminSuccessCode.TRACK_GENRE_OVERRIDDEN, null);
    }

    @Override
    @PutMapping("/tracks/{trackId}/youtube-video")
    public ApiResponse<Void> changeTrackYoutubeVideo(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long trackId,
            @RequestBody @Valid AdminReqDTO.TrackYoutubeVideo request
    ) {
        adminCommandService.changeTrackYoutubeVideo(authMember.getMember().getId(), trackId, request.youtubeVideoId());
        return ApiResponse.success(AdminSuccessCode.TRACK_VIDEO_CHANGED, null);
    }

    @Override
    @DeleteMapping("/tracks/{trackId}/playback-failure")
    public ApiResponse<Void> clearTrackPlaybackFailure(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long trackId
    ) {
        adminCommandService.clearTrackPlaybackFailure(authMember.getMember().getId(), trackId);
        return ApiResponse.success(AdminSuccessCode.TRACK_PLAYBACK_FAILURE_CLEARED, null);
    }
}
