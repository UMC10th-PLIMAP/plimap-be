package com.example.plimap.domain.track.service.command.impl;

import com.example.plimap.domain.track.dto.response.PlaceTrackResponse;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.PlaceTrackLike;
import com.example.plimap.domain.track.entity.PlaceTrackLikeId;
import com.example.plimap.domain.track.exception.TrackErrorCode;
import com.example.plimap.domain.track.exception.TrackException;
import com.example.plimap.domain.track.repository.PlaceTrackLikeRepository;
import com.example.plimap.domain.track.repository.PlaceTrackRepository;
import com.example.plimap.domain.track.service.command.PlaceTrackCommandService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class PlaceTrackCommandServiceImpl implements PlaceTrackCommandService {

    private final PlaceTrackRepository placeTrackRepository;
    private final PlaceTrackLikeRepository placeTrackLikeRepository;

    @Override
    public PlaceTrackResponse.PlaceTrackLikeResult createPlaceTrackLike(
            Long memberId,
            Long placeTrackId
    ) {
        PlaceTrack placeTrack = getActivePlaceTrackForUpdate(placeTrackId);
        PlaceTrackLikeId likeId = new PlaceTrackLikeId(placeTrackId, memberId);

        if (placeTrackLikeRepository.existsById(likeId)) {
            return PlaceTrackResponse.PlaceTrackLikeResult.from(placeTrack, true);
        }

        placeTrackLikeRepository.save(PlaceTrackLike.create(placeTrack, memberId));
        placeTrack.increaseLikeCount();
        return PlaceTrackResponse.PlaceTrackLikeResult.from(placeTrack, true);
    }

    @Override
    public PlaceTrackResponse.PlaceTrackLikeResult deletePlaceTrackLike(
            Long memberId,
            Long placeTrackId
    ) {
        PlaceTrack placeTrack = getActivePlaceTrackForUpdate(placeTrackId);
        PlaceTrackLikeId likeId = new PlaceTrackLikeId(placeTrackId, memberId);
        PlaceTrackLike placeTrackLike = placeTrackLikeRepository.findById(likeId)
                .orElse(null);

        if (placeTrackLike == null) {
            return PlaceTrackResponse.PlaceTrackLikeResult.from(placeTrack, false);
        }

        placeTrackLikeRepository.delete(placeTrackLike);
        placeTrack.decreaseLikeCount();
        return PlaceTrackResponse.PlaceTrackLikeResult.from(placeTrack, false);
    }

    @Override
    public void hardDeleteLikesByMember(Long memberId) {
        List<PlaceTrackLike> likes = placeTrackLikeRepository.findAllByIdMemberId(memberId);
        // 일반 좋아요와 같은 곡 행 잠금을 먼저 잡아, 그 사이 커밋된 다른 회원의 좋아요 수를 덮어쓰지 않는다(ID 순 잠금으로 교착 방지).
        // 엔티티로 줄여야 같은 트랜잭션에 이미 로드된 곡과 값이 어긋나지 않는다(벌크 UPDATE는 영속 컨텍스트를 우회).
        placeTrackRepository.findAllByIdInAndDeletedAtIsNullOrderByIdAsc(
                likes.stream().map(like -> like.getId().getPlaceTrackId()).toList());
        likes.forEach(like -> like.getPlaceTrack().decreaseLikeCount());
        placeTrackLikeRepository.deleteByIdMemberId(memberId);
    }

    private PlaceTrack getActivePlaceTrackForUpdate(Long placeTrackId) {
        return placeTrackRepository.findActiveByIdForUpdate(placeTrackId)
                .orElseThrow(() -> new TrackException(
                        TrackErrorCode.PLACE_TRACK_NOT_FOUND
                ));
    }
}
