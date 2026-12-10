package com.example.plimap.domain.admin.service.query.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.entity.PenaltyHistory;
import com.example.plimap.domain.admin.enums.PenaltySanction;
import com.example.plimap.domain.admin.enums.PenaltyTargetType;
import com.example.plimap.domain.admin.repository.PenaltyHistoryRepository;
import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.admin.service.query.AdminQueryService;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.report.entity.Report;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class AdminMemberDetailIntegrationTest {

    private static final Long ADMIN_ID = 900L;

    @Autowired
    private AdminQueryService adminQueryService;

    @Autowired
    private AdminCommandService adminCommandService;

    @Autowired
    private PenaltyHistoryRepository penaltyHistoryRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private EntityManager entityManager;

    private int seq = 0;

    @Test
    void 회원_상세에_받은_핀_프로필_신고를_처리_여부별로_센다() {
        // given
        Member member = saveMember();
        Pin pin = savePin(member);
        saveReport(Report.createPinReport(saveMember(), pin, ReportCategory.OTHER, "사유"), false);
        saveReport(Report.createPinReport(saveMember(), pin, ReportCategory.OTHER, "사유"), true);
        saveReport(Report.createMemberReport(saveMember(), member, ReportCategory.OTHER, "사유"), false);
        saveReport(Report.createMemberReport(saveMember(), member, ReportCategory.OTHER, "사유"), false);
        // 다른 회원이 받은 신고는 세지 않는다.
        saveReport(Report.createMemberReport(member, saveMember(), ReportCategory.OTHER, "사유"), false);
        entityManager.flush();
        entityManager.clear();

        // when
        AdminResponse.MemberDetailV2 result = adminQueryService.getMemberDetailV2(member.getId());

        // then
        assertThat(result.reportSummary().pin()).isEqualTo(new AdminResponse.ReportCount(1, 1));
        assertThat(result.reportSummary().profile()).isEqualTo(new AdminResponse.ReportCount(2, 0));
        assertThat(result.pinCount()).isEqualTo(1);
    }

    @Test
    void 벌점_이력을_최신순으로_주고_회원이_하드_삭제되면_함께_지운다() {
        // given
        Member member = saveMember();
        Member admin = saveMember();
        penaltyHistoryRepository.save(PenaltyHistory.create(
                member.getId(), PenaltyTargetType.PIN, 10L, 1, PenaltySanction.SUSPEND_1D, admin.getId(), null));
        penaltyHistoryRepository.save(PenaltyHistory.create(
                member.getId(), PenaltyTargetType.PROFILE, member.getId(), 2, PenaltySanction.SUSPEND_3D, ADMIN_ID, "메모"));
        entityManager.flush();
        entityManager.clear();

        // when
        AdminResponse.MemberDetailV2 result = adminQueryService.getMemberDetailV2(member.getId());

        // then: 나중에 저장한 이력이 먼저 온다(생성 시각 내림차순, 같으면 id 내림차순).
        assertThat(result.penaltyHistory()).extracting(AdminResponse.PenaltyHistoryItem::sanction)
                .containsExactly(PenaltySanction.SUSPEND_3D, PenaltySanction.SUSPEND_1D);
        assertThat(result.penaltyHistory()).extracting(AdminResponse.PenaltyHistoryItem::adminNickname)
                .containsExactly(null, admin.getNickname());

        // when: 탈퇴(하드 삭제)
        memberRepository.hardDeleteById(member.getId());
        entityManager.clear();

        // then
        assertThat(penaltyHistoryRepository.findByMemberIdOrderByCreatedAtDescIdDesc(member.getId())).isEmpty();
    }

    @Test
    void 핀_벌점으로_함께_삭제된_신고도_처리_완료로_센다() {
        // given: 처리 전 핀 신고 2건
        Member admin = saveMember();
        Member member = saveMember();
        Pin pin = savePin(member);
        saveReport(Report.createPinReport(saveMember(), pin, ReportCategory.OTHER, "사유"), false);
        saveReport(Report.createPinReport(saveMember(), pin, ReportCategory.OTHER, "사유"), false);
        entityManager.flush();
        assertThat(adminQueryService.getMemberDetailV2(member.getId()).reportSummary().pin())
                .isEqualTo(new AdminResponse.ReportCount(2, 0));

        // when: 실제 벌점 처리 경로(핀과 그 신고가 삭제된다)
        adminCommandService.processPinReport(admin.getId(), pin.getId(), true, ReportCategory.OTHER, "사유", null);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(adminQueryService.getMemberDetailV2(member.getId()).reportSummary().pin())
                .isEqualTo(new AdminResponse.ReportCount(0, 2));
    }

    @Test
    void 닉네임이_없는_관리자가_남긴_벌점_이력도_조회한다() {
        // given: 온보딩 전이라 닉네임이 없는 관리자
        Member member = saveMember();
        Member adminWithoutNickname = Member.builder().build();
        entityManager.persist(adminWithoutNickname);
        penaltyHistoryRepository.save(PenaltyHistory.create(member.getId(), PenaltyTargetType.PROFILE, member.getId(),
                1, PenaltySanction.SUSPEND_1D, adminWithoutNickname.getId(), null));
        entityManager.flush();
        entityManager.clear();

        // when
        AdminResponse.MemberDetailV2 result = adminQueryService.getMemberDetailV2(member.getId());

        // then
        assertThat(result.penaltyHistory()).singleElement().satisfies(item -> {
            assertThat(item.adminId()).isEqualTo(adminWithoutNickname.getId());
            assertThat(item.adminNickname()).isNull();
        });
    }

    @Test
    void 삭제된_관리자의_닉네임은_벌점_이력에_내려주지_않는다() {
        // given: 이전 정책으로 소프트 삭제된 채 남은 관리자
        Member member = saveMember();
        Member deletedAdmin = saveMember();
        deletedAdmin.delete();
        penaltyHistoryRepository.save(PenaltyHistory.create(member.getId(), PenaltyTargetType.PROFILE, member.getId(),
                1, PenaltySanction.SUSPEND_1D, deletedAdmin.getId(), null));
        entityManager.flush();
        entityManager.clear();

        // when
        AdminResponse.MemberDetailV2 result = adminQueryService.getMemberDetailV2(member.getId());

        // then
        assertThat(result.penaltyHistory()).singleElement().satisfies(item -> {
            assertThat(item.adminId()).isEqualTo(deletedAdmin.getId());
            assertThat(item.adminNickname()).isNull();
        });
    }

    private void saveReport(Report report, boolean reviewed) {
        ReflectionTestUtils.setField(report, "reviewed", reviewed);
        entityManager.persist(report);
    }

    private Member saveMember() {
        Member member = Member.builder().nickname("상세" + (seq++)).build();
        entityManager.persist(member);
        entityManager.flush();
        return member;
    }

    private Pin savePin(Member author) {
        GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
        Place place = Place.createMapSelection("테스트 장소", "서울특별시 테스트구", null,
                geometryFactory.createPoint(new Coordinate(127.0, 37.0)));
        Track track = Track.create("YOUTUBE", "admin-detail-track-" + (seq++), "테스트 곡", "테스트 가수",
                null, null, null, null);
        PlaceTrack placeTrack = PlaceTrack.create(place, track);
        Pin pin = Pin.builder()
                .member(author)
                .place(place)
                .placeTrack(placeTrack)
                .clipStartMs(0)
                .introduction("테스트 PIN")
                .isFeedPublic(true)
                .build();
        entityManager.persist(place);
        entityManager.persist(track);
        entityManager.persist(placeTrack);
        entityManager.persist(pin);
        entityManager.flush();
        return pin;
    }
}
