package com.example.plimap.domain.place.service.query.impl;

import com.example.plimap.domain.place.dto.PlaceAdministrativeRegion;
import com.example.plimap.domain.place.dto.response.HotPlaceResponse;
import com.example.plimap.domain.place.enums.HotPlaceSort;
import com.example.plimap.domain.place.service.query.PlaceLocationMetadataService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HotPlaceQueryService {

    private final PlaceLocationMetadataService placeLocationMetadataService;
    private final HotPlaceSnapshotQueryService snapshotQueryService;

    public HotPlaceResponse.ListResult getHotPlaces(Long memberId, HotPlaceSort sort,
                                                    double latitude, double longitude) {
        PlaceAdministrativeRegion region =
                placeLocationMetadataService.getAdministrativeRegion(latitude, longitude);
        return snapshotQueryService.getHotPlaces(memberId, sort, latitude, longitude, region);
    }
}
