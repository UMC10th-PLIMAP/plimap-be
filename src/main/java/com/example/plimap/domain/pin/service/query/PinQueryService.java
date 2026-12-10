package com.example.plimap.domain.pin.service.query;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.pin.dto.Pagination;
import com.example.plimap.domain.pin.dto.PlaceAccessToken;
import com.example.plimap.domain.pin.dto.PlacePinInfo;
import com.example.plimap.domain.pin.dto.ReportedPinInfo;
import com.example.plimap.domain.pin.dto.RepresentativePinInfo;
import com.example.plimap.domain.track.dto.AlbumImage;
import com.example.plimap.domain.pin.dto.request.PinRequest;
import com.example.plimap.domain.pin.dto.response.PinResponse;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import com.example.plimap.domain.pin.enums.PinSortType;
import com.example.plimap.domain.place.entity.Place;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface PinQueryService {

    Pin getActivePin(Long pinId);

    // 뷰어에게 보이는 핀(차단·신고 누적 숨김 제외). 없으면 PIN_NOT_FOUND.
    Pin getVisiblePin(Long pinId, Long viewerId);

    PinResponse.PinAvailability validatePinAvailability(Member member, PinRequest.PinAvailability request);

    Map<Long, PlacePinInfo> findPinInfosByPlaceIds(List<Long> placeIds, Long viewerId);

    Pagination<PinResponse.Feed> findFeedListByMemberId(Long memberId, Long viewerId, String cursor, Integer pageSize, PinRequest.UserLocation request);

    Pagination<PinResponse.MyPin> findMyPinList(Long memberId, String cursor, Integer pageSize);

    Boolean validatePlacePinAccessByMember(Member member, Place place);

    Pagination<PinResponse.PinDetail> findPinListByPlaceTrackIdAndSortType(Member member, String cursor, Integer pageSize, PinSortType pinSortType,
                                                                           Long placeTrackId, PinRequest.UserLocation request, String token);

    PinResponse.PinPreview getPinPreview(Long pinId, Long viewerId);

    boolean existsActivePinByPlaceIdAndMemberId(Long placeId, Long memberId);

    Optional<Long> findActivePlaceTrackIdByPlaceIdAndMemberId(Long placeId, Long memberId);

    PinResponse.ClusterAndPin getClusterPinList(PinRequest.Viewport request, Long memberId);

    Pagination<PinResponse.FriendPin> getFriendRecentPinList(Long memberId, String cursor, Integer pageSize);

    Map<Long, AlbumImage> findRepresentativePlaceTracksByPlaceIds(
            List<Long> placeIds, Long viewerId
    );

    Map<Long, RepresentativePinInfo> findRepresentativePinsByPlaceIds(
            List<Long> placeIds, Long viewerId
    );

    List<Long> findAllPinIdsByMemberId(Long memberId);

    List<Long> findPinIdsLikedByMember(Long memberId);

    long countPinsByMemberId(Long memberId);

    // 오늘(KST) 핀을 등록했는지. 삭제된 핀도 포함한다(정책 2-4).
    boolean hasRegisteredPinToday(Long memberId);

    Page<ReportedPinInfo> findReportedPins(PinReportFilter filter, Pageable pageable);

    boolean hasValidFeedToken(String token, Long memberId, Long placeId);

    Pagination<PinResponse.Feed> getHomeRecentPinList(Long memberId, String cursor, Integer pageSize, PinRequest.UserLocation request, Boolean within500m);

    // [from, to] 기간(KST 등록일)의 일별 핀 등록 수. 등록이 없는 날은 결과에 없다.
    Map<LocalDate, Long> countRegisteredPinsByDay(LocalDate from, LocalDate to);

    long countActivePinsByTrackId(Long trackId);
}
