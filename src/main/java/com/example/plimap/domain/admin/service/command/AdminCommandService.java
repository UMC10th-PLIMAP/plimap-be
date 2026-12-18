package com.example.plimap.domain.admin.service.command;

import com.example.plimap.domain.home.enums.MagazineSyncStatus;
import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.report.enums.ReportCategory;

public interface AdminCommandService {

    void reviewPinReport(Long adminId, Long pinId, boolean grantPenalty);

    void reviewProfileReport(Long adminId, Long memberId, boolean grantPenalty);

    void grantPinSanction(Long adminId, Long pinId, Long reportId, SuspensionPeriod period);

    void grantMemberSanction(Long adminId, Long memberId, SuspensionPeriod period, ReportCategory reasonCategory, String reasonDetail);

    // 문제없음이면 null, 벌점이면 처리 후 작성자 상태를 반환한다(ADM-03).
    AdminResponse.PinReportResult processPinReport(Long adminId, Long pinId, boolean grantPenalty,
                                                   ReportCategory category, String detail, String memo);

    // 문제없음이면 null, 벌점이면 새 닉네임과 처리 후 상태를 반환한다(ADM-04).
    AdminResponse.ProfileReportResult processProfileReport(Long adminId, Long memberId, boolean grantPenalty,
                                                           ReportCategory category, String detail, String memo);

    AdminResponse.MemberDetail regenerateMemberNickname(Long adminId, Long memberId);

    AdminResponse.MemberInternal changeMemberInternal(Long adminId, Long memberId, boolean internal);

    // 이메일 원문을 돌려주고 열람을 활동 로그에 남긴다(ADM-05 정책 2).
    AdminResponse.MemberEmail viewMemberEmail(Long adminId, Long memberId);

    // 관리자 로그인 기록(ADM-00·08)
    void recordAdminLogin(Long adminId);

    // 주간 랭킹 제외·해제(ADM-06). 실제로 바뀐 경우에만 활동 로그에 남긴다.
    void excludeRankingTrack(Long adminId, Long trackId, String reason);

    void includeRankingTrack(Long adminId, Long trackId);

    // 매거진 노출 변경(ADM-06). 실제로 바뀐 경우에만 활동 로그에 남긴다.
    void updateMagazineVisible(Long adminId, Long postId, boolean visible);

    // 매거진 수동 동기화(ADM-06). 성공·실패 모두 활동 로그에 남긴다.
    MagazineSyncStatus syncMagazine(Long adminId);

    // 장르 매핑·곡 장르 지정(ADM-07). genreId null은 각각 '매핑 안 함'·지정 해제다.
    void saveGenreMapping(Long adminId, String itunesGenre, Long genreId);

    void overrideTrackGenre(Long adminId, Long trackId, Long genreId);

    // YouTube 영상 교체·재생 실패 캐시 초기화(ADM-07). 실제로 바뀐 경우에만 활동 로그에 남긴다.
    void changeTrackYoutubeVideo(Long adminId, Long trackId, String youtubeVideoId);

    void clearTrackPlaybackFailure(Long adminId, Long trackId);
}
