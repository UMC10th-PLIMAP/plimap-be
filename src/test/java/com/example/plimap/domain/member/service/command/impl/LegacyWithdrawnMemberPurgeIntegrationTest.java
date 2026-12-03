package com.example.plimap.domain.member.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.auth.entity.SocialAccount;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.repository.SocialAccountRepository;
import com.example.plimap.domain.auth.service.query.AuthQueryService;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.entity.MemberFollow;
import com.example.plimap.domain.member.entity.MemberFollowId;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.repository.MemberFollowRepository;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberWithdrawalCommandService;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.repository.PinRepository;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
 * 이전 정책(소프트 삭제)으로 탈퇴한 회원의 정리(정책 2-7)를 실제 DB로 검증한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class LegacyWithdrawnMemberPurgeIntegrationTest {

    @Autowired
    private MemberWithdrawalCommandService memberWithdrawalCommandService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private PinRepository pinRepository;

    @Autowired
    private SocialAccountRepository socialAccountRepository;

    @Autowired
    private MemberFollowRepository memberFollowRepository;

    @Autowired
    private AuthQueryService authQueryService;

    @Autowired
    private EntityManager entityManager;

    private int seq = 0;

    @Test
    void 탈퇴_14일이_지나지_않은_이전_자동_탈퇴자는_하드_삭제하고_원래_탈퇴일_기준으로_재가입을_제한한다() {
        // given
        Instant withdrawnAt = Instant.now().minus(Duration.ofDays(3)).truncatedTo(ChronoUnit.MICROS);
        Member legacy = saveLegacyWithdrawn(withdrawnAt);
        entityManager.persist(SocialAccount.create(legacy, AuthProvider.KAKAO, "legacy-penalty-subject", "legacy@test.com"));
        Member other = saveMember("다른회원");
        Pin legacyPin = savePin(legacy);
        entityManager.persist(MemberFollow.create(other, legacy));
        entityManager.flush();
        entityManager.clear();
        Long legacyId = legacy.getId();

        // when
        memberWithdrawalCommandService.purgeLegacyWithdrawn(legacyId);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(memberRepository.findById(legacyId)).isEmpty();
        assertThat(pinRepository.findById(legacyPin.getId())).isEmpty();
        assertThat(memberFollowRepository.existsById(new MemberFollowId(other.getId(), legacyId))).isFalse();
        assertThat(socialAccountRepository.findByProviderAndProviderSubject(AuthProvider.KAKAO, "legacy-penalty-subject"))
                .isEmpty();
        assertThat(authQueryService.findRejoinAvailableAt(AuthProvider.KAKAO, "legacy-penalty-subject"))
                .contains(withdrawnAt.plus(Duration.ofDays(14)));
    }

    @Test
    void 탈퇴_14일이_지난_이전_자동_탈퇴자는_재가입_제한_없이_하드_삭제한다() {
        // given
        Member legacy = saveLegacyWithdrawn(Instant.now().minus(Duration.ofDays(20)));
        entityManager.persist(SocialAccount.create(legacy, AuthProvider.KAKAO, "legacy-expired-subject", "old@test.com"));
        entityManager.flush();
        entityManager.clear();

        // when
        memberWithdrawalCommandService.purgeLegacyWithdrawn(legacy.getId());
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(memberRepository.findById(legacy.getId())).isEmpty();
        assertThat(authQueryService.findRejoinAvailableAt(AuthProvider.KAKAO, "legacy-expired-subject")).isEmpty();
    }

    @Test
    void 소셜_계정이_없는_이전_자발적_탈퇴자도_하드_삭제한다() {
        // given
        Member legacy = saveLegacyWithdrawn(Instant.now().minus(Duration.ofDays(1)));
        entityManager.flush();
        entityManager.clear();

        // when
        memberWithdrawalCommandService.purgeLegacyWithdrawn(legacy.getId());
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(memberRepository.findById(legacy.getId())).isEmpty();
    }

    @Test
    void 탈퇴_상태가_아닌_회원은_정리하지_않는다() {
        // given
        Member active = saveMember("활성회원");
        entityManager.clear();

        // when
        memberWithdrawalCommandService.purgeLegacyWithdrawn(active.getId());
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(memberRepository.findById(active.getId())).isPresent();
    }

    private Member saveLegacyWithdrawn(Instant withdrawnAt) {
        Member member = saveMember("탈퇴자" + seq);
        ReflectionTestUtils.setField(member, "nickname", "플리맵사용자" + member.getId());
        ReflectionTestUtils.setField(member, "status", MemberStatus.WITHDRAWN);
        ReflectionTestUtils.setField(member, "deletedAt", withdrawnAt);
        entityManager.flush();
        return member;
    }

    private Member saveMember(String nickname) {
        Member member = Member.builder()
                .nickname(nickname + (seq++))
                .name("이름")
                .build();
        entityManager.persist(member);
        entityManager.flush();
        return member;
    }

    private Pin savePin(Member author) {
        GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
        Place place = Place.createMapSelection("테스트 장소", "서울특별시 테스트구", null,
                geometryFactory.createPoint(new Coordinate(127.0, 37.0)));
        Track track = Track.create("YOUTUBE", "legacy-purge-track-" + (seq++), "테스트 곡", "테스트 가수",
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
