package com.example.plimap.domain.pin.service.command.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.pin.dto.PlaceAccessToken;
import com.example.plimap.domain.pin.dto.request.PinRequest;
import com.example.plimap.domain.pin.dto.response.PinResponse;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.entity.PinLike;
import com.example.plimap.domain.pin.entity.Tag;
import com.example.plimap.domain.pin.event.PinCreatedEvent;
import com.example.plimap.domain.pin.event.PinLikedEvent;
import com.example.plimap.domain.pin.exception.PinException;
import com.example.plimap.domain.pin.exception.PinLikeException;
import com.example.plimap.domain.pin.exception.TagErrorCode;
import com.example.plimap.domain.pin.exception.TagException;
import com.example.plimap.domain.pin.repository.PinLikeRepository;
import com.example.plimap.domain.pin.repository.PinRepository;
import com.example.plimap.domain.pin.repository.PinTagRepository;
import com.example.plimap.domain.pin.repository.PlaceAccessTokenRepository;
import com.example.plimap.domain.pin.repository.query.PinQueryRepository;
import com.example.plimap.domain.pin.service.query.TagQueryService;
import com.example.plimap.domain.pin.validator.PinLocationValidator;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.place.entity.PlaceSource;
import com.example.plimap.domain.place.service.query.PlaceQueryService;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.service.command.impl.TrackCommandServiceImpl;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import com.example.plimap.domain.pin.event.PinsDeletedEvent;
import com.example.plimap.domain.pin.dto.PinLocationRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.hibernate.exception.ConstraintViolationException;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatCode;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PinCommandServiceImplTest {

    @Mock
    private MemberInteractionLock memberInteractionLock;

    @Mock
    private com.example.plimap.domain.place.service.command.PlaceFirstPinCommandService firstPins;

    @InjectMocks
    private PinCommandServiceImpl pinCommandService;

    // 2026-12-01 15:30 UTC = 2026-12-02 00:30 KST. 등록일은 KST 기준이어야 한다.
    @Spy
    private Clock clock = Clock.fixed(Instant.parse("2026-12-01T15:30:00Z"), ZoneOffset.UTC);

    @Mock
    TagQueryService tagQueryService;

    private final PinLocationValidator pinLocationValidator2 = new PinLocationValidator();

    @Mock
    private TrackCommandServiceImpl trackCommandService;

    @Mock
    private PinRepository pinRepository;

    @Mock
    private PinTagRepository pinTagRepository;

    @Mock
    private PlaceQueryService placeQueryService;

    @Mock
    private PinLikeRepository pinLikeRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private ProfileImageStorage profileImageStorage;

    @Mock
    private PlaceAccessTokenRepository placeAccessTokenRepository;

    @Mock
    private PinQueryRepository pinQueryRepository;

    @Spy
    private PinLocationValidator pinLocationValidator = new PinLocationValidator();

    Member member, member2;
    Place place;
    Tag tag1, tag2, tag3, tag4, tag5;
    PlaceTrack placeTrack;
    Pin pin;
    PinLike pinLike;

    @BeforeEach
    void setup() {
        member = Member.builder()
                .name("이서윤")
                .nickname("이서")
                .introduction("안녕하세요")
                .profileImageObjectKey("members/12/b7c277d4-31d3-470b-8bb7-ec89c114016c.webp")
                .build();

        member2 = Member.builder()
                .name("홍길동")
                .nickname("동길")
                .introduction("안녕하세요")
                .profileImageObjectKey("members/12/b7c277d4-31d3-470b-8bb7-ec89c114016c.webp")
                .build();

        GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);

        Point point = geometryFactory.createPoint(
                new Coordinate(127.020001338463, 37.5265858245219)
        );
        place = Place.builder()
                .name("한강공원")
                .address("서울 강남구 압구정동 387")
                .source(PlaceSource.MAP_SELECTION)
                .location(point)
                .build();

        tag1 = Tag.builder()
                .name("몽환")
                .displayOrder((short) 3)
                .build();

        tag2 = Tag.builder()
                .name("설렘")
                .displayOrder((short) 4)
                .build();

        tag3 = Tag.builder()
                .name("청량")
                .displayOrder((short) 9)
                .build();

        tag4 = Tag.builder()
                .name("신남")
                .displayOrder((short) 5)
                .build();

        tag5 = Tag.builder()
                .name("힙함")
                .displayOrder((short) 10)
                .build();

        Track track = Track.create(
                null,
                null,
                null,
                null,
                null,
                "album",
                "url_test",
                null
        );

        placeTrack = PlaceTrack.create(place, track);

        pin = Pin.builder()
                .member(member)
                .place(place)
                .placeTrack(placeTrack)
                .introduction("before")
                .isFeedPublic(true)
                .build();

        pinLike = PinLike.builder()
                .member(member)
                .pin(pin)
                .build();
    }

    // createPin 테스트
    @Test
    void 핀_생성에_성공한다() {
        ReflectionTestUtils.setField(member, "id", 1L);

        PinRequest.Create request = new PinRequest.Create(
                37.5267894104045,
                127.021265055462,
                1L,
                1L,
                70000,
                "한강 야경을 보면서 듣기 좋은 분위기의 노래예요.",
                List.of("몽환", "설렘"),
                true
        );

        when(placeQueryService.getActivePlace(1L))
                .thenReturn(place);
        when(tagQueryService.getTagsByNames(anyList()))
                .thenReturn(new ArrayList<>(List.of(tag1, tag2)));
        when(trackCommandService.getOrCreatePlaceTrack(any(), any()))
                .thenReturn(placeTrack);

        PinResponse.Summary result = pinCommandService.createPin(member, request);

        assertThat(result.writerNickname())
                .isEqualTo(member.getNickname());
        ArgumentCaptor<Pin> pinCaptor = ArgumentCaptor.forClass(Pin.class);
        verify(pinRepository).saveAndFlush(pinCaptor.capture());
        assertThat(pinCaptor.getValue().getRegisteredOn()).isEqualTo(LocalDate.of(2026, 12, 2));
        verify(pinRepository).incrementDailyCount(LocalDate.of(2026, 12, 2));
        verify(pinTagRepository).saveAll(anyList());

        ArgumentCaptor<PinCreatedEvent> eventCaptor = ArgumentCaptor.forClass(PinCreatedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().authorId()).isEqualTo(1L);
    }

    @Test
    void 내부_계정과_관리자의_핀은_대시보드_일별_등록_수에_더하지_않는다() {
        // given
        ReflectionTestUtils.setField(member, "id", 1L);
        when(placeQueryService.getActivePlace(1L)).thenReturn(place);
        when(tagQueryService.getTagsByNames(anyList())).thenReturn(new ArrayList<>(List.of(tag1, tag2)));
        when(trackCommandService.getOrCreatePlaceTrack(any(), any())).thenReturn(placeTrack);

        // when: 내부 계정
        ReflectionTestUtils.setField(member, "internal", true);
        pinCommandService.createPin(member, createRequest());
        // when: 관리자
        ReflectionTestUtils.setField(member, "internal", false);
        ReflectionTestUtils.setField(member, "role", MemberRole.ADMIN);
        pinCommandService.createPin(member, createRequest());

        // then
        verify(pinRepository, never()).incrementDailyCount(any());
    }

    @Test
    void 오늘_KST_기준으로_이미_등록한_핀이_있으면_등록할_수_없다() {
        ReflectionTestUtils.setField(member, "id", 1L);
        PinRequest.Create request = new PinRequest.Create(
                37.5267894104045, 127.021265055462, 1L, 1L, 70000, "소개", List.of(), true);
        // 삭제된 핀도 포함해 조회한다(삭제해도 그날 횟수는 돌아오지 않음).
        when(pinRepository.existsByMember_IdAndRegisteredOn(1L, LocalDate.of(2026, 12, 2))).thenReturn(true);

        assertThatThrownBy(() -> pinCommandService.createPin(member, request))
                .isInstanceOf(PinException.class)
                .hasMessage("핀은 하루에 1번만 등록할 수 있습니다.");

        verify(placeQueryService, never()).getActivePlace(any());
        verify(pinRepository, never()).saveAndFlush(any());
    }

    @Test
    void 테스터는_원거리에서_같은_날_핀을_등록하고_KST_등록일을_보존한다() {
        // given
        Member tester = Member.create(MemberRole.TESTER);
        ReflectionTestUtils.setField(tester, "id", 1L);
        when(placeQueryService.getActivePlace(1L)).thenReturn(place);
        when(trackCommandService.getOrCreatePlaceTrack(any(), any())).thenReturn(placeTrack);
        PinRequest.Create request = new PinRequest.Create(35.0, 129.0, 1L, 1L, 0, "소개", List.of(), true);

        // when
        pinCommandService.createPin(tester, request);

        // then
        ArgumentCaptor<Pin> pinCaptor = ArgumentCaptor.forClass(Pin.class);
        verify(pinRepository).saveAndFlush(pinCaptor.capture());
        assertThat(pinCaptor.getValue().getRegisteredOn()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(pinCaptor.getValue().isDailyLimitApplies()).isFalse();
        verify(pinRepository, never()).existsByMember_IdAndRegisteredOn(anyLong(), any());
        verify(pinLocationValidator, never()).validateWithin500m(anyDouble(), anyDouble(), any());
        verify(pinRepository).existsByMemberAndPlaceAndDeletedAtIsNull(tester, place);
    }

    @Test
    void 동시_요청이_하루_제한_유니크에_걸리면_하루_제한_예외로_변환한다() {
        stubCreatePinUntilSave();
        when(pinRepository.saveAndFlush(any(Pin.class))).thenThrow(new DataIntegrityViolationException("dup",
                new ConstraintViolationException("dup", null, "uk_pin_member_registered_on")));

        assertThatThrownBy(() -> pinCommandService.createPin(member, createRequest()))
                .isInstanceOf(PinException.class)
                .hasMessage("핀은 하루에 1번만 등록할 수 있습니다.");
    }

    @Test
    void 다른_제약_위반은_그대로_던진다() {
        stubCreatePinUntilSave();
        DataIntegrityViolationException other = new DataIntegrityViolationException("dup",
                new ConstraintViolationException("dup", null, "uk_pin_member_place_active"));
        when(pinRepository.saveAndFlush(any(Pin.class))).thenThrow(other);

        assertThatThrownBy(() -> pinCommandService.createPin(member, createRequest())).isSameAs(other);
    }

    private void stubCreatePinUntilSave() {
        ReflectionTestUtils.setField(member, "id", 1L);
        when(placeQueryService.getActivePlace(1L)).thenReturn(place);
        when(trackCommandService.getOrCreatePlaceTrack(any(), any())).thenReturn(placeTrack);
    }

    private PinRequest.Create createRequest() {
        return new PinRequest.Create(37.5267894104045, 127.021265055462, 1L, 1L, 70000, "소개", List.of(), true);
    }

    @Test
    void 장소와_현위치가_500m_이내면_예외가_발생하지_않는다() {
        // 압구정 한강공원 <-> 신사공원
        assertThatCode(() ->
                pinLocationValidator2.validateWithin500m(
                        37.5267894104045,
                        127.021265055462,
                        place
                )
        ).doesNotThrowAnyException();
    }

    @Test
    void 장소와_현위치_거리가_500m_이상이면_예외가_발생한다() {
        // 압구정 한강공원 <-> 서울여자대학교
        assertThatThrownBy(() -> {
            pinLocationValidator2.validateWithin500m(37.626144976334544, 127.09302024107471, place);})
                .isInstanceOf(PinException.class)
                .hasMessageContaining("사용자가 장소 반경이 500m 이상에 있어 PIN을 등록할 수 없습니다.");
    }

    @Test
    void 존재하지_않는_태그면_예외가_발생한다() {
        ReflectionTestUtils.setField(member, "id", 1L);
        PinRequest.Create request = PinRequest.Create.builder()
                .userLatitude(37.5267894104045)
                .userLongitude(127.021265055462)
                .placeId(1L)
                .itunesTrackId(1L)
                .clipStartMs(70000)
                .introduction("한강 야경을 보면서 듣기 좋은 분위기의 노래예요.")
                .tags(List.of("몽환", "청량", "설렘", "신남"))
                .feedOpen(true)
                .build();

        when(placeQueryService.getActivePlace(1L))
                .thenReturn(place);
        when(tagQueryService.getTagsByNames(anyList()))
                .thenThrow(new TagException(TagErrorCode.TAG_NOT_FOUND));
        when(trackCommandService.getOrCreatePlaceTrack(any(), any()))
                .thenReturn(placeTrack);

        assertThatThrownBy(() -> pinCommandService.createPin(member, request))
                .isInstanceOf(TagException.class)
                .hasMessageContaining("태그를 찾을 수 없습니다.");
    }

    @Test
    void 태그가_5개_이상이면_예외가_발생한다() {
        ReflectionTestUtils.setField(member, "id", 1L);
        PinRequest.Create request = PinRequest.Create.builder()
                .userLatitude(37.5267894104045)
                .userLongitude(127.021265055462)
                .placeId(1L)
                .itunesTrackId(1L)
                .clipStartMs(70000)
                .introduction("한강 야경을 보면서 듣기 좋은 분위기의 노래예요.")
                .tags(List.of("몽환", "청량", "설렘", "신남", "힙함"))
                .feedOpen(true)
                .build();

        when(placeQueryService.getActivePlace(1L))
                .thenReturn(place);

        assertThatThrownBy(() -> pinCommandService.createPin(member, request))
                .isInstanceOf(TagException.class)
                .hasMessageContaining("태그는 최대 4개만 등록 가능합니다.");
    }

    // updatePin 테스트
    @Test
    void 핀_수정에_성공한다() {
        Pin pin = Pin.builder()
                .member(member)
                .place(place)
                .placeTrack(placeTrack)
                .introduction("before")
                .isFeedPublic(true)
                .build();

        ReflectionTestUtils.setField(member, "id", 1L);
        ReflectionTestUtils.setField(pin, "id", 1L);

        when(pinRepository.findByIdAndDeletedAtIsNull(1L))
                .thenReturn(Optional.of(pin));

        when(tagQueryService.getTagsByNames(anyList()))
                .thenReturn(new ArrayList<>(List.of(tag2, tag3)));

        PinRequest.Update request = PinRequest.Update.builder()
                .introduction("i am all you need")
                .tags(List.of("청량", "설렘"))
                .feedOpen(false)
                .build();

        PinResponse.UpdatedPin response = pinCommandService.updatePin(member, request, 1L);

        assertThat(response.introduction()).isEqualTo(request.introduction());
        assertThat(response.tags())
                .containsExactly("설렘", "청량");
        assertThat(response.feedOpen()).isEqualTo(request.feedOpen());
    }

    // deletePin 테스트
    @Test
    void 핀_삭제에_성공한다() {
        ReflectionTestUtils.setField(member, "id", 1L);
        ReflectionTestUtils.setField(pin, "id", 1L);

        when(pinRepository.findByIdAndDeletedAtIsNullForUpdate(1L))
                .thenReturn(Optional.of(pin));

        ReflectionTestUtils.setField(placeTrack, "id", 10L);

        pinCommandService.deletePin(member, 1L);

        assertThat(pin.getDeletedAt()).isNotNull();
        // 신고·알림 정리 이벤트 → 곡 0건 정리. 장소는 남긴다.
        InOrder order = inOrder(eventPublisher, trackCommandService);
        order.verify(eventPublisher).publishEvent(new PinsDeletedEvent(List.of(1L)));
        order.verify(trackCommandService).deletePlaceTracksWithoutPins(Set.of(10L));
    }

    @Test
    void 작성자가_아닐시_핀_삭제에_실패한다() {
        ReflectionTestUtils.setField(member, "id", 1L);
        ReflectionTestUtils.setField(member2, "id", 2L);
        ReflectionTestUtils.setField(pin, "id", 1L);

        when(pinRepository.findByIdAndDeletedAtIsNullForUpdate(1L))
                .thenReturn(Optional.of(pin));

        assertThatThrownBy(() -> pinCommandService.deletePin(member2, 1L))
                .isInstanceOf(PinException.class)
                .hasMessage("해당 PIN에 수정/삭제 권한이 없습니다.");

    }

    // 관리자 벌점 처리 테스트
    @Test
    void 관리자가_벌점을_부여하면_핀이_삭제되고_신고누적이_초기화된다() {
        ReflectionTestUtils.setField(pin, "id", 1L);
        ReflectionTestUtils.setField(pin, "reportCount", 5);

        when(pinRepository.findByIdAndDeletedAtIsNullForUpdate(1L))
                .thenReturn(Optional.of(pin));

        ReflectionTestUtils.setField(placeTrack, "id", 10L);

        pinCommandService.penalizePin(1L);

        assertThat(pin.getDeletedAt()).isNotNull();
        assertThat(pin.getReportCount()).isEqualTo(0);
        // 벌점 삭제도 직접 삭제와 같은 정리 흐름을 탄다.
        verify(eventPublisher).publishEvent(new PinsDeletedEvent(List.of(1L)));
        verify(trackCommandService).deletePlaceTracksWithoutPins(Set.of(10L));
    }

    @Test
    void 관리자가_벌점을_부여하지_않으면_신고누적만_초기화된다() {
        ReflectionTestUtils.setField(pin, "id", 1L);
        ReflectionTestUtils.setField(pin, "reportCount", 5);

        when(pinRepository.findByIdAndDeletedAtIsNull(1L))
                .thenReturn(Optional.of(pin));

        pinCommandService.resetPinReportCount(1L);

        assertThat(pin.getDeletedAt()).isNull();
        assertThat(pin.getReportCount()).isEqualTo(0);
    }

    @Test
    void 회원의_핀을_전부_하드삭제한다() {
        when(pinRepository.findLocationsByMemberId(1L)).thenReturn(List.of(
                new PinLocationRow(100L, 10L),
                new PinLocationRow(101L, 11L)));

        pinCommandService.hardDeleteAllByMember(1L);

        // 신고·알림(RESTRICT)을 먼저 정리한 뒤 핀을 하드 삭제하고, 곡 0건 정리를 한다. 장소는 남긴다.
        InOrder order = inOrder(eventPublisher, pinRepository, trackCommandService);
        order.verify(eventPublisher).publishEvent(new PinsDeletedEvent(List.of(100L, 101L)));
        order.verify(pinRepository).deleteByMemberId(1L);
        order.verify(trackCommandService).deletePlaceTracksWithoutPins(Set.of(10L, 11L));
    }

    @Test
    void 핀의_신고누적을_감소시킨다() {
        pinCommandService.decreaseReportCount(1L);

        verify(pinRepository).decreaseReportCount(1L);
    }

    @Test
    void 핀의_좋아요_수를_감소시킨다() {
        pinCommandService.decreaseLikeCount(1L);

        verify(pinRepository).decreaseLikeCount(1L);
    }

    @Test
    void 회원이_누른_핀_좋아요를_전부_하드삭제한다() {
        pinCommandService.hardDeleteLikesByMember(1L);

        verify(pinLikeRepository).deleteByMemberId(1L);
    }

    // createPinLike 테스트
    @Test
    void 핀_좋아요_등록시_좋아요_개수가_증가한다() {
        // given
        ReflectionTestUtils.setField(member, "id", 1L);
        ReflectionTestUtils.setField(pin, "id", 1L);

        when(pinQueryRepository.getPinPreview(1L, 1L))
                .thenReturn(Optional.of(pin));
        when(pinRepository.findByIdAndDeletedAtIsNullForUpdate(1L)).thenReturn(Optional.of(pin));
        when(pinLikeRepository.insertIfAbsent(eq(1L), eq(1L), any()))
                .thenReturn(1);

        // when
        pinCommandService.createPinLike(member, pin.getId());

        // then
        verify(pinLikeRepository).insertIfAbsent(eq(pin.getId()), eq(member.getId()), any());
        verify(pinRepository).increaseLikeCount(1L);

        ArgumentCaptor<PinLikedEvent> eventCaptor = ArgumentCaptor.forClass(PinLikedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().pinId()).isEqualTo(1L);
        assertThat(eventCaptor.getValue().pinOwnerId()).isEqualTo(pin.getMember().getId());
        assertThat(eventCaptor.getValue().likerId()).isEqualTo(member.getId());
    }

    @Test
    void 한사람이_같은_핀_좋아요를_여러번_요청해도_예외가_발생하지_않는다() {
        // given
        ReflectionTestUtils.setField(member, "id", 1L);
        ReflectionTestUtils.setField(pin, "id", 1L);
        ReflectionTestUtils.setField(pin, "likeCount", 10);

        when(pinQueryRepository.getPinPreview(1L, 1L))
                .thenReturn(Optional.of(pin));

        when(pinRepository.findByIdAndDeletedAtIsNullForUpdate(1L)).thenReturn(Optional.of(pin));
        when(pinLikeRepository.insertIfAbsent(eq(1L), eq(1L), any()))
                .thenReturn(0);

        when(pinRepository.findLikeCountById(1L))
                .thenReturn(10);

        // when
        PinResponse.LikeCount response =
                pinCommandService.createPinLike(member, 1L);

        // then
        assertThat(response.likedByMe()).isTrue();
        assertThat(response.likeCount()).isEqualTo(10);

        verify(pinLikeRepository).insertIfAbsent(eq(1L), eq(1L), any());
        verify(pinRepository, never()).increaseLikeCount(1L);
        verify(eventPublisher, never()).publishEvent(any(PinLikedEvent.class));
    }

    // deletePinLike 테스트
    @Test
    void 핀_좋아요_삭제시_좋아요_개수가_감소한다() {
        // given
        ReflectionTestUtils.setField(member, "id", 1L);
        ReflectionTestUtils.setField(pin, "id", 1L);

        when(pinRepository.findByIdAndDeletedAtIsNull(1L))
                .thenReturn(Optional.of(pin));

        when(pinRepository.findByIdAndDeletedAtIsNullForUpdate(1L)).thenReturn(Optional.of(pin));
        when(pinLikeRepository.deleteByPinIdAndMemberId(1L, 1L))
                .thenReturn(1);

        // when
        pinCommandService.deletePinLike(member, pin.getId());

        // then
        verify(pinLikeRepository).deleteByPinIdAndMemberId(member.getId(), pin.getId());
        verify(pinRepository).decreaseLikeCount(1L);
    }

    @Test
    void 친구_피드_접근_권한_토큰을_생성한다() {
        // given
        when(pinQueryRepository.existsPinByMemberFollowAndPlace(member.getId(), place.getId()))
                .thenReturn(true);

        // when
        PinResponse.PlaceAccessToken response =
                pinCommandService.createPlaceAccessToken(member.getId(), place.getId());

        // then
        verify(placeAccessTokenRepository).save(
                any(PlaceAccessToken.class),
                anyString()
        );

        assertThat(response.placeAccessToken()).isNotBlank();
        assertThat(response.placeId()).isEqualTo(place.getId());
    }
}
