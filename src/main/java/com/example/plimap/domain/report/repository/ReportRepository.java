package com.example.plimap.domain.report.repository;

import com.example.plimap.domain.report.dto.MemberReportReason;
import com.example.plimap.domain.report.dto.ReportReason;
import com.example.plimap.domain.report.entity.Report;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ReportRepository extends JpaRepository<Report, Long> {

    long countByReportedMember_IdAndReviewed(Long memberId, boolean reviewed);

    long countByReportedPin_Member_IdAndReviewed(Long memberId, boolean reviewed);

    long countByReportedPin_Id(Long pinId);

    boolean existsByReporter_IdAndReportedMember_Id(Long reporterId, Long reportedMemberId);

    boolean existsByReporter_IdAndReportedPin_Id(Long reporterId, Long reportedPinId);

    @Modifying
    @Query("delete from Report r where r.reportedPin.id in :pinIds")
    void deleteAllByReportedPinIdIn(List<Long> pinIds);

    @Modifying
    @Query("delete from Report r where r.reportedMember.id = :memberId")
    void deleteAllByReportedMemberId(Long memberId);

    @Modifying
    @Query("delete from Report r where r.reporter.id = :memberId")
    void deleteAllByReporterId(Long memberId);

    // 처리 완료(reviewed)된 신고는 관리자 처리 때 이미 누적에서 빠졌으므로 차감 대상에서 제외한다(이중 차감 방지).
    @Query("select r.reportedPin.id from Report r where r.reporter.id = :memberId and r.reportedPin.id is not null and r.reviewed = false")
    List<Long> findReportedPinIdsByReporterId(Long memberId);

    @Query("select r.reportedMember.id from Report r where r.reporter.id = :memberId and r.reportedMember.id is not null and r.reviewed = false")
    List<Long> findReportedMemberIdsByReporterId(Long memberId);

    @Query("""
            select new com.example.plimap.domain.report.dto.ReportReason(
                r.id, r.reportedPin.id, r.category, r.detail, r.reporter.nickname, r.createdAt)
            from Report r
            where r.reportedPin.id in :pinIds and r.reviewed = false
            order by r.createdAt desc
            """)
    List<ReportReason> findReasonsByReportedPinIds(List<Long> pinIds);

    @Query("""
            select new com.example.plimap.domain.report.dto.MemberReportReason(
                r.id, r.reportedMember.id, r.category, r.detail, r.reporter.nickname, r.createdAt)
            from Report r
            where r.reportedMember.id in :memberIds and r.reviewed = false
            order by r.createdAt desc
            """)
    List<MemberReportReason> findReasonsByReportedMemberIds(List<Long> memberIds);

    @Query("""
            select new com.example.plimap.domain.report.dto.ReportReason(
                r.id, r.reportedPin.id, r.category, r.detail, r.reporter.nickname, r.createdAt)
            from Report r
            where r.id = :reportId and r.reviewed = false
            """)
    Optional<ReportReason> findReasonById(Long reportId);

    @Modifying
    @Query("update Report r set r.reviewed = true where r.reportedPin.id = :pinId and r.reviewed = false")
    void markReviewedByReportedPinId(Long pinId);

    @Modifying
    @Query("update Report r set r.reviewed = true where r.reportedMember.id = :memberId and r.reviewed = false")
    void markReviewedByReportedMemberId(Long memberId);
}
