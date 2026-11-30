package com.example.plimap.domain.report.service.command.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.entity.MemberBlock;
import com.example.plimap.domain.member.entity.MemberBlockId;
import com.example.plimap.domain.member.entity.MemberFollow;
import com.example.plimap.domain.member.entity.MemberFollowId;
import com.example.plimap.domain.member.enums.BlockSource;
import com.example.plimap.domain.member.repository.MemberBlockRepository;
import com.example.plimap.domain.member.repository.MemberFollowRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.exception.PinErrorCode;
import com.example.plimap.domain.pin.exception.PinException;
import com.example.plimap.domain.pin.repository.PinRepository;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.report.dto.request.ReportRequest;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.domain.report.exception.ReportErrorCode;
import com.example.plimap.domain.report.exception.ReportException;
import com.example.plimap.domain.report.service.command.ReportCommandService;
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
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 신고 → 자동 차단 → 차단 해제 후 재신고 흐름과, 처리 완료 신고의 누적 이중 차감 방지를 실제 DB로 검증한다.
 * (탈퇴 회원 · 신고 회원 정책 4-8 회귀 테스트 시나리오 1~7, 10)
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class ReportAutoBlockIntegrationTest {

    private static final ReportRequest.Create ABUSE = new ReportRequest.Create(ReportCategory.ABUSE_OR_HATE_SPEECH, null);

    @Autowired
    private ReportCommandService reportCommandService;

    @Autowired
    private MemberCommandService memberCommandService;

    @Autowired
    private MemberBlockRepository memberBlockRepository;

    @Autowired
    private MemberFollowRepository memberFollowRepository;

    @Autowired
    private PinRepository pinRepository;

    @Autowired
    private EntityManager entityManager;

    private int trackSeq = 0;

    @Test
    void 핀_하나만_신고해도_작성자를_자동_차단하고_팔로우를_끊는다() {
        // given
        Member reporter = saveMember("신고자");
        Member author = saveMember("작성자");
        Pin pin = savePin(author);
        entityManager.persist(MemberFollow.create(reporter, author));
        entityManager.flush();

        // when
        reportCommandService.reportPin(reporter, pin.getId(), ABUSE);
        entityManager.flush();
        entityManager.clear();

        // then
        MemberBlock block = memberBlockRepository.findById(new MemberBlockId(reporter.getId(), author.getId())).orElseThrow();
        assertThat(block.getSource()).isEqualTo(BlockSource.REPORT);
        assertThat(memberFollowRepository.existsById(new MemberFollowId(reporter.getId(), author.getId()))).isFalse();
        assertThat(pinRepository.findById(pin.getId()).orElseThrow().getReportCount()).isEqualTo(1);
    }

    @Test
    void 차단_해제_후에는_신고하지_않은_대상만_신고할_수_있고_신고하면_다시_차단된다() {
        // given: A가 B 프로필을 신고(자동 차단) → 차단 해제
        Member a = saveMember("회원에이");
        Member b = saveMember("회원비");
        Pin pin1 = savePin(b);
        Pin pin2 = savePin(b);
        reportCommandService.reportMember(a, b.getId(), ABUSE);

        // 차단 중에는 B의 핀도 보이지 않으므로 신고할 수 없다 (시나리오 7)
        assertThatThrownBy(() -> reportCommandService.reportPin(a, pin1.getId(), ABUSE))
                .isInstanceOfSatisfying(PinException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(PinErrorCode.PIN_NOT_FOUND));

        memberCommandService.unblock(a.getId(), b.getId());

        // then: 같은 프로필 재신고는 409 (시나리오 3)
        assertThatThrownBy(() -> reportCommandService.reportMember(a, b.getId(), ABUSE))
                .isInstanceOfSatisfying(ReportException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(ReportErrorCode.REPORT_MEMBER_ALREADY_EXISTS));

        // 아직 신고하지 않은 핀은 신고 가능하고 다시 자동 차단된다 (시나리오 4)
        reportCommandService.reportPin(a, pin1.getId(), ABUSE);
        assertThat(memberBlockRepository.existsBetween(a.getId(), b.getId())).isTrue();

        // 다시 해제 → 같은 핀은 409, 다른 핀은 가능 (시나리오 5, 6)
        memberCommandService.unblock(a.getId(), b.getId());
        assertThatThrownBy(() -> reportCommandService.reportPin(a, pin1.getId(), ABUSE))
                .isInstanceOfSatisfying(ReportException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(ReportErrorCode.REPORT_PIN_ALREADY_EXISTS));
        reportCommandService.reportPin(a, pin2.getId(), ABUSE);
        assertThat(memberBlockRepository.existsBetween(a.getId(), b.getId())).isTrue();
    }

    @Test
    void 처리_완료된_신고는_신고자가_탈퇴해도_누적에서_다시_빼지_않는다() {
        // given: 신고 3건 → 관리자 반려(누적 0, 처리 완료) → 새 신고 1건(누적 1)
        Member author = saveMember("작성자");
        Pin pin = savePin(author);
        Member withdrawing = saveMember("탈퇴예정");
        reportCommandService.reportPin(withdrawing, pin.getId(), ABUSE);
        reportCommandService.reportPin(saveMember("신고자둘"), pin.getId(), ABUSE);
        reportCommandService.reportPin(saveMember("신고자셋"), pin.getId(), ABUSE);
        entityManager.flush();
        entityManager.clear();

        Pin managed = pinRepository.findById(pin.getId()).orElseThrow();
        managed.resetReportCount();
        reportCommandService.markPinReportsReviewed(pin.getId());
        reportCommandService.reportPin(saveMember("신고자넷"), pin.getId(), ABUSE);
        entityManager.flush();
        entityManager.clear();

        // when: 처리 완료된 신고를 했던 회원의 신고 이력 삭제(자동 탈퇴 경로)
        reportCommandService.deleteReportsByReporter(withdrawing.getId());
        entityManager.flush();
        entityManager.clear();

        // then: 새 신고 1건만 남아 누적 1 유지 (이전에는 0으로 잘못 줄었다)
        assertThat(pinRepository.findById(pin.getId()).orElseThrow().getReportCount()).isEqualTo(1);
    }

    private Member saveMember(String nickname) {
        Member member = Member.builder()
                .nickname(nickname)
                .name("이름")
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
                "report-auto-block-test-track-" + (trackSeq++),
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
