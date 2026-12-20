package com.example.plimap.domain.admin.service.query.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.service.query.AdminQueryService;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import com.example.plimap.domain.report.entity.Report;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

/**
 * 신고된 프로필 목록(ADM-04)을 실제 DB로 검증한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class AdminReportedMembersIntegrationTest {

    @Autowired
    private AdminQueryService adminQueryService;

    @Autowired
    private EntityManager entityManager;

    private int seq = 0;

    @Test
    void 신고_누적_순으로_정렬하고_처리_전_신고_사유만_담는다() {
        // given
        Member reporter = saveMember(0);
        Member hidden = saveMember(12);
        Member reported = saveMember(2);
        saveMember(0);
        Member deleted = saveMember(5);
        ReflectionTestUtils.setField(deleted, "deletedAt", Instant.now());
        Report pending = Report.createMemberReport(reporter, reported, ReportCategory.OTHER, "부적절한 소개");
        Report reviewed = Report.createMemberReport(saveMember(0), reported, ReportCategory.OBSCENE_OR_HARMFUL, null);
        ReflectionTestUtils.setField(reviewed, "reviewed", true);
        entityManager.persist(pending);
        entityManager.persist(reviewed);
        entityManager.flush();
        entityManager.clear();

        // when
        AdminResponse.ReportedMemberPage result = adminQueryService.getReportedMembers(PinReportFilter.ALL, 1, 100);

        // then (다른 테스트가 커밋한 회원이 섞일 수 있어 이 테스트의 회원만 본다)
        List<AdminResponse.ReportedMemberItem> mine = mine(result, hidden, reported, deleted);
        assertThat(mine).extracting(AdminResponse.ReportedMemberItem::memberId)
                .containsExactly(hidden.getId(), reported.getId());
        assertThat(mine.get(0).autoHidden()).isTrue();
        AdminResponse.ReportedMemberItem second = mine.get(1);
        assertThat(second.autoHidden()).isFalse();
        assertThat(second.reasons()).extracting(AdminResponse.ReportReasonItem::reportId)
                .containsExactly(pending.getId());
        assertThat(second.reasons().get(0).reporterNickname()).isEqualTo(reporter.getNickname());
    }

    @Test
    void 자동_숨김_필터와_10회_미만_필터로_나눠_조회한다() {
        // given
        Member hidden = saveMember(10);
        Member below = saveMember(9);
        entityManager.flush();
        entityManager.clear();

        // when
        AdminResponse.ReportedMemberPage autoHidden =
                adminQueryService.getReportedMembers(PinReportFilter.AUTO_HIDDEN, 1, 100);
        AdminResponse.ReportedMemberPage belowThreshold =
                adminQueryService.getReportedMembers(PinReportFilter.BELOW_THRESHOLD, 1, 100);

        // then
        assertThat(mine(autoHidden, hidden, below)).extracting(AdminResponse.ReportedMemberItem::memberId)
                .containsExactly(hidden.getId());
        assertThat(mine(belowThreshold, hidden, below)).extracting(AdminResponse.ReportedMemberItem::memberId)
                .containsExactly(below.getId());
    }

    private List<AdminResponse.ReportedMemberItem> mine(AdminResponse.ReportedMemberPage page, Member... members) {
        List<Long> ids = Arrays.stream(members).map(Member::getId).toList();
        return page.items().stream().filter(item -> ids.contains(item.memberId())).toList();
    }

    private Member saveMember(int reportCount) {
        Member member = Member.builder()
                .nickname("신고테스트" + (seq++))
                .name("이름")
                .introduction("자기소개")
                .build();
        ReflectionTestUtils.setField(member, "reportCount", reportCount);
        entityManager.persist(member);
        return member;
    }
}
