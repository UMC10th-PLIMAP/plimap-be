package com.example.plimap.domain.pin.service.command.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.pin.converter.PinConverter;
import com.example.plimap.domain.pin.dto.PinLocationRow;
import com.example.plimap.domain.pin.dto.PlaceAccessToken;
import com.example.plimap.domain.pin.dto.request.PinRequest;
import com.example.plimap.domain.pin.dto.response.PinResponse;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.entity.PinTag;
import com.example.plimap.domain.pin.entity.Tag;
import com.example.plimap.domain.pin.event.PinCreatedEvent;
import com.example.plimap.domain.pin.event.PinLikedEvent;
import com.example.plimap.domain.pin.event.PinReportsResolvedEvent;
import com.example.plimap.domain.pin.event.PinLikeCancelledEvent;
import com.example.plimap.domain.pin.event.PinHiddenByReportsEvent;
import com.example.plimap.domain.pin.event.PinsDeletedEvent;
import com.example.plimap.domain.pin.exception.*;
import com.example.plimap.domain.pin.repository.PinLikeRepository;
import com.example.plimap.domain.pin.repository.PinRepository;
import com.example.plimap.domain.pin.repository.PinTagRepository;
import com.example.plimap.domain.pin.repository.PlaceAccessTokenRepository;
import com.example.plimap.domain.pin.repository.query.PinQueryRepository;
import com.example.plimap.domain.pin.service.command.PinCommandService;
import com.example.plimap.domain.pin.util.PinRegistrationDay;
import com.example.plimap.domain.pin.service.query.TagQueryService;
import com.example.plimap.domain.pin.validator.PinLocationValidator;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.place.service.command.PlaceFirstPinCommandService;
import com.example.plimap.domain.place.service.query.PlaceQueryService;
import com.example.plimap.domain.track.dto.request.TrackCommand;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.service.command.TrackCommandService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import com.example.plimap.global.visibility.Visibility;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class PinCommandServiceImpl implements PinCommandService {

    private static final String DAILY_LIMIT_CONSTRAINT = "uk_pin_member_registered_on";

    private final PlaceQueryService placeQueryService;
    private final TrackCommandService trackCommandService;
    private final PinRepository pinRepository;
    private final PinTagRepository pinTagRepository;
    private final PinLocationValidator pinLocationValidator;
    private final TagQueryService tagQueryService;
    private final PinLikeRepository pinLikeRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ProfileImageStorage profileImageStorage;
    private final PlaceAccessTokenRepository placeAccessTokenRepository;
    private final PinQueryRepository pinQueryRepository;
    private final Clock clock;
    private final MemberInteractionLock memberInteractionLock;
    private final PlaceFirstPinCommandService firstPins;

    @Override
    public PinResponse.Summary createPin(Member currentMember, PinRequest.Create request) {

        // 일반 등록의 동시 요청은 uk_pin_member_registered_on이 최종으로 막는다.
        boolean tester = currentMember.isTester();
        LocalDate today = PinRegistrationDay.today(clock);
        if (!tester && pinRepository.existsByMember_IdAndRegisteredOn(currentMember.getId(), today)) {
            throw new PinException(PinErrorCode.PIN_DAILY_LIMIT_EXCEEDED);
        }

        // 장소 조회
        Place place = placeQueryService.getActivePlace(request.placeId());

        // 현위치와 장소 사이 거리가 500m 이하인지 검증
        if (!tester) {
            pinLocationValidator.validateWithin500m(request.userLatitude(), request.userLongitude(), place);
        }

        // 노래 등록/조회
        memberInteractionLock.lock(List.of(currentMember.getId()));
        PlaceTrack placeTrack = trackCommandService.getOrCreatePlaceTrack(place, TrackCommand.Create.builder().itunesTrackId(request.itunesTrackId()).build());

        // 핀 등록
        firstPins.lockForRegistration(place.getId());
        Pin pin = Pin.create(currentMember, place, placeTrack, request, today);
        validatePinExistsByMemberAndPlace(currentMember, place);
        try {
            pinRepository.saveAndFlush(pin);
        } catch (DataIntegrityViolationException e) {
            if (isDailyLimitViolation(e)) {
                throw new PinException(PinErrorCode.PIN_DAILY_LIMIT_EXCEEDED, e);
            }
            throw e;
        }
        firstPins.register(place.getId(), pin.getId());
        // 대시보드 일별 등록 수(ADM-01). 내부 계정·관리자의 핀은 통계에서 뺀다.
        if (!currentMember.isInternal() && currentMember.getRole() != MemberRole.ADMIN) {
            pinRepository.incrementDailyCount(today);
        }

        // 핀 태그 등록
        List<PinTag> pinTags = toPinTags(request.tags(), pin);

        pinTagRepository.saveAll(pinTags);

        eventPublisher.publishEvent(new PinCreatedEvent(pin.getId(), currentMember.getId()));

        String profileImageUrl = profileImageStorage.getPublicUrlOrNull(currentMember.getProfileImageObjectKey());

        return PinConverter.toSummary(currentMember, pin, place.getId(), profileImageUrl);
    }

    private List<PinTag> toPinTags(List<String> stringTags, Pin pin) {
        if (stringTags.size() > 4) {
            throw new TagException(TagErrorCode.TAG_SIZE_OVER_RANGE);
        }
        List<Tag> tags = tagQueryService.getTagsByNames(stringTags);
        tags.sort(Comparator.comparing(Tag::getDisplayOrder));

        List<PinTag> pinTags = new ArrayList<>();

        for (int i = 0; i < tags.size(); i++) {
            PinTag pinTag = PinTag.create(pin, tags.get(i), (short) (i));
            pinTags.add(pinTag);
        }
        return pinTags;
    }

    private static boolean isDailyLimitViolation(DataIntegrityViolationException e) {
        return e.getCause() instanceof ConstraintViolationException violation
                && DAILY_LIMIT_CONSTRAINT.equals(violation.getConstraintName());
    }

    private void validatePinExistsByMemberAndPlace(Member member, Place place) {
        if (pinRepository.existsByMemberAndPlaceAndDeletedAtIsNull(member, place)) {
            throw new PinException(PinErrorCode.MEMBER_PIN_ALREADY_EXISTS);
        }
    }

    @Override
    public PinResponse.UpdatedPin updatePin(Member currentMember, PinRequest.Update request, Long pinId) {
        Pin pin = getPin(pinId);
        validateMemberAuthorization(currentMember.getId(), pin.getMember().getId());

        if (request.introduction() == null && request.tags() == null && request.feedOpen() == null) {
            throw new PinException(PinErrorCode.PIN_NOT_CHANGED);
        }

        if (request.introduction() != null) {
            pin.updateIntroduction(request.introduction());
        }

        if (request.tags() != null) {
            List<PinTag> pinTags = toPinTags(request.tags(), pin);
            pin.getPinTagList().clear();
            pinRepository.flush();
            pin.getPinTagList().addAll(pinTags);
        }

        if (request.feedOpen() != null) {
            pin.updateFeedOpen(request.feedOpen());
        }
        return PinConverter.toUpdatedPin(pin);
    }

    @Override
    public void deletePin(Member currentMember, Long pinId) {
        // 탈퇴·제재와 동일하게 소유자 회원을 먼저 잠근 뒤 핀의 현재 상태를 확인한다.
        memberInteractionLock.lock(List.of(currentMember.getId()));
        Pin pin = pinRepository.findByIdAndDeletedAtIsNullForUpdate(pinId)
                .orElseThrow(() -> new PinException(PinErrorCode.PIN_NOT_FOUND));
        validateMemberAuthorization(currentMember.getId(), pin.getMember().getId());
        pin.delete();
        pinRepository.flush();
        eventPublisher.publishEvent(new PinsDeletedEvent(List.of(pin.getId())));
        deleteEmptyPlaceTracks(List.of(locationOf(pin)));
        firstPins.disableDeleted(List.of(pinId));
    }

    @Override
    public PinResponse.LikeCount createPinLike(Member currentMember, Long pinId) {
        // 뷰어에게 보이지 않는 핀(차단·신고 누적 숨김)은 좋아요도 누를 수 없다(정책 1-4).
        Pin pin = pinQueryRepository.getPinPreview(pinId, currentMember.getId())
                .orElseThrow(() -> new PinException(PinErrorCode.PIN_NOT_FOUND));
        lockLikeInteraction(pin, currentMember.getId());
        // 잠금을 기다리는 동안 차단되거나 숨김 처리되었는지 다시 확인한다.
        pinQueryRepository.getPinPreview(pinId, currentMember.getId())
                .orElseThrow(() -> new PinException(PinErrorCode.PIN_NOT_FOUND));
        PinLikedEvent event = new PinLikedEvent(pinId, pin.getMember().getId(), currentMember.getId());
        int inserted = pinLikeRepository.insertIfAbsent(pinId, currentMember.getId(), event.eventId());

        if (inserted == 1) {
            pinRepository.increaseLikeCount(pinId);

            eventPublisher.publishEvent(event);
        }

        Integer likeCount = pinRepository.findLikeCountById(pinId);

        return PinConverter.toLikeCount(likeCount, true);
    }

    @Override
    public PinResponse.LikeCount deletePinLike(Member currentMember, Long pinId) {
        Pin pin = getPin(pinId);
        lockLikeInteraction(pin, currentMember.getId());
        int deleted = pinLikeRepository.deleteByPinIdAndMemberId(
                pinId,
                currentMember.getId()
        );

        if (deleted == 1) {
            pinRepository.decreaseLikeCount(pinId);
            eventPublisher.publishEvent(new PinLikeCancelledEvent(pinId, pin.getMember().getId(), currentMember.getId()));
        }

        Integer likeCount = pinRepository.findLikeCountById(pinId);

        return PinConverter.toLikeCount(likeCount, false);
    }

    private void lockLikeInteraction(Pin pin, Long actorId) {
        memberInteractionLock.lock(List.of(actorId, pin.getMember().getId()));
        pinRepository.findByIdAndDeletedAtIsNullForUpdate(pin.getId())
                .orElseThrow(() -> new PinException(PinErrorCode.PIN_NOT_FOUND));
    }

    @Override
    public void increaseReportCount(Long pinId) {
        pinRepository.increaseReportCount(pinId);
        if (Integer.valueOf(Visibility.REPORT_HIDE_THRESHOLD).equals(pinRepository.findReportCountById(pinId))) {
            eventPublisher.publishEvent(new PinHiddenByReportsEvent(pinId));
        }
    }

    @Override
    public void decreaseReportCount(Long pinId) {
        pinRepository.decreaseReportCount(pinId);
    }

    @Override
    public void decreaseLikeCount(Long pinId) {
        pinRepository.decreaseLikeCount(pinId);
    }

    @Override
    public void penalizePin(Long pinId) {
        Pin pin = pinRepository.findByIdAndDeletedAtIsNullForUpdate(pinId)
                .orElseThrow(() -> new PinException(PinErrorCode.PIN_NOT_FOUND));
        eventPublisher.publishEvent(new PinReportsResolvedEvent(pinId));
        // 벌점 삭제도 직접 삭제와 같은 흐름이다(정책 1-6): 신고·알림 정리 → 핀 삭제 → 곡 0건 정리
        eventPublisher.publishEvent(new PinsDeletedEvent(List.of(pin.getId())));
        pin.penalize();
        deleteEmptyPlaceTracks(List.of(locationOf(pin)));
        firstPins.disableDeleted(List.of(pinId));
    }

    @Override
    public void resetPinReportCount(Long pinId) {
        Pin pin = getPin(pinId);
        pin.resetReportCount();
    }

    @Override
    public void hardDeleteAllByMember(Long memberId) {
        List<PinLocationRow> locations = pinRepository.findLocationsByMemberId(memberId);
        // 신고·알림은 pin을 ON DELETE RESTRICT로 참조하므로 하드 삭제 전에 정리한다.
        eventPublisher.publishEvent(new PinsDeletedEvent(locations.stream().map(PinLocationRow::pinId).toList()));
        pinRepository.deleteByMemberId(memberId);
        deleteEmptyPlaceTracks(locations);
        firstPins.disableDeleted(locations.stream().map(PinLocationRow::pinId).toList());
    }

    // 핀 삭제 후 남은 핀이 0건인 곡을 장소에서 삭제한다(정책 2-5).
    // 장소는 남긴다(정책 2-5): 북마크·검색 기록이 참조하고, 지도 마커는 보이는 핀 기준이라 이미 사라진다.
    private void deleteEmptyPlaceTracks(List<PinLocationRow> locations) {
        trackCommandService.deletePlaceTracksWithoutPins(
                locations.stream().map(PinLocationRow::placeTrackId).collect(Collectors.toSet()));
    }

    private static PinLocationRow locationOf(Pin pin) {
        return new PinLocationRow(pin.getId(), pin.getPlaceTrack().getId());
    }

    @Override
    public void hardDeleteLikesByMember(Long memberId) {
        pinLikeRepository.deleteByMemberId(memberId);
    }

    @Override
    public void deleteMutualLikes(Long memberId, Long otherMemberId) {
        pinLikeRepository.deleteMutualLikesAndDecreaseCount(memberId, otherMemberId);
    }

    @Override
    public PinResponse.PlaceAccessToken createPlaceAccessToken(Long memberId, Long placeId) {
        if (!pinQueryRepository.existsPinByMemberFollowAndPlace(memberId, placeId)) {
            throw new PinException(PinErrorCode.FRIEND_PIN_ACCESS_DENIED);
        }

        String token = UUID.randomUUID().toString();

        PlaceAccessToken accessToken = PlaceAccessToken.builder()
                .memberId(memberId)
                .placeId(placeId)
                .build();

        placeAccessTokenRepository.save(accessToken, token);
        return PinConverter.toPlaceAccessToken(placeId, token);
    }

    private Pin getPin(Long id) {
        return pinRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new PinException(PinErrorCode.PIN_NOT_FOUND));
    }

    private void validateMemberAuthorization(Long memberId, Long writerId) {
        if (!memberId.equals(writerId)) {
            throw new PinException(PinErrorCode.INVALID_PIN_OWNER);
        }
    }
}
