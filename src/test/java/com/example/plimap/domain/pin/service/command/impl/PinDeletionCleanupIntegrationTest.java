package com.example.plimap.domain.pin.service.command.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.notification.entity.Notification;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.service.command.PinCommandService;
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
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 핀 삭제 공통 처리(정책 1-5, 2-5)를 실제 DB로 검증한다:
 * 신고·알림 정리, 남은 핀이 0건인 곡 삭제(장소는 유지), 하드 삭제 시 RESTRICT FK.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class PinDeletionCleanupIntegrationTest {

    private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);

    @Autowired
    private PinCommandService pinCommandService;

    @Autowired
    private EntityManager entityManager;

    private int trackSeq = 0;

    @Test
    void 곡의_마지막_핀을_지우면_곡은_삭제되고_장소는_남으며_핀의_신고와_알림이_정리된다() {
        // given
        Member author = saveMember("작성자");
        Member reporter = saveMember("신고자");
        Place place = savePlace();
        PlaceTrack placeTrack = savePlaceTrack(place);
        Pin pin = savePin(author, placeTrack);
        entityManager.persist(Report.createPinReport(reporter, pin, ReportCategory.OBSCENE_OR_HARMFUL, null));
        entityManager.persist(Notification.create(author, reporter, pin, NotificationType.PIN_LIKED));
        flushAndClear();

        // when
        pinCommandService.deletePin(entityManager.find(Member.class, author.getId()), pin.getId());
        flushAndClear();

        // then
        assertThat(entityManager.find(Pin.class, pin.getId()).isDeleted()).isTrue();
        assertThat(entityManager.find(PlaceTrack.class, placeTrack.getId()).isDeleted()).isTrue();
        assertThat(entityManager.find(Place.class, place.getId()).isDeleted()).isFalse();
        assertThat(count("select count(r) from Report r where r.reportedPin.id = " + pin.getId())).isZero();
        assertThat(count("select count(n) from Notification n where n.pin.id = " + pin.getId())).isZero();
    }

    @Test
    void 다른_핀이_남은_곡은_유지되고_핀이_0건인_곡만_삭제된다() {
        // given: 장소에 곡 A(핀 2개), 곡 B(핀 1개). 한 회원은 한 장소에 활성 핀을 하나만 가질 수 있다.
        Member a1Author = saveMember("에이작성");
        Member a2Author = saveMember("에이작성둘");
        Member b1Author = saveMember("비작성");
        Place place = savePlace();
        PlaceTrack trackA = savePlaceTrack(place);
        PlaceTrack trackB = savePlaceTrack(place);
        Pin a1 = savePin(a1Author, trackA);
        savePin(a2Author, trackA);
        Pin b1 = savePin(b1Author, trackB);
        flushAndClear();

        // when: 곡 A의 핀 하나, 곡 B의 유일한 핀을 삭제
        pinCommandService.deletePin(entityManager.find(Member.class, a1Author.getId()), a1.getId());
        pinCommandService.deletePin(entityManager.find(Member.class, b1Author.getId()), b1.getId());
        flushAndClear();

        // then: 곡 A는 핀이 남아 유지, 곡 B는 삭제
        assertThat(entityManager.find(PlaceTrack.class, trackA.getId()).isDeleted()).isFalse();
        assertThat(entityManager.find(PlaceTrack.class, trackB.getId()).isDeleted()).isTrue();
        assertThat(entityManager.find(Place.class, place.getId()).isDeleted()).isFalse();
    }

    @Test
    void 벌점으로_핀을_지워도_같은_정리_흐름을_탄다() {
        Member author = saveMember("작성자");
        Place place = savePlace();
        PlaceTrack placeTrack = savePlaceTrack(place);
        Pin pin = savePin(author, placeTrack);
        flushAndClear();

        pinCommandService.penalizePin(pin.getId());
        flushAndClear();

        assertThat(entityManager.find(PlaceTrack.class, placeTrack.getId()).isDeleted()).isTrue();
        assertThat(entityManager.find(Place.class, place.getId()).isDeleted()).isFalse();
    }

    @Test
    void 회원_핀을_하드_삭제하면_신고와_알림을_먼저_지워_RESTRICT에_걸리지_않고_빈_곡을_정리한다() {
        // given: 탈퇴할 회원의 핀에 다른 회원의 신고·알림이 달려 있음.
        // 장소 A에는 탈퇴 회원의 핀만, 장소 B의 곡에는 다른 회원 핀도 있음
        Member withdrawing = saveMember("탈퇴회원");
        Member other = saveMember("다른회원");
        Place onlyMinePlace = savePlace();
        Place sharedPlace = savePlace();
        PlaceTrack onlyMine = savePlaceTrack(onlyMinePlace);
        PlaceTrack shared = savePlaceTrack(sharedPlace);
        Pin myPin1 = savePin(withdrawing, onlyMine);
        savePin(withdrawing, shared);
        savePin(other, shared);
        entityManager.persist(Report.createPinReport(other, myPin1, ReportCategory.ABUSE_OR_HATE_SPEECH, null));
        entityManager.persist(Notification.create(withdrawing, other, myPin1, NotificationType.PIN_LIKED));
        flushAndClear();

        // when
        pinCommandService.hardDeleteAllByMember(withdrawing.getId());
        flushAndClear();

        // then
        assertThat(count("select count(p) from Pin p where p.member.id = " + withdrawing.getId())).isZero();
        // 핀이 모두 하드 삭제된 곡은 행까지 지운다(재등록 시 옛 좋아요와 함께 복원되지 않도록).
        assertThat(entityManager.find(PlaceTrack.class, onlyMine.getId())).isNull();
        assertThat(entityManager.find(Place.class, onlyMinePlace.getId()).isDeleted()).isFalse();
        assertThat(entityManager.find(PlaceTrack.class, shared.getId()).isDeleted()).isFalse();
        assertThat(entityManager.find(Place.class, sharedPlace.getId()).isDeleted()).isFalse();
    }

    private long count(String jpql) {
        return entityManager.createQuery(jpql, Long.class).getSingleResult();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private Member saveMember(String nickname) {
        Member member = Member.builder().nickname(nickname).name("이름").build();
        entityManager.persist(member);
        return member;
    }

    private Place savePlace() {
        Place place = Place.createMapSelection("테스트 장소", "서울특별시 테스트구", null,
                GEOMETRY.createPoint(new Coordinate(127.0, 37.0)));
        entityManager.persist(place);
        return place;
    }

    private PlaceTrack savePlaceTrack(Place place) {
        Track track = Track.create("YOUTUBE", "pin-deletion-cleanup-" + (trackSeq++), "테스트 곡", "테스트 가수",
                null, null, null, null);
        entityManager.persist(track);
        PlaceTrack placeTrack = PlaceTrack.create(place, track);
        entityManager.persist(placeTrack);
        return placeTrack;
    }

    private Pin savePin(Member author, PlaceTrack placeTrack) {
        Pin pin = Pin.builder()
                .member(author)
                .place(placeTrack.getPlace())
                .placeTrack(placeTrack)
                .clipStartMs(0)
                .introduction("테스트 PIN")
                .isFeedPublic(true)
                .build();
        entityManager.persist(pin);
        entityManager.flush();
        return pin;
    }
}
