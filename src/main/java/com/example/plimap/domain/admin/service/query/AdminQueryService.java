package com.example.plimap.domain.admin.service.query;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.dto.WeeklyRankingOverview;
import com.example.plimap.domain.inquiry.enums.InquiryCategory;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import java.time.LocalDate;

public interface AdminQueryService {

    AdminResponse.ReportedPinPage getReportedPins(PinReportFilter filter, int page, int pageSize);

    AdminResponse.ReportedMemberPage getReportedMembers(PinReportFilter filter, int page, int pageSize);

    AdminResponse.MemberPage getMembers(String query, MemberStatus status, int page, int pageSize);

    AdminResponse.MemberDetail getMemberDetail(Long memberId);

    AdminResponse.InquiryPage getInquiries(InquiryCategory category, String cursor, Integer pageSize);

    AdminResponse.InquiryDetail getInquiryDetail(Long inquiryId);

    AdminResponse.MemberListPage searchMembers(String query, MemberStatus status, AuthProvider provider,
                                               boolean includeInternal, int page, int pageSize);

    AdminResponse.MemberDetailV2 getMemberDetailV2(Long memberId);

    AdminResponse.Dashboard getDashboard();

    WeeklyRankingOverview getWeeklyRanking();

    MagazineOverview getMagazine();

    MagazineDetail getMagazineDetail(Long postId);

    AdminResponse.GenreMappings getGenreMappings();

    AdminResponse.TrackDetail getTrackDetail(Long trackId);

    // from·to는 KST 날짜(양 끝 포함). 생략하면 오늘까지 최근 30일이다.
    AdminResponse.ActionLogPage searchActionLogs(LocalDate from, LocalDate to, Long adminId, AdminAction action,
                                                 Long targetMemberId, int page, int pageSize);
}
