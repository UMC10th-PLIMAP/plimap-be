package com.example.plimap.domain.place.service.query.impl;

import com.example.plimap.domain.pin.dto.RepresentativePinInfo;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.place.dto.HotPlaceCandidate;
import com.example.plimap.domain.place.dto.PlaceAdministrativeRegion;
import com.example.plimap.domain.place.dto.response.HotPlaceResponse;
import com.example.plimap.domain.place.enums.HotPlaceSort;
import com.example.plimap.domain.place.enums.PopularPlaceScopeLevel;
import com.example.plimap.domain.place.repository.query.HotPlaceQueryRepository;
import com.example.plimap.domain.place.service.query.PlaceLocationMetadataService;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
// 지역 후보 집계와 대표 PIN 조회가 같은 DB 스냅샷을 보도록 한다.
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class HotPlaceQueryService {

    private static final int THRESHOLD = 12;

    private final HotPlaceQueryRepository hotPlaceQueryRepository;
    private final PlaceLocationMetadataService placeLocationMetadataService;
    private final PinQueryService pinQueryService;

    public HotPlaceResponse.ListResult getHotPlaces(Long memberId, HotPlaceSort sort,
                                                    double latitude, double longitude) {
        PlaceAdministrativeRegion region =
                placeLocationMetadataService.getAdministrativeRegion(latitude, longitude);
        Selection selection = select(memberId, region, latitude, longitude, sort);
        List<HotPlaceCandidate> candidates = selection.candidates();
        if (candidates.isEmpty()) {
            return new HotPlaceResponse.ListResult(selection.level(), selection.name(), List.of());
        }
        Map<Long, RepresentativePinInfo> representativePins =
                pinQueryService.findRepresentativePinsByPlaceIds(
                        candidates.stream().map(HotPlaceCandidate::placeId).toList(), memberId);
        List<HotPlaceResponse.Item> places = candidates.stream()
                .map(candidate -> {
                    RepresentativePinInfo pin = representativePins.get(candidate.placeId());
                    return new HotPlaceResponse.Item(
                            candidate.placeId(), candidate.placeName(),
                            pin == null ? null : pin.coverImageUrl(),
                            pin == null ? null : pin.comment(),
                            candidate.activePinCount(), formatDistance(candidate.distanceMeters()),
                            candidate.latestPinAt());
                })
                .toList();
        return new HotPlaceResponse.ListResult(selection.level(), selection.name(), places);
    }

    private Selection select(Long memberId, PlaceAdministrativeRegion region,
                             double latitude, double longitude, HotPlaceSort sort) {
        if (region.code() != null && region.eupMyeonDong() != null) {
            List<HotPlaceCandidate> candidates = hotPlaceQueryRepository.findRegion3(
                    memberId, region.code(), latitude, longitude, sort);
            if (candidates.size() >= THRESHOLD) {
                return new Selection(PopularPlaceScopeLevel.REGION3,
                        region.eupMyeonDong(), candidates);
            }
        }
        if (region.sido() != null && region.sigungu() != null) {
            List<HotPlaceCandidate> candidates = hotPlaceQueryRepository.findRegion2(
                    memberId, region.sido(), region.sigungu(), latitude, longitude, sort);
            if (candidates.size() >= THRESHOLD) {
                return new Selection(PopularPlaceScopeLevel.REGION2,
                        region.sigungu(), candidates);
            }
        }
        if (region.sido() != null) {
            List<HotPlaceCandidate> candidates = hotPlaceQueryRepository.findRegion1(
                    memberId, region.sido(), latitude, longitude, sort);
            if (candidates.size() >= THRESHOLD) {
                return new Selection(PopularPlaceScopeLevel.REGION1,
                        region.sido(), candidates);
            }
        }
        return new Selection(PopularPlaceScopeLevel.GLOBAL, "전국",
                hotPlaceQueryRepository.findGlobal(memberId, latitude, longitude, sort));
    }

    private String formatDistance(double meters) {
        if (meters < 1000) {
            return Math.round(meters) + "m";
        }
        return String.format(Locale.ROOT, "%.1fkm", meters / 1000);
    }

    private record Selection(PopularPlaceScopeLevel level, String name,
                             List<HotPlaceCandidate> candidates) {
    }
}
