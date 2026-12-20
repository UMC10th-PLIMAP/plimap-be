package com.example.plimap.domain.pin.repository;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.pin.dto.request.PinRequest;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.exception.PinException;
import com.example.plimap.domain.pin.service.command.PinCommandService;
import com.example.plimap.domain.pin.util.PinRegistrationDay;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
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

    @Autowired
    private PinCommandService pinCommandService;

    @Autowired
    private Clock clock;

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

    @ParameterizedTest
    @EnumSource(value = MemberRole.class, names = {"USER", "ADMIN"})
    void 일반_회원과_관리자의_같은_날_두_번째_핀은_유니크_제약에_걸린다(MemberRole role) {
        Member member = saveMember(role);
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
    void 대시보드_일별_등록_수는_핀_행과_별도로_더해_두어_핀이_하드_삭제돼도_줄지_않는다() {
        // given: 다른 데이터와 겹치지 않게 먼 과거 날짜를 쓴다
        LocalDate day = LocalDate.of(2001, 1, 1);
        Member member = saveMember();
        savePin(member, day);
        pinRepository.incrementDailyCount(day);
        pinRepository.incrementDailyCount(day);
        pinRepository.incrementDailyCount(day.plusDays(1));

        // when: 회원 탈퇴로 그 핀이 하드 삭제된다
        pinRepository.deleteByMemberId(member.getId());
        List<Object[]> rows = pinRepository.countRegisteredByDay(day, day.plusDays(1));

        // then
        assertThat(rows).extracting(row -> row[0].toString(), row -> ((Number) row[1]).longValue())
                .containsExactlyInAnyOrder(tuple("2001-01-01", 2L), tuple("2001-01-02", 1L));
    }

    private Member saveMember() {
        return saveMember(MemberRole.USER);
    }

    @Test
    void 테스터는_같은_날_두_핀을_저장하고_권한_회수_후에는_일일_한도를_적용받는다() {
        // given
        Member tester = saveMember(MemberRole.TESTER);
        LocalDate today = PinRegistrationDay.today(clock);
        Pin first = savePin(tester, today);
        Pin second = savePin(tester, today);
        Long memberId = tester.getId();
        Long firstPinId = first.getId();
        Long secondPinId = second.getId();
        entityManager.clear();

        // when
        assertThat(entityManager.createNativeQuery("UPDATE member SET role = 'USER' WHERE id = :id")
                .setParameter("id", memberId).executeUpdate()).isOne();
        Member member = entityManager.find(Member.class, memberId);

        // then
        assertThat(member.getRole()).isEqualTo(MemberRole.USER);
        assertThat(pinRepository.findAllById(List.of(firstPinId, secondPinId)))
                .hasSize(2)
                .allSatisfy(pin -> {
                    assertThat(pin.getRegisteredOn()).isEqualTo(today);
                    assertThat(pin.isDailyLimitApplies()).isFalse();
                });
        assertThat(pinRepository.existsByMember_IdAndRegisteredOn(memberId, today)).isTrue();
        assertThatThrownBy(() -> pinCommandService.createPin(member, pinRequest(0L)))
                .isInstanceOf(PinException.class)
                .hasMessage("핀은 하루에 1번만 등록할 수 있습니다.");
    }

    private Member saveMember(MemberRole role) {
        Member member = Member.builder().nickname("하루한번" + (seq++)).name("이름").role(role).build();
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
        entityManager.persist(place);
        entityManager.persist(track);
        entityManager.persist(placeTrack);
        Pin pin = Pin.create(author, place, placeTrack, pinRequest(place.getId()), registeredOn);
        return pinRepository.saveAndFlush(pin);
    }

    private PinRequest.Create pinRequest(Long placeId) {
        return new PinRequest.Create(37.0, 127.0, placeId, 1L, 0, "테스트 PIN", List.of(), true);
    }
}
