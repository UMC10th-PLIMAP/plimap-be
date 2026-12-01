package com.example.plimap.domain.member.service.command.impl;

import com.example.plimap.domain.member.dto.response.MemberResponse;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.entity.MemberBlock;
import com.example.plimap.domain.member.entity.MemberBlockId;
import com.example.plimap.domain.member.entity.MemberFollow;
import com.example.plimap.domain.member.entity.MemberFollowId;
import com.example.plimap.domain.member.enums.BlockSource;
import com.example.plimap.domain.member.exception.MemberErrorCode;
import com.example.plimap.domain.member.exception.MemberException;
import com.example.plimap.domain.member.repository.MemberBlockRepository;
import com.example.plimap.domain.member.repository.MemberFollowRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.entity.PinLike;
import com.example.plimap.domain.pin.entity.PinLikeId;
import com.example.plimap.domain.pin.repository.PinLikeRepository;
import com.example.plimap.domain.pin.repository.PinRepository;
import com.example.plimap.domain.place.entity.Place;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 차단 시 팔로우·좋아요 정리(pin_like + like_count 네이티브 쿼리 포함)를 실제 DB로 검증한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class MemberBlockIntegrationTest {

    @Autowired
    private MemberCommandService memberCommandService;

    @Autowired
    private MemberQueryService memberQueryService;

    @Autowired
    private MemberBlockRepository memberBlockRepository;

    @Autowired
    private MemberFollowRepository memberFollowRepository;

    @Autowired
    private PinLikeRepository pinLikeRepository;

    @Autowired
    private PinRepository pinRepository;

    @Autowired
    private EntityManager entityManager;

    private int trackSeq = 0;

    @Test
    void 차단하면_두_사람_사이의_팔로우와_좋아요만_지우고_차단_기록을_남긴다() {
        // given
        Member a = saveMember("회원에이");
        Member b = saveMember("회원비");
        Member c = saveMember("회원씨");
        Pin pinA = savePin(a);
        Pin pinB = savePin(b);
        Pin pinC = savePin(c);

        follow(a, b);
        follow(b, a);
        follow(c, a);
        like(pinB, a);
        like(pinA, b);
        like(pinA, c);
        like(pinC, a);
        entityManager.flush();
        entityManager.clear();

        // when
        memberCommandService.block(a.getId(), b.getId());
        entityManager.flush();
        entityManager.clear();

        // then: A↔B 관계만 사라지고, 제3자 C와의 관계는 유지된다.
        assertThat(memberFollowRepository.existsById(new MemberFollowId(a.getId(), b.getId()))).isFalse();
        assertThat(memberFollowRepository.existsById(new MemberFollowId(b.getId(), a.getId()))).isFalse();
        assertThat(memberFollowRepository.existsById(new MemberFollowId(c.getId(), a.getId()))).isTrue();

        assertThat(pinLikeRepository.existsById(new PinLikeId(pinB.getId(), a.getId()))).isFalse();
        assertThat(pinLikeRepository.existsById(new PinLikeId(pinA.getId(), b.getId()))).isFalse();
        assertThat(pinLikeRepository.existsById(new PinLikeId(pinA.getId(), c.getId()))).isTrue();
        assertThat(pinLikeRepository.existsById(new PinLikeId(pinC.getId(), a.getId()))).isTrue();

        assertThat(pinRepository.findLikeCountById(pinA.getId())).isEqualTo(1);
        assertThat(pinRepository.findLikeCountById(pinB.getId())).isZero();
        assertThat(pinRepository.findLikeCountById(pinC.getId())).isEqualTo(1);

        MemberBlock block = memberBlockRepository.findById(new MemberBlockId(a.getId(), b.getId())).orElseThrow();
        assertThat(block.getSource()).isEqualTo(BlockSource.MANUAL);
        assertThat(memberBlockRepository.existsBetween(b.getId(), a.getId())).isTrue();
    }

    @Test
    void 이미_차단했으면_409_차단_중에는_팔로우할_수_없다() {
        // given
        Member a = saveMember("회원에이");
        Member b = saveMember("회원비");
        memberCommandService.block(a.getId(), b.getId());

        // then
        assertThatThrownBy(() -> memberCommandService.block(a.getId(), b.getId()))
                .isInstanceOfSatisfying(MemberException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(MemberErrorCode.ALREADY_BLOCKED));
        // 차단당한 쪽도 차단한 쪽을 팔로우할 수 없다(양방향).
        assertThatThrownBy(() -> memberCommandService.follow(b.getId(), a.getId()))
                .isInstanceOfSatisfying(MemberException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(MemberErrorCode.PROFILE_NOT_VISIBLE));
        assertThatThrownBy(() -> memberCommandService.block(a.getId(), a.getId()))
                .isInstanceOfSatisfying(MemberException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(MemberErrorCode.CANNOT_BLOCK_SELF));
    }

    @Test
    void 차단을_해제하면_기록만_지우고_팔로우는_복원하지_않는다() {
        // given
        Member a = saveMember("회원에이");
        Member b = saveMember("회원비");
        follow(a, b);
        entityManager.flush();
        memberCommandService.block(a.getId(), b.getId());

        // when
        memberCommandService.unblock(a.getId(), b.getId());
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(memberBlockRepository.existsBetween(a.getId(), b.getId())).isFalse();
        assertThat(memberFollowRepository.existsById(new MemberFollowId(a.getId(), b.getId()))).isFalse();
        assertThatThrownBy(() -> memberCommandService.unblock(a.getId(), b.getId()))
                .isInstanceOfSatisfying(MemberException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(MemberErrorCode.NOT_BLOCKED));
    }

    @Test
    void 차단_목록은_한글_영문_숫자기호_순으로_정렬하고_나를_차단한_사람은_제외한다() {
        // given
        Member me = saveMember("나자신");
        for (String nickname : new String[]{"zebra", "123", "다람쥐", "Apple", "9번", "가나", "banana"}) {
            memberCommandService.block(me.getId(), saveMember(nickname).getId());
        }
        // 온보딩 전 회원은 닉네임이 null이다. 정렬 중 NPE 없이 맨 뒤에 온다.
        Member notOnboarded = Member.builder().build();
        entityManager.persist(notOnboarded);
        memberCommandService.block(me.getId(), notOnboarded.getId());
        Member blocksMe = saveMember("나를차단");
        memberCommandService.block(blocksMe.getId(), me.getId());
        entityManager.flush();
        entityManager.clear();

        // when & then
        assertThat(memberQueryService.findBlockedMembers(me.getId()))
                .extracting(MemberResponse.BlockedItem::nickname)
                .containsExactly("가나", "다람쥐", "Apple", "banana", "zebra", "123", "9번", null);
    }

    @Test
    void 탈퇴_시_내가_한_차단과_나를_대상으로_한_차단을_모두_지운다() {
        // given
        Member a = saveMember("회원에이");
        Member b = saveMember("회원비");
        Member c = saveMember("회원씨");
        memberCommandService.block(a.getId(), b.getId());
        memberCommandService.block(c.getId(), a.getId());
        memberCommandService.block(b.getId(), c.getId());

        // when
        memberBlockRepository.deleteAllByMemberId(a.getId());
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(memberBlockRepository.count()).isEqualTo(1);
        assertThat(memberBlockRepository.existsBetween(b.getId(), c.getId())).isTrue();
    }

    private void follow(Member follower, Member following) {
        entityManager.persist(MemberFollow.create(follower, following));
    }

    private void like(Pin pin, Member member) {
        entityManager.persist(PinLike.create(pin, member));
        ReflectionTestUtils.setField(pin, "likeCount", pin.getLikeCount() + 1);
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
                "member-block-test-track-" + (trackSeq++),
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
