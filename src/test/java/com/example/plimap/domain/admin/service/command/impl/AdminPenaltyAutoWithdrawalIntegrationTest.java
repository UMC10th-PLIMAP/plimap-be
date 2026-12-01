package com.example.plimap.domain.admin.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.auth.entity.SocialAccount;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.repository.SocialAccountRepository;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.notification.entity.Notification;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.notification.repository.NotificationRepository;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.entity.PinLike;
import com.example.plimap.domain.pin.entity.PinLikeId;
import com.example.plimap.domain.pin.repository.PinLikeRepository;
import com.example.plimap.domain.pin.repository.PinRepository;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.report.entity.Report;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.domain.report.repository.ReportRepository;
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

/**
 * report.reported_pin_id / notification.pin_id는 ON DELETE RESTRICT라, 벌점 4점 도달로
 * 핀을 하드삭제할 때 그 핀을 참조하는 row를 먼저 지우지 않으면 DB 제약 위반이 난다.
 * 이 순서를 실제 DB로 검증한다(mock 기반 단위 테스트로는 잡히지 않는 지점).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class AdminPenaltyAutoWithdrawalIntegrationTest {

    @Autowired
    private AdminCommandService adminCommandService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private PinRepository pinRepository;

    @Autowired
    private PinLikeRepository pinLikeRepository;

    @Autowired
    private ReportRepository reportRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private SocialAccountRepository socialAccountRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void 벌점_4점_도달시_연관_신고_알림을_먼저_지우고_핀을_하드삭제한다() {
        // given
        Member owner = saveMember("작성자");
        ReflectionTestUtils.setField(owner, "penaltyPoint", 3);
        ReflectionTestUtils.setField(owner, "status", MemberStatus.SUSPENDED);
        entityManager.persist(SocialAccount.create(owner, AuthProvider.KAKAO, "admin-penalty-kakao-subject", "owner@test.com"));

        Member reporter = saveMember("신고자");
        Member thirdParty = saveMember("제3자");
        Pin pin = savePin(owner);

        Report pinReport = Report.createPinReport(reporter, pin, ReportCategory.OBSCENE_OR_HARMFUL, null);
        entityManager.persist(pinReport);
        entityManager.persist(Notification.create(reporter, owner, pin, NotificationType.PIN_CREATED));
        // 핀과 무관한 팔로우 알림(pin_id 없음)도 탈퇴 시 함께 지워져야 한다.
        Notification followNotification = Notification.create(reporter, owner, null, NotificationType.FOLLOW);
        entityManager.persist(followNotification);
        // 탈퇴 대상 회원이 다른 회원을 신고한 이력도 함께 지워져야 한다.
        entityManager.persist(Report.createMemberReport(owner, thirdParty, ReportCategory.ABUSE_OR_HATE_SPEECH, null));
        entityManager.flush();
        entityManager.clear();

        Long pinId = pin.getId();
        Long ownerId = owner.getId();
        Long reporterId = reporter.getId();
        Long thirdPartyId = thirdParty.getId();
        Long followNotificationId = followNotification.getId();
        Long pinReportId = pinReport.getId();

        // when
        adminCommandService.grantPinSanction(pinId, pinReportId, SuspensionPeriod.ONE_DAY);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(pinRepository.findById(pinId)).isEmpty();
        assertThat(reportRepository.existsByReporter_IdAndReportedPin_Id(reporterId, pinId)).isFalse();
        assertThat(reportRepository.existsByReporter_IdAndReportedMember_Id(ownerId, thirdPartyId)).isFalse();
        assertThat(notificationRepository.findById(followNotificationId)).isEmpty();

        Member withdrawn = memberRepository.findById(ownerId).orElseThrow();
        assertThat(withdrawn.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(withdrawn.getPenaltyPoint()).isEqualTo(4);
        assertThat(withdrawn.isDeleted()).isTrue();

        // SocialAccount는 재가입 영구 차단의 근거라 유지되어야 한다.
        assertThat(socialAccountRepository.findByProviderAndProviderSubject(AuthProvider.KAKAO, "admin-penalty-kakao-subject"))
                .isPresent();
    }

    @Test
    void 벌점_4점_도달시_다른_대상에_대한_신고로_쌓인_신고누적도_함께_보정한다() {
        // given
        Member pinOwner = saveMember("핀주인");
        Pin targetPin = savePin(pinOwner);
        ReflectionTestUtils.setField(targetPin, "reportCount", 10);

        Member withdrawingReporter = saveMember("탈퇴예정신고자");
        ReflectionTestUtils.setField(withdrawingReporter, "penaltyPoint", 3);
        ReflectionTestUtils.setField(withdrawingReporter, "status", MemberStatus.SUSPENDED);

        entityManager.persist(Report.createPinReport(
                withdrawingReporter, targetPin, ReportCategory.OBSCENE_OR_HARMFUL, null));
        entityManager.flush();
        entityManager.clear();

        Long targetPinId = targetPin.getId();
        Long reporterId = withdrawingReporter.getId();

        // when
        adminCommandService.grantMemberSanction(reporterId, SuspensionPeriod.ONE_DAY, ReportCategory.OBSCENE_OR_HARMFUL, null);
        entityManager.flush();
        entityManager.clear();

        // then: 신고 row는 삭제되고, 그 신고가 반영돼 있던 핀의 reportCount는 10에서 9로 보정된다.
        assertThat(reportRepository.existsByReporter_IdAndReportedPin_Id(reporterId, targetPinId)).isFalse();
        Pin reloadedPin = pinRepository.findById(targetPinId).orElseThrow();
        assertThat(reloadedPin.getReportCount()).isEqualTo(9);
    }

    @Test
    void 벌점_4점_도달시_다른_회원_핀에_누른_좋아요도_하드삭제하고_대상_좋아요수를_보정한다() {
        // given
        Member pinOwner = saveMember("핀주인");
        Pin targetPin = savePin(pinOwner);
        ReflectionTestUtils.setField(targetPin, "likeCount", 5);

        Member withdrawingLiker = saveMember("탈퇴예정좋아요");
        ReflectionTestUtils.setField(withdrawingLiker, "penaltyPoint", 3);
        ReflectionTestUtils.setField(withdrawingLiker, "status", MemberStatus.SUSPENDED);

        entityManager.persist(PinLike.create(targetPin, withdrawingLiker));
        entityManager.flush();
        entityManager.clear();

        Long targetPinId = targetPin.getId();
        Long likerId = withdrawingLiker.getId();

        // when
        adminCommandService.grantMemberSanction(likerId, SuspensionPeriod.ONE_DAY, ReportCategory.OBSCENE_OR_HARMFUL, null);
        entityManager.flush();
        entityManager.clear();

        // then: 좋아요 row는 삭제되고, 그 좋아요가 반영돼 있던 핀의 likeCount는 5에서 4로 보정된다.
        assertThat(pinLikeRepository.findById(new PinLikeId(targetPinId, likerId))).isEmpty();
        Pin reloadedPin = pinRepository.findById(targetPinId).orElseThrow();
        assertThat(reloadedPin.getLikeCount()).isEqualTo(4);
    }

    private Member saveMember(String nickname) {
        Member member = Member.builder()
                .nickname(nickname)
                .name(nickname)
                .build();
        entityManager.persist(member);
        entityManager.flush();
        return member;
    }

    private Pin savePin(Member author) {
        GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
        Place place = Place.createMapSelection(
                "테스트 장소",
                "서울특별시 테스트구",
                null,
                geometryFactory.createPoint(new Coordinate(127.0, 37.0))
        );
        Track track = Track.create(
                "YOUTUBE",
                "admin-penalty-test-track",
                "테스트 곡",
                "테스트 가수",
                null,
                null,
                null,
                null
        );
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
