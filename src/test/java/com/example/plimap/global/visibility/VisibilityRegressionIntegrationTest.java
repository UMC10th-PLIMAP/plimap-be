package com.example.plimap.global.visibility;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.entity.MemberFollow;
import com.example.plimap.domain.member.repository.query.MemberFollowRow;
import com.example.plimap.domain.member.repository.query.MemberQueryRepository;
import com.example.plimap.domain.member.repository.query.MemberSearchRow;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.notification.entity.Notification;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.notification.repository.query.NotificationQueryRepository;
import com.example.plimap.domain.notification.repository.query.NotificationRow;
import com.example.plimap.domain.pin.dto.PlacePinInfo;
import com.example.plimap.domain.pin.dto.request.PinRequest;
import com.example.plimap.domain.pin.dto.response.PinResponse;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.exception.PinErrorCode;
import com.example.plimap.domain.pin.exception.PinException;
import com.example.plimap.domain.pin.repository.query.ClusterAndPinQueryRepository;
import com.example.plimap.domain.pin.repository.query.PinQueryRepository;
import com.example.plimap.domain.pin.service.command.PinCommandService;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.report.dto.request.ReportRequest;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.domain.report.service.command.ReportCommandService;
import com.example.plimap.domain.track.dto.PlaceTrackQueryResult;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.enums.PlaceTrackSort;
import com.example.plimap.domain.track.repository.query.PlaceTrackQueryRepository;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 재발 방지 회귀 테스트(탈퇴 회원 · 신고 회원 정책 4-6):
 * A가 B를 차단한 상태에서 핀·프로필을 반환하는 조회 경로를 호출해 B 데이터가 0건인지 확인한다.
 * 새 조회 API를 추가하면 이 클래스에도 케이스를 추가한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class VisibilityRegressionIntegrationTest {

    private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);
    private static final PinRequest.UserLocation USER_LOCATION = new PinRequest.UserLocation(37.0, 127.0);

    @Autowired
    private MemberCommandService memberCommandService;

    @Autowired
    private PinCommandService pinCommandService;

    @Autowired
    private PinQueryRepository pinQueryRepository;

    @Autowired
    private ClusterAndPinQueryRepository clusterAndPinQueryRepository;

    @Autowired
    private PlaceTrackQueryRepository placeTrackQueryRepository;

    @Autowired
    private MemberQueryRepository memberQueryRepository;

    @Autowired
    private NotificationQueryRepository notificationQueryRepository;

    @Autowired
    private ReportCommandService reportCommandService;

    @Autowired
    private EntityManager entityManager;

    private Member viewer;
    private Member blocked;
    private Member other;
    private Place place;
    private Pin blockedPin;
    private Pin otherPin;
    private PlaceTrack blockedTrack;

    @BeforeEach
    void setUp() {
        viewer = saveMember("뷰어회원");
        blocked = saveMember("차단대상");
        other = saveMember("다른회원");
        place = Place.createMapSelection("테스트 장소", "서울특별시 테스트구", null,
                GEOMETRY.createPoint(new Coordinate(127.0, 37.0)));
        entityManager.persist(place);

        // B가 장소 핀을 먼저 만들고(생성자), 다른 곡으로 C가 나중에 등록한다.
        blockedTrack = savePlaceTrack("visibility-blocked");
        blockedPin = savePin(blocked, blockedTrack);
        otherPin = savePin(other, savePlaceTrack("visibility-other"));
        entityManager.persist(MemberFollow.create(blocked, other));
        // 차단 전에 B가 A를 팔로우해 A에게 쌓인 알림
        entityManager.persist(Notification.create(viewer, blocked, null, NotificationType.FOLLOW));
        entityManager.persist(Notification.create(viewer, other, null, NotificationType.FOLLOW));
        entityManager.flush();

        memberCommandService.block(viewer.getId(), blocked.getId());
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void 차단한_회원의_핀과_프로필은_모든_조회_경로에서_0건이다() {
        Long viewerId = viewer.getId();

        // 장소 핀 생성자·등록 수: 보이는 핀 중 가장 먼저 등록한 사람(C)이 생성자가 된다.
        PlacePinInfo pinInfo = pinQueryRepository.findPinInfosByPlaceIds(List.of(place.getId()), viewerId).get(place.getId());
        assertThat(pinInfo.firstPinCreatorNickname()).isEqualTo("다른회원");
        assertThat(pinInfo.pinCount()).isEqualTo(1L);

        // 장소별 곡 목록("N명이 등록"): B만 등록한 곡은 목록에서 빠진다.
        assertThat(placeTrackQueryRepository.findPlaceTracks(place.getId(), viewerId, PlaceTrackSort.LATEST, PageRequest.of(0, 10)).getContent())
                .extracting(PlaceTrackQueryResult::placeTrackId)
                .doesNotContain(blockedTrack.getId());

        // 곡 상세의 핀 목록
        assertThat(pinQueryRepository.findPinListByPlaceTrackIdAndSortType(viewerId, null, 10, null, blockedTrack.getId()).data())
                .isEmpty();

        // 홈 지도 마커(뷰포트)
        assertThat(clusterAndPinQueryRepository.findPinPreviewListByViewport(viewport(36.9, 126.9), viewport(37.1, 127.1), viewerId))
                .extracting(PinResponse.PinPreview::writerId)
                .doesNotContain(blocked.getId());

        // 핀 미리보기, 피드
        assertThat(pinQueryRepository.getPinPreview(blockedPin.getId(), viewerId)).isEmpty();
        assertThat(pinQueryRepository.findFeedListByMemberId(blocked.getId(), viewerId, null, 10, USER_LOCATION).data()).isEmpty();

        // 홈 최근 핀은 짝수 개만 반환하므로, 보이는 핀을 1개 더 추가해 총 2개(짝수)로 맞춘다.
        Member extraMember = saveMember("추가회원");
        Pin extraOtherPin = savePin(extraMember, savePlaceTrack("visibility-other-2"));
        entityManager.flush();
        entityManager.clear();

        assertThat(pinQueryRepository.getHomeRecentPinList(viewerId, null, 10, USER_LOCATION, false).data())
                .extracting(PinResponse.Feed::pinId)
                .contains(otherPin.getId(), extraOtherPin.getId())
                .doesNotContain(blockedPin.getId());

        // 프로필, 검색, 팔로워 목록(C의 팔로워 B)
        assertThat(memberQueryRepository.findVisibleActiveMember(blocked.getId(), viewerId)).isEmpty();
        assertThat(memberQueryRepository.searchActiveMembers(viewerId, "차단대상", null, 10).data())
                .extracting(MemberSearchRow::id)
                .doesNotContain(blocked.getId());
        assertThat(memberQueryRepository.findFollowersByMemberId(viewerId, other.getId(), null, 10).data())
                .extracting(MemberFollowRow::id)
                .doesNotContain(blocked.getId());

        // 알림 목록: 차단한 회원이 보낸 알림은 빠진다.
        assertThat(notificationQueryRepository.findNotifications(viewerId, null, 10).data())
                .extracting(row -> row.notification().getActor().getId())
                .contains(other.getId())
                .doesNotContain(blocked.getId());

        // 보이지 않는 핀에는 API를 직접 호출해도 좋아요를 누를 수 없다.
        assertThatThrownBy(() -> pinCommandService.createPinLike(viewer, blockedPin.getId()))
                .isInstanceOfSatisfying(PinException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(PinErrorCode.PIN_NOT_FOUND));
    }

    @Test
    void 차단은_당사자에게만_적용되고_다른_사용자와_비로그인에게는_그대로_보인다() {
        // 차단당한 B에게도 A는 보이지 않지만(양방향), 제3자 C에게는 B가 생성자로 그대로 보인다.
        PlacePinInfo forOther = pinQueryRepository.findPinInfosByPlaceIds(List.of(place.getId()), other.getId()).get(place.getId());
        assertThat(forOther.firstPinCreatorNickname()).isEqualTo("차단대상");
        assertThat(forOther.pinCount()).isEqualTo(2L);

        assertThat(memberQueryRepository.findVisibleActiveMember(viewer.getId(), blocked.getId())).isEmpty();

        // 비로그인 지도(viewer null)는 차단 조건 없이 신고 누적만 본다.
        assertThat(clusterAndPinQueryRepository.findPinPreviewListByViewport(viewport(36.9, 126.9), viewport(37.1, 127.1), null))
                .isNotEmpty();
    }

    @Test
    void 프로필_신고가_10회_누적된_회원의_핀은_모든_사용자에게_숨겨진다() {
        Member hiddenAuthor = entityManager.find(Member.class, other.getId());
        ReflectionTestUtils.setField(hiddenAuthor, "reportCount", 10);
        entityManager.flush();
        entityManager.clear();

        // 차단 관계가 없는 B 입장에서도 C의 핀은 보이지 않는다(작성자 신고 누적 10회).
        PlacePinInfo forBlocked = pinQueryRepository.findPinInfosByPlaceIds(List.of(place.getId()), blocked.getId()).get(place.getId());
        assertThat(forBlocked.pinCount()).isEqualTo(1L);
        assertThat(pinQueryRepository.getPinPreview(otherPin.getId(), blocked.getId())).isEmpty();
    }

    @Test
    void 프로필_신고가_10회_누적돼도_본인_피드에서는_자기_핀이_보인다() {
        Member hiddenAuthor = entityManager.find(Member.class, other.getId());
        ReflectionTestUtils.setField(hiddenAuthor, "reportCount", 10);
        entityManager.flush();
        entityManager.clear();

        assertThat(pinQueryRepository.findFeedListByMemberId(other.getId(), other.getId(), null, 10, USER_LOCATION).data())
                .extracting(PinResponse.Feed::pinId)
                .containsExactly(otherPin.getId());
    }

    @Test
    void 신고_누적으로_숨겨진_핀은_신고_API에서도_404다() {
        Pin hiddenPin = entityManager.find(Pin.class, otherPin.getId());
        ReflectionTestUtils.setField(hiddenPin, "reportCount", 10);
        entityManager.flush();
        entityManager.clear();

        Member reporter = entityManager.find(Member.class, blocked.getId()); // C와는 차단 관계가 없다
        assertThatThrownBy(() -> reportCommandService.reportPin(reporter, otherPin.getId(),
                new ReportRequest.Create(ReportCategory.ABUSE_OR_HATE_SPEECH, null)))
                .isInstanceOfSatisfying(PinException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(PinErrorCode.PIN_NOT_FOUND));
    }

    private Point viewport(double lat, double lng) {
        return GEOMETRY.createPoint(new Coordinate(lng, lat));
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

    private PlaceTrack savePlaceTrack(String providerTrackId) {
        Track track = Track.create("YOUTUBE", providerTrackId, "테스트 곡", "테스트 가수", null, null, null, null);
        PlaceTrack placeTrack = PlaceTrack.create(place, track);
        entityManager.persist(track);
        entityManager.persist(placeTrack);
        return placeTrack;
    }

    private Pin savePin(Member author, PlaceTrack placeTrack) {
        Pin pin = Pin.builder()
                .member(author)
                .place(place)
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
