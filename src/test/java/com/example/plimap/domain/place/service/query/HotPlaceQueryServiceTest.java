package com.example.plimap.domain.place.service.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.pin.dto.RepresentativePinInfo;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.place.dto.HotPlaceCandidate;
import com.example.plimap.domain.place.dto.PlaceAdministrativeRegion;
import com.example.plimap.domain.place.enums.HotPlaceSort;
import com.example.plimap.domain.place.enums.PopularPlaceScopeLevel;
import com.example.plimap.domain.place.repository.query.HotPlaceQueryRepository;
import com.example.plimap.domain.place.service.query.impl.HotPlaceQueryService;
import com.example.plimap.domain.place.service.query.impl.HotPlaceSnapshotQueryService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;

@ExtendWith(MockitoExtension.class)
class HotPlaceQueryServiceTest {

    private static final double LATITUDE = 37.5283;
    private static final double LONGITUDE = 126.9326;
    private static final PlaceAdministrativeRegion REGION =
            new PlaceAdministrativeRegion("1168010100", "서울특별시", "강남구", "역삼1동");

    @Mock private HotPlaceQueryRepository repository;
    @Mock private PinQueryService pinQueryService;
    @InjectMocks private HotPlaceSnapshotQueryService service;

    @Test
    void 카카오_행정구역_조회_후_별도_트랜잭션에서_DB_조회를_시작한다() throws Exception {
        PlaceLocationMetadataService metadata = mock(PlaceLocationMetadataService.class);
        HotPlaceSnapshotQueryService snapshot = mock(HotPlaceSnapshotQueryService.class);
        HotPlaceQueryService facade = new HotPlaceQueryService(metadata, snapshot);
        when(metadata.getAdministrativeRegion(LATITUDE, LONGITUDE)).thenReturn(REGION);

        facade.getHotPlaces(1L, HotPlaceSort.POPULAR, LATITUDE, LONGITUDE);

        var order = inOrder(metadata, snapshot);
        order.verify(metadata).getAdministrativeRegion(LATITUDE, LONGITUDE);
        order.verify(snapshot).getHotPlaces(1L, HotPlaceSort.POPULAR, LATITUDE, LONGITUDE, REGION);
        var facadeMethod = HotPlaceQueryService.class.getMethod("getHotPlaces", Long.class,
                HotPlaceSort.class, double.class, double.class);
        assertThat(new AnnotationTransactionAttributeSource()
                .getTransactionAttribute(facadeMethod, HotPlaceQueryService.class)).isNull();
    }

    @Test
    void 후보와_대표_PIN_조회는_같은_스냅샷을_사용하도록_설정한다() throws Exception {
        var method = HotPlaceSnapshotQueryService.class.getMethod("getHotPlaces", Long.class,
                HotPlaceSort.class, double.class, double.class, PlaceAdministrativeRegion.class);
        var attribute = new AnnotationTransactionAttributeSource()
                .getTransactionAttribute(method, HotPlaceSnapshotQueryService.class);

        assertThat(attribute).isNotNull();
        assertThat(attribute.getIsolationLevel())
                .isEqualTo(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        assertThat(attribute.isReadOnly()).isTrue();
    }

    @Test
    void 정확히_12개이면_해당_지역에서_중단하고_대표_PIN을_한번만_조회한다() {
        List<HotPlaceCandidate> candidates = candidates(1, 12);
        when(repository.findRegion3(1L, REGION.code(), LATITUDE, LONGITUDE,
                HotPlaceSort.POPULAR)).thenReturn(candidates);
        when(pinQueryService.findRepresentativePinsByPlaceIds(
                candidates.stream().map(HotPlaceCandidate::placeId).toList(), 1L))
                .thenReturn(Map.of(1L, new RepresentativePinInfo(1L, "cover", "comment")));

        var result = service.getHotPlaces(1L, HotPlaceSort.POPULAR, LATITUDE, LONGITUDE, REGION);

        assertThat(result.scopeLevel()).isEqualTo(PopularPlaceScopeLevel.REGION3);
        assertThat(result.scopeName()).isEqualTo("역삼1동");
        assertThat(result.places()).hasSize(12);
        assertThat(result.places().getFirst().albumImageUrl()).isEqualTo("cover");
        assertThat(result.places().getFirst().representativeComment()).isEqualTo("comment");
        assertThat(result.places().getFirst().distanceMeters()).isEqualTo(50);
        assertThat(result.places().get(1).distanceMeters()).isEqualTo(1200);
        verifyNoMoreInteractions(repository, pinQueryService);
    }

    @Test
    void 지역3에_11개면_결과를_누적하지_않고_지역2의_12개만_반환한다() {
        List<HotPlaceCandidate> region2 = candidates(100, 12);
        when(repository.findRegion3(1L, REGION.code(), LATITUDE, LONGITUDE,
                HotPlaceSort.LATEST)).thenReturn(candidates(1, 11));
        when(repository.findRegion2(1L, REGION.sido(), REGION.sigungu(), LATITUDE,
                LONGITUDE, HotPlaceSort.LATEST)).thenReturn(region2);
        when(pinQueryService.findRepresentativePinsByPlaceIds(
                region2.stream().map(HotPlaceCandidate::placeId).toList(), 1L))
                .thenReturn(Map.of());

        var result = service.getHotPlaces(1L, HotPlaceSort.LATEST, LATITUDE, LONGITUDE, REGION);

        assertThat(result.scopeLevel()).isEqualTo(PopularPlaceScopeLevel.REGION2);
        assertThat(result.scopeName()).isEqualTo("강남구");
        assertThat(result.places()).extracting(item -> item.placeId())
                .containsExactlyElementsOf(region2.stream().map(HotPlaceCandidate::placeId).toList());
        verifyNoMoreInteractions(repository, pinQueryService);
    }

    @Test
    void 전국_결과는_12개_미만이어도_반환한다() {
        when(repository.findRegion3(1L, REGION.code(), LATITUDE, LONGITUDE,
                HotPlaceSort.POPULAR)).thenReturn(List.of());
        when(repository.findRegion2(1L, REGION.sido(), REGION.sigungu(), LATITUDE,
                LONGITUDE, HotPlaceSort.POPULAR)).thenReturn(List.of());
        when(repository.findRegion1(1L, REGION.sido(), LATITUDE, LONGITUDE,
                HotPlaceSort.POPULAR)).thenReturn(List.of());
        when(repository.findGlobal(1L, LATITUDE, LONGITUDE, HotPlaceSort.POPULAR))
                .thenReturn(candidates(200, 1));
        when(pinQueryService.findRepresentativePinsByPlaceIds(List.of(200L), 1L))
                .thenReturn(Map.of());

        var result = service.getHotPlaces(1L, HotPlaceSort.POPULAR, LATITUDE, LONGITUDE, REGION);

        assertThat(result.scopeLevel()).isEqualTo(PopularPlaceScopeLevel.GLOBAL);
        assertThat(result.scopeName()).isEqualTo("전국");
        assertThat(result.places()).hasSize(1);
    }

    @Test
    void 행정구역이_없고_전국도_비어있으면_대표_PIN_조회는_하지_않는다() {
        when(repository.findGlobal(1L, LATITUDE, LONGITUDE, HotPlaceSort.POPULAR))
                .thenReturn(List.of());

        var result = service.getHotPlaces(1L, HotPlaceSort.POPULAR, LATITUDE, LONGITUDE,
                new PlaceAdministrativeRegion(null, null, null, null));

        assertThat(result.scopeLevel()).isEqualTo(PopularPlaceScopeLevel.GLOBAL);
        assertThat(result.places()).isEmpty();
        verifyNoInteractions(pinQueryService);
        verify(repository).findGlobal(1L, LATITUDE, LONGITUDE, HotPlaceSort.POPULAR);
        verifyNoMoreInteractions(repository);
    }

    private static List<HotPlaceCandidate> candidates(long firstId, int count) {
        return LongStream.range(firstId, firstId + count)
                .mapToObj(id -> new HotPlaceCandidate(id, "장소 " + id,
                        id == firstId ? 49.6 : 1200, 1L, Instant.parse("2026-01-01T00:00:00Z")))
                .toList();
    }
}
