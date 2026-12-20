package com.example.plimap.domain.place.repository.query;

import com.example.plimap.domain.place.dto.HotPlaceCandidate;
import com.example.plimap.domain.place.enums.HotPlaceSort;
import java.util.List;

public interface HotPlaceQueryRepository {

    List<HotPlaceCandidate> findRegion3(Long memberId, String code, double latitude,
                                        double longitude, HotPlaceSort sort);

    List<HotPlaceCandidate> findRegion2(Long memberId, String sido, String sigungu,
                                        double latitude, double longitude, HotPlaceSort sort);

    List<HotPlaceCandidate> findRegion1(Long memberId, String sido, double latitude,
                                        double longitude, HotPlaceSort sort);

    List<HotPlaceCandidate> findGlobal(Long memberId, double latitude, double longitude,
                                       HotPlaceSort sort);
}
