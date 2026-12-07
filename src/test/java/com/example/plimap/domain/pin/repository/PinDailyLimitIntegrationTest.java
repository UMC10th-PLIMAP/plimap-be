package com.example.plimap.domain.pin.repository;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * 하루 1회 핀 등록 제한(정책 2-4)의 DB 기준을 검증한다: 삭제된 핀도 등록 기록으로 세고,
 * 같은 날 두 번째 등록은 uk_pin_member_registered_on에 걸린다(PinCommandServiceImpl이 이 이름으로 예외를 변환한다).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class PinDailyLimitIntegrationTest {

    private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);

    @Autowired
    private PinRepository pinRepository;

    @Autowired
    private EntityManager entityManager;

    private int seq = 0;

    @Test
    void 삭제된_핀도_그날_등록_기록으로_센다() {
        Member member = saveMember();
        Pin pin = savePin(member, TODAY);
        pin.delete();
        entityManager.flush();

        assertThat(pinRepository.existsByMember_IdAndRegisteredOn(member.getId(), TODAY)).isTrue();
        assertThat(pinRepository.existsByMember_IdAndRegisteredOn(member.getId(), TODAY.plusDays(1))).isFalse();
    }

    @Test
    void 같은_날_두_번째_핀은_유니크_제약에_걸린다() {
        Member member = saveMember();
        savePin(member, TODAY);

        assertThatThrownBy(() -> savePin(member, TODAY))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class, e ->
                        assertThat(e.getCause()).isInstanceOfSatisfying(ConstraintViolationException.class, cause ->
                                assertThat(cause.getConstraintName()).isEqualTo("uk_pin_member_registered_on")));
    }

    @Test
    void 제한_도입_전_핀은_등록일이_없어_하루_여러_건이어도_충돌하지_않는다() {
        Member member = saveMember();
        savePin(member, null);
        savePin(member, null);

        assertThat(pinRepository.existsByMember_IdAndRegisteredOn(member.getId(), TODAY)).isFalse();
    }

    @Test
    void 대시보드_일별_등록_수는_삭제된_핀을_세고_내부_관리자_핀은_뺀다() {
        // given: 다른 데이터와 겹치지 않게 먼 과거 날짜를 쓴다
        LocalDate day = LocalDate.of(2001, 1, 1);
        Pin deleted = savePin(saveMember(), day);
        deleted.delete();
        savePin(saveMember(), day.plusDays(1));
        // is_internal은 updatable = false라 저장 전에 값을 넣는다
        Member internal = Member.builder().nickname("내부" + (seq++)).build();
        ReflectionTestUtils.setField(internal, "internal", true);
        entityManager.persist(internal);
        savePin(internal, day);
        Member admin = Member.builder().nickname("관리자" + (seq++)).role(MemberRole.ADMIN).build();
        entityManager.persist(admin);
        savePin(admin, day);
        entityManager.flush();

        // when
        List<Object[]> rows = pinRepository.countRegisteredByDay(day, day.plusDays(1));

        // then
        assertThat(rows).extracting(row -> row[0], row -> row[1])
                .containsExactlyInAnyOrder(tuple(day, 1L), tuple(day.plusDays(1), 1L));
    }

    private Member saveMember() {
        Member member = Member.builder().nickname("하루한번" + (seq++)).name("이름").build();
        entityManager.persist(member);
        return member;
    }

    // 회원·장소당 활성 핀 1개 제약(uk_pin_member_place_active)을 피하려고 핀마다 장소를 새로 만든다.
    private Pin savePin(Member author, LocalDate registeredOn) {
        Place place = Place.createMapSelection("테스트 장소", "서울특별시 테스트구", null,
                GEOMETRY.createPoint(new Coordinate(127.0, 37.0)));
        Track track = Track.create("YOUTUBE", "pin-daily-limit-" + (seq++), "테스트 곡", "테스트 가수",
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
        ReflectionTestUtils.setField(pin, "registeredOn", registeredOn);
        entityManager.persist(place);
        entityManager.persist(track);
        entityManager.persist(placeTrack);
        return pinRepository.saveAndFlush(pin);
    }
}
