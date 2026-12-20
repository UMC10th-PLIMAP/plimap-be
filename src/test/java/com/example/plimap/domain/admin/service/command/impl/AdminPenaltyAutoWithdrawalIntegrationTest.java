package com.example.plimap.domain.admin.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.admin.repository.AdminActionLogRepository;
import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.auth.entity.SocialAccount;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.repository.SocialAccountRepository;
import com.example.plimap.domain.auth.service.query.AuthQueryService;
import com.example.plimap.domain.member.entity.MemberFollow;
import com.example.plimap.domain.member.entity.MemberFollowId;
import com.example.plimap.domain.member.repository.MemberBlockRepository;
import com.example.plimap.domain.member.repository.MemberFollowRepository;
import com.example.plimap.domain.track.entity.PlaceTrackLike;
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
 * 벌점 자동 탈퇴의 하드 삭제(정책 2-2)를 실제 DB로 검증한다. 신고·알림·핀은 member/pin을 ON DELETE RESTRICT로
 * 참조하므로 삭제 순서가 틀리면 제약 위반이 난다(mock 기반 단위 테스트로는 잡히지 않는 지점).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class AdminPenaltyAutoWithdrawalIntegrationTest {

    private static final Long ADMIN_ID = 999L;

    @Autowired
    private AdminCommandService adminCommandService;

    @Autowired
    private AdminActionLogRepository adminActionLogRepository;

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
    private MemberFollowRepository memberFollowRepository;

    @Autowired
    private MemberBlockRepository memberBlockRepository;

    @Autowired
    private AuthQueryService authQueryService;

    @Autowired
    private EntityManager entityManager;

    private int trackSeq = 0;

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
        adminCommandService.grantPinSanction(ADMIN_ID, pinId, pinReportId, SuspensionPeriod.ONE_DAY);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(pinRepository.findById(pinId)).isEmpty();
        assertThat(reportRepository.existsByReporter_IdAndReportedPin_Id(reporterId, pinId)).isFalse();
        assertThat(reportRepository.existsByReporter_IdAndReportedMember_Id(ownerId, thirdPartyId)).isFalse();
        assertThat(notificationRepository.findById(followNotificationId)).isEmpty();

        // 회원 행과 소셜 계정은 하드 삭제되고, 재가입 제한 기록만 남는다(정책 2-2, 2-3).
        assertThat(memberRepository.findById(ownerId)).isEmpty();
        assertThat(socialAccountRepository.findByProviderAndProviderSubject(AuthProvider.KAKAO, "admin-penalty-kakao-subject"))
                .isEmpty();
        assertThat(authQueryService.findRejoinAvailableAt(AuthProvider.KAKAO, "admin-penalty-kakao-subject")).isPresent();

        // 관리자 활동 로그는 대상 회원이 하드 삭제돼도 남는다(ADM-08 정책 4).
        assertThat(adminActionLogRepository.findAll())
                .filteredOn(log -> log.getTargetMemberId() != null && log.getTargetMemberId().equals(ownerId))
                .singleElement()
                .satisfies(log -> {
                    assertThat(log.getAdminId()).isEqualTo(ADMIN_ID);
                    assertThat(log.getAction()).isEqualTo(AdminAction.PIN_PENALTY);
                    assertThat(log.getTargetId()).isEqualTo(String.valueOf(pinId));
                    assertThat(log.getSummary()).isEqualTo("벌점 누적 자동 탈퇴 · 사유 음란·유해 · 신고 #" + pinReportId);
                    assertThat(log.getCreatedAt()).isNotNull();
                });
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
        adminCommandService.grantMemberSanction(ADMIN_ID, reporterId, SuspensionPeriod.ONE_DAY, ReportCategory.OBSCENE_OR_HARMFUL, null);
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
        adminCommandService.grantMemberSanction(ADMIN_ID, likerId, SuspensionPeriod.ONE_DAY, ReportCategory.OBSCENE_OR_HARMFUL, null);
        entityManager.flush();
        entityManager.clear();

        // then: 좋아요 row는 삭제되고, 그 좋아요가 반영돼 있던 핀의 likeCount는 5에서 4로 보정된다.
        assertThat(pinLikeRepository.findById(new PinLikeId(targetPinId, likerId))).isEmpty();
        Pin reloadedPin = pinRepository.findById(targetPinId).orElseThrow();
        assertThat(reloadedPin.getLikeCount()).isEqualTo(4);
    }

    @Test
    void 탈퇴하면_팔로우_차단_곡_좋아요를_지우고_다른_회원의_곡_좋아요수를_보정하며_빈_곡을_정리한다() {
        // given
        Member withdrawing = saveMember("탈퇴예정");
        ReflectionTestUtils.setField(withdrawing, "penaltyPoint", 3);
        ReflectionTestUtils.setField(withdrawing, "status", MemberStatus.SUSPENDED);
        Member other = saveMember("다른회원");
        Pin myPin = savePin(withdrawing);
        Pin otherPin = savePin(other);
        ReflectionTestUtils.setField(otherPin.getPlaceTrack(), "likeCount", 3);
        entityManager.persist(PlaceTrackLike.create(otherPin.getPlaceTrack(), withdrawing.getId()));
        entityManager.persist(MemberFollow.create(withdrawing, other));
        entityManager.persist(MemberFollow.create(other, withdrawing));
        entityManager.flush();
        memberBlockRepository.insertIfAbsent(other.getId(), withdrawing.getId(), "MANUAL");
        entityManager.clear();

        Long withdrawingId = withdrawing.getId();
        Long otherId = other.getId();

        // when
        adminCommandService.grantMemberSanction(ADMIN_ID, withdrawingId, SuspensionPeriod.PERMANENT, ReportCategory.OTHER, "심각한 위반");
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(memberRepository.findById(withdrawingId)).isEmpty();
        assertThat(memberFollowRepository.existsById(new MemberFollowId(withdrawingId, otherId))).isFalse();
        assertThat(memberFollowRepository.existsById(new MemberFollowId(otherId, withdrawingId))).isFalse();
        assertThat(memberBlockRepository.existsBetween(otherId, withdrawingId)).isFalse();
        // 다른 회원의 곡에 누른 좋아요 수는 3에서 2로 보정된다.
        assertThat(entityManager.find(PlaceTrack.class, otherPin.getPlaceTrack().getId()).getLikeCount()).isEqualTo(2);
        // 내 핀만 있던 곡은 행까지 지워져 재등록 시 복원되지 않고, 다른 회원의 핀은 그대로 남는다.
        assertThat(pinRepository.findById(myPin.getId())).isEmpty();
        assertThat(entityManager.find(PlaceTrack.class, myPin.getPlaceTrack().getId())).isNull();
        assertThat(pinRepository.findById(otherPin.getId())).isPresent();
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
                "admin-penalty-test-track-" + (trackSeq++),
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
