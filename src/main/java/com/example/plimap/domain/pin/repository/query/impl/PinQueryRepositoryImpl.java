package com.example.plimap.domain.pin.repository.query.impl;

import com.example.plimap.domain.member.entity.QMember;
import com.example.plimap.domain.member.entity.QMemberFollow;
import com.example.plimap.domain.pin.converter.PinConverter;
import com.example.plimap.domain.pin.dto.*;
import com.example.plimap.domain.pin.dto.request.PinRequest;
import com.example.plimap.domain.pin.dto.response.PinResponse;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.entity.QPin;
import com.example.plimap.domain.pin.entity.QPinLike;
import com.example.plimap.domain.pin.enums.ClusterLevel;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import com.example.plimap.domain.pin.enums.PinSortType;
import com.example.plimap.domain.pin.exception.PinErrorCode;
import com.example.plimap.domain.pin.exception.PinException;
import com.example.plimap.domain.pin.repository.query.PinQueryRepository;
import com.example.plimap.domain.place.entity.QPlace;
import com.example.plimap.domain.report.entity.QReport;
import com.example.plimap.global.visibility.Visibility;
import com.example.plimap.domain.track.converter.PlaceTrackConverter;
import com.example.plimap.domain.track.dto.AlbumImage;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.QPlaceTrack;
import com.example.plimap.domain.track.entity.QTrack;
import com.example.plimap.global.apiPayload.code.GeneralErrorCode;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

import static com.example.plimap.domain.pin.entity.QPinTag.pinTag;
import static com.example.plimap.domain.pin.entity.QTag.tag;

@Repository
@RequiredArgsConstructor
public class PinQueryRepositoryImpl implements PinQueryRepository {
    private static final double DISTANCE_METERS = 10.0;
    private static final double DISTANCE_PREFILTER_TOLERANCE_METERS = 0.001;
    private static final int REPORT_HIDE_THRESHOLD = 10;
    private static final String NEAREST_ACTIVE_PIN_WITHIN_10M_QUERY = """
            SELECT ST_Distance(
                              pl.location,
                              ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography
                          ) AS distance
                   FROM pin p
                   JOIN place pl
                     ON p.place_id = pl.id
                   WHERE p.deleted_at IS NULL
                     AND pl.deleted_at IS NULL
                     AND ST_DWithin(
                           pl.location,
                           ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography,
                           :distanceMeters + :prefilterToleranceMeters
                         )
                   ORDER BY distance
                   LIMIT 1
            """;
    private static final String SEARCH_FIRST_PIN_CREATOR_NICKNAME_QUERY = """
            SELECT DISTINCT ON (pl.id)
                   pl.id,
                   m.nickname,
                   p.id,
                   COALESCE(pc.pin_count, 0) AS pin_count
            FROM place pl
            LEFT JOIN pin p
                    ON p.place_id = pl.id
            """ + Visibility.pinVisibleSql("p", "viewerId") + """
            LEFT JOIN member m
                    ON p.member_id = m.id
            LEFT JOIN (
                SELECT pc_p.place_id,
                       COUNT(*) AS pin_count
                FROM pin pc_p
                WHERE pc_p.place_id IN (:placeIds)
            """ + Visibility.pinVisibleSql("pc_p", "viewerId") + """
                GROUP BY pc_p.place_id
            ) pc
                ON pc.place_id = pl.id
            WHERE pl.id IN (:placeIds) 
                    AND pl.deleted_at IS NULL
            ORDER BY pl.id, p.created_at ASC, p.id ASC;
            """;

    private static final String VISIBLE_REPRESENTATIVE_PIN_CONDITION = Visibility.pinVisibleSql("p", "viewerId");
    private static final String REPRESENTATIVE_PLACE_TRACK = """
                representative_place_track AS (
                    SELECT DISTINCT ON (pt.place_id)
                        pt.place_id,
                        pt.id AS place_track_id
                    FROM place_track pt
                    JOIN place pl
                        ON pl.id = pt.place_id
                    JOIN pin p
                            ON p.place_track_id = pt.id
                           AND p.deleted_at IS NULL
                """ + VISIBLE_REPRESENTATIVE_PIN_CONDITION + """
                    LEFT JOIN pin_count pc
                        ON pc.place_track_id = pt.id
                    WHERE
                        pt.place_id IN (:placeIds)
                        AND pl.deleted_at IS NULL
                        AND pt.deleted_at IS NULL
                    ORDER BY
                        pt.place_id,
                        pt.like_count DESC,
                        COALESCE(pc.active_pin_count, 0) DESC,
                        pt.created_at DESC,
                        pt.id DESC
                )
                """;

        private static final String PIN_COUNT= """
                 WITH pin_count AS (
                     SELECT
                         p.place_track_id,
                         COUNT(*) AS active_pin_count
                     FROM pin p
                     WHERE p.deleted_at IS NULL
                       AND p.place_id IN (:placeIds)
                 """ + VISIBLE_REPRESENTATIVE_PIN_CONDITION + """
                     GROUP BY p.place_track_id
                 )
        """;

    private static final String FEED_QUERY1 =  """
        SELECT
            p.id,
            pl.id,
            t.album_image_url,
            ST_Y(pl.location::geometry) AS latitude,
            ST_X(pl.location::geometry) AS longitude,
            pl.name,
            CAST(
               ST_Distance(
                   pl.location,
                   ST_SetSRID(
                       ST_MakePoint(:userLng, :userLat),
                       4326
                   )::geography
               ) AS INTEGER
           ) AS distance_from_user,
           (
                SELECT COUNT(*)
                FROM pin p2
                JOIN place_track pt2 ON pt2.id = p2.place_track_id
                WHERE pt2.place_id = pl.id
                  AND pt2.deleted_at IS NULL
            """ + Visibility.pinVisibleSql("p2", "viewerId") + """
            ) AS pin_count,
            p.created_at
        FROM pin p
        JOIN place_track pt ON pt.id = p.place_track_id
        JOIN track t ON t.id = pt.track_id
        JOIN place pl ON pl.id = pt.place_id
        WHERE p.id IN (:pinIds)
        """;

    private static final String FEED_QUERY_MEMBER_FILTER = "AND p.member_id = :memberId";

    private static final String FEED_QUERY2 = """
      AND p.deleted_at IS NULL
      AND pl.deleted_at IS NULL
      AND pt.deleted_at IS NULL
      AND p.is_feed_public = true
      AND p.report_count < %d
    ORDER BY p.created_at DESC, p.id DESC
    """;

    private final EntityManager entityManager;
    private final JPAQueryFactory queryFactory;
    private final ProfileImageStorage profileImageStorage;

    QPin pin = QPin.pin;
    QPinLike pinLike = QPinLike.pinLike;
    QMember member = QMember.member;
    QPlaceTrack placeTrack = QPlaceTrack.placeTrack;
    QTrack track = QTrack.track;
    QPlace place = QPlace.place;
    QMemberFollow memberFollow = QMemberFollow.memberFollow;
    QReport report = QReport.report;

    @Override
    @SuppressWarnings("unchecked")
    public Optional<Double> findNearestActivePinWithin10m(
            double latitude, double longitude
    ) {
        return entityManager.createNativeQuery(NEAREST_ACTIVE_PIN_WITHIN_10M_QUERY)
                .setParameter("latitude", latitude)
                .setParameter("longitude", longitude)
                .setParameter("distanceMeters", DISTANCE_METERS)
                .setParameter("prefilterToleranceMeters", DISTANCE_PREFILTER_TOLERANCE_METERS)
                .getResultStream()
                .map(result -> ((Number) result).doubleValue())
                .findFirst();
    }

    @Override
    public Map<Long, PlacePinInfo> findPinInfosByPlaceIds(List<Long> placeIds, Long viewerId) {
        // 생성자 = 뷰어에게 보이는 핀 중 가장 먼저 등록한 사람(정책 2-5). 차단한 사람이 생성자로 보이지 않는다.
        List<Object[]> rows = entityManager
                .createNativeQuery(SEARCH_FIRST_PIN_CREATOR_NICKNAME_QUERY)
                .setParameter("placeIds", placeIds)
                .setParameter("viewerId", viewerId)
                .getResultList();

        Map<Long, PlacePinInfo> result = new HashMap<>();

        for (Object[] row : rows) {
            Long placeId = ((Number) row[0]).longValue();
            String nickname = (String) row[1];
            Number pinId = (Number) row[2];
            Long pinCount = (Long) row[3];

            boolean hasPin = pinId != null;
            result.put(placeId, new PlacePinInfo(hasPin, nickname, pinCount));
        }

        return result;
    }

    @Override
    public Pagination<PinResponse.Feed> findFeedListByMemberId(Long memberId, Long viewerId, String cursor, Integer pageSize, PinRequest.UserLocation request) {
        CursorInfo cursorInfo = parseCursor(cursor, null);

        List<Long> pinIds = queryFactory
                .select(pin.id)
                .from(pin)
                .where(
                        pin.member.id.eq(memberId),
                        cursorCondition(cursorInfo, null),
                        pin.isFeedPublic.eq(true),
                        Visibility.pinVisibleTo(pin, viewerId)
                )
                .orderBy(pin.createdAt.desc(), pin.id.desc())
                .limit(pageSize + 1)
                .fetch();

        if (pinIds.isEmpty()) {
            return emptyPagination(pageSize);
        }

        String FEED_QUERY = FEED_QUERY1 + FEED_QUERY_MEMBER_FILTER + FEED_QUERY2;
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(FEED_QUERY.formatted(REPORT_HIDE_THRESHOLD))
                .setParameter("userLng", request.userLongitude())
                .setParameter("userLat", request.userLatitude())
                .setParameter("memberId", memberId)
                .setParameter("viewerId", viewerId)
                .setParameter("pinIds", pinIds)
                .getResultList();

        List<PinResponse.Feed> data = getFeeds(rows);

        boolean hasNext = data.size() > pageSize;

        if (hasNext) {
            data.remove(pageSize.intValue());
        }

        if (data.isEmpty()) {
            return PinConverter.toPagination(
                    data,
                    null,
                    false,
                    pageSize
            );
        }


        PinResponse.Feed last = data.getLast();
        String nextCursor = hasNext
                ? last.createdAt() + "/" + last.pinId()
                : null;

        return PinConverter.toPagination(data, nextCursor, hasNext, pageSize);
    }

    private static List<PinResponse.Feed> getFeeds(List<Object[]> rows) {
        List<PinResponse.Feed> data = new ArrayList<>(rows.stream()
                .map(row -> PinResponse.Feed.builder()
                        .pinId(((Number) row[0]).longValue())
                        .placeId(((Number) row[1]).longValue())
                        .albumImageUrl((String) row[2])
                        .latitude(((Number) row[3]).doubleValue())
                        .longitude(((Number) row[4]).doubleValue())
                        .placeName((String) row[5])
                        .distanceFromUser(((Number) row[6]).intValue())
                        .pinCount(((Number) row[7]).longValue())
                        .createdAt((Instant) row[8])
                        .build())
                .toList());
        return data;
    }

    @Override
    public Pagination<PinResponse.MyPin> findMyPinList(Long memberId, String cursor, Integer pageSize) {
        CursorInfo cursorInfo = parseCursor(cursor, null);

        List<Long> pinIds = queryFactory
                .select(pin.id)
                .from(pin)
                .where(
                        pin.member.id.eq(memberId),
                        cursorCondition(cursorInfo, null),
                        pin.deletedAt.isNull(),
                        pin.reportCount.lt(REPORT_HIDE_THRESHOLD)
                )
                .orderBy(pin.createdAt.desc(), pin.id.desc())
                .limit(pageSize + 1)
                .fetch();

        if (pinIds.isEmpty()) {
            return emptyPagination(pageSize);
        }

        boolean hasNext = pinIds.size() > pageSize;

        if (hasNext) {
            pinIds.remove(pageSize.intValue());
        }

        List<Pin> pins = queryFactory
                .selectDistinct(pin)
                .from(pin)
                .join(pin.placeTrack, placeTrack).fetchJoin()
                .join(placeTrack.track, track).fetchJoin()
                .join(placeTrack.place, place).fetchJoin()
                .leftJoin(pin.pinTagList, pinTag).fetchJoin()
                .leftJoin(pinTag.tag, tag).fetchJoin()
                .where(
                        pin.id.in(pinIds),
                        place.deletedAt.isNull(),
                        placeTrack.deletedAt.isNull(),
                        pin.reportCount.lt(REPORT_HIDE_THRESHOLD)
                )
                .orderBy(pin.createdAt.desc(), pin.id.desc())
                .fetch();

        List<PinResponse.MyPin> data = pins.stream()
                .map(PinConverter::toMyPin)
                .toList();

        if (data.isEmpty()) {
            return PinConverter.toPagination(
                    data,
                    null,
                    false,
                    pageSize
            );
        }

        PinResponse.MyPin last = data.getLast();
        String nextCursor = hasNext
                ? last.createdAt() + "/" + last.pinId()
                : null;

        return PinConverter.toPagination(data, nextCursor, hasNext, pageSize);
    }

    @Override
    public Boolean existsPinByMemberFollowAndPlace(Long memberId, Long placeId) {

        return queryFactory
                .selectOne()
                .from(memberFollow)
                .join(memberFollow.following, member)
                .join(pin).on(pin.member.eq(member))
                .join(place).on(pin.place.eq(place))
                .where(
                        memberFollow.follower.id.eq(memberId),
                        pin.place.id.eq(placeId),
                        pin.deletedAt.isNull(),
                        place.deletedAt.isNull(),
                        member.deletedAt.isNull()
                )
                .fetchFirst() != null;
    } 

    @Override
    public Pagination<PinResponse.PinDetail> findPinListByPlaceTrackIdAndSortType(Long memberId, String cursor, Integer pageSize, PinSortType pinSortType, Long placeTrackId) {
        pinSortType = pinSortType == null? PinSortType.LATEST : pinSortType;
        CursorInfo cursorInfo = parseCursor(cursor, pinSortType);

        List<Long> pinIds = queryFactory
                .select(pin.id)
                .from(pin)
                .where(
                        cursorCondition(cursorInfo, pinSortType),
                        pin.placeTrack.id.eq(placeTrackId),
                        Visibility.pinVisibleTo(pin, memberId)
                )
                .orderBy(getOrders(pinSortType))
                .limit(pageSize + 1)
                .fetch();

        if (pinIds.isEmpty()) {
            return emptyPagination(pageSize);
        }

        boolean hasNext = pinIds.size() > pageSize;

        if (hasNext) {
            pinIds.remove(pageSize.intValue());
        }

        List<Pin> pins = queryFactory
                .selectDistinct(pin)
                .from(pin)
                .join(pin.placeTrack, placeTrack).fetchJoin()
                .join(pin.member, member).fetchJoin()
                .leftJoin(pin.pinTagList, pinTag).fetchJoin()
                .leftJoin(pinTag.tag, tag).fetchJoin()
                .where(
                        pin.id.in(pinIds),
                        placeTrack.deletedAt.isNull(),
                        Visibility.pinVisibleTo(pin, memberId)
                )
                .orderBy(getOrders(pinSortType))
                .fetch();

        List<Long> likedPinIds = queryFactory
                .select(pinLike.pin.id)
                .from(pinLike)
                .where(
                        pinLike.member.id.eq(memberId),
                        pinLike.pin.id.in(pinIds)
                )
                .fetch();

        Set<Long> likedPinIdSet = new HashSet<>(likedPinIds);

        // 차단 해제 후 다시 보이는 핀 중 이미 신고한 핀은 "신고 완료"로 표시한다.
        Set<Long> reportedPinIdSet = new HashSet<>(queryFactory
                .select(report.reportedPin.id)
                .from(report)
                .where(
                        report.reporter.id.eq(memberId),
                        report.reportedPin.id.in(pinIds)
                )
                .fetch());

        List<PinResponse.PinDetail> data = pins.stream()
                .map(p ->
                        PinConverter.toPinDetail(
                                p,
                                likedPinIdSet.contains(p.getId()),
                                p.getMember().getId().equals(memberId),
                                profileImageStorage.getPublicUrlOrNull(p.getMember().getProfileImageObjectKey()),
                                reportedPinIdSet.contains(p.getId())
                        )
                )
                .toList();

        if (data.isEmpty()) {
            return PinConverter.toPagination(
                    data,
                    null,
                    false,
                    pageSize
            );
        }

        PinResponse.PinDetail last = data.getLast();
        String nextCursor = hasNext
                ? (pinSortType.equals(PinSortType.POPULAR)
                    ? last.likeCount() + "/" + last.pinId()
                    : last.createdAt() + "/" + last.pinId()
                )
                : null;

        return PinConverter.toPagination(data, nextCursor, hasNext, pageSize);
    }

    @Override
    public Optional<Pin> getPinPreview(Long pinId, Long viewerId) {
        return Optional.ofNullable(queryFactory
                .select(pin)
                .from(pin)
                .join(pin.member, member).fetchJoin()
                .join(pin.place, place).fetchJoin()
                .join(pin.placeTrack, placeTrack).fetchJoin()
                .join(placeTrack.track, track).fetchJoin()
                .where(
                        pin.id.eq(pinId),
                        placeTrack.deletedAt.isNull(),
                        place.deletedAt.isNull(),
                        Visibility.pinVisibleTo(pin, viewerId)
                )
                .fetchOne()
        );
    }

    @Override
    public boolean existsActivePinByPlaceIdAndMemberId(Long placeId, Long memberId) {
            return queryFactory
                    .selectOne()
                    .from(pin)
                    .join(pin.member, member)
                    .join(pin.place, place)
                    .where(
                            place.id.eq(placeId),
                            member.id.eq(memberId),
                            pin.deletedAt.isNull(),
                            member.deletedAt.isNull(),
                            place.deletedAt.isNull()
                    )
                    .fetchFirst() != null;
    }

    @Override
    public Optional<Long> findActivePlaceTrackIdByPlaceIdAndMemberId(
            Long placeId,
            Long memberId
    ) {
        return Optional.ofNullable(queryFactory
                .select(pin.placeTrack.id)
                .from(pin)
                .join(pin.member, member)
                .join(pin.place, place)
                .where(
                        place.id.eq(placeId),
                        member.id.eq(memberId),
                        pin.deletedAt.isNull(),
                        member.deletedAt.isNull(),
                        place.deletedAt.isNull()
                )
                .fetchFirst());
    }

    @Override
    public Pagination<PinResponse.FriendPin> getFriendRecentPinList(Long memberId, String cursor, Integer pageSize) {
        CursorInfo cursorInfo = parseCursor(cursor, null);

        List<Long> pinIds = createFriendPinIdQuery(memberId)
                .where(
                        cursorCondition(cursorInfo, null),
                        pin.createdAt.goe(Instant.now().minus(24, ChronoUnit.HOURS))
                )
                .orderBy(pin.createdAt.desc(), pin.id.desc())
                .limit(pageSize + 1)
                .fetch();

        boolean fallback = pinIds.isEmpty() && cursor == null;
        boolean hasNext = pinIds.size() > pageSize;

        if (fallback) {
            pinIds = createFriendPinIdQuery(memberId)
                    .orderBy(pin.createdAt.desc(), pin.id.desc())
                    .limit(10)
                    .fetch();

            hasNext = false;
        } else if (hasNext) {
            pinIds.remove(pageSize.intValue());
        }

        List<Pin> pins = queryFactory
                .selectDistinct(pin)
                .from(pin)
                .join(pin.placeTrack, placeTrack).fetchJoin()
                .join(pin.place, place).fetchJoin()
                .join(placeTrack.track, track).fetchJoin()
                .join(pin.member, member).fetchJoin()
                .where(
                        pin.id.in(pinIds),
                        pin.deletedAt.isNull(),
                        member.deletedAt.isNull(),
                        placeTrack.deletedAt.isNull(),
                        place.deletedAt.isNull(),
                        pin.isFeedPublic.isTrue()
                )
                .orderBy(pin.createdAt.desc(), pin.id.desc())
                .fetch();

        List<PinResponse.FriendPin> data = pins.stream()
                .map(pin ->
                        PinConverter.toFriendPin(
                                pin,
                                profileImageStorage.getPublicUrlOrNull(pin.getMember().getProfileImageObjectKey())
                        )).toList();

        if (data.isEmpty()) {
            return PinConverter.toPagination(
                    data,
                    null,
                    false,
                    pageSize
            );
        }

        PinResponse.FriendPin last = data.getLast();
        String nextCursor = hasNext
                ? last.createdAt() + "/" + last.pinId()
                : null;

        return PinConverter.toPagination(data, nextCursor, hasNext, fallback ? 10 : pageSize);
    }

    @Override
    public Map<Long, AlbumImage> findRepresentativePlaceTracksByPlaceIds(
            List<Long> placeIds, Long viewerId
    ) {
        List<Long> placeTrackIds = entityManager.createNativeQuery(
                        PIN_COUNT
                                + ","
                                + REPRESENTATIVE_PLACE_TRACK
                                + """
                                    SELECT rpt.place_track_id
                                    FROM representative_place_track rpt
                                """
                )
                .setParameter("placeIds", placeIds)
                .setParameter("viewerId", viewerId)
                .getResultList();

        List<PlaceTrack> placeTracks = queryFactory
                .select(placeTrack)
                .from(placeTrack)
                .join(placeTrack.track, track).fetchJoin()
                .join(placeTrack.place, place).fetchJoin()
                .where(placeTrack.id.in(placeTrackIds))
                .fetch();

        return placeTracks.stream()
                .collect(Collectors.toMap(
                        pt -> pt.getPlace().getId(),
                        PlaceTrackConverter::toAlbumImage
                ));
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<Long, RepresentativePinInfo> findRepresentativePinsByPlaceIds(
            List<Long> placeIds, Long viewerId
    ) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                        WITH ranked_pin AS (
                            SELECT p.place_id, t.album_image_url, p.introduction,
                                   ROW_NUMBER() OVER (
                                       PARTITION BY p.place_id
                                       ORDER BY p.like_count DESC, p.created_at DESC, p.id DESC
                                   ) AS rank
                            FROM pin p
                            JOIN place_track pt ON pt.id = p.place_track_id
                            JOIN track t ON t.id = pt.track_id
                            JOIN place pl ON pl.id = p.place_id
                            WHERE p.place_id IN (:placeIds)
                              AND p.deleted_at IS NULL
                              AND pt.deleted_at IS NULL
                              AND pl.deleted_at IS NULL
                        """ + Visibility.pinVisibleSql("p", "viewerId") + """
                        )
                        SELECT place_id, album_image_url, introduction
                        FROM ranked_pin
                        WHERE rank = 1
                        """)
                .setParameter("placeIds", placeIds)
                .setParameter("viewerId", viewerId)
                .getResultList();
        return rows.stream()
                .map(row -> new RepresentativePinInfo(
                        ((Number) row[0]).longValue(), (String) row[1], (String) row[2]))
                .collect(Collectors.toMap(RepresentativePinInfo::placeId, info -> info));
    }

    @Override
    public long countPinsByMemberId(Long memberId) {
        return queryFactory
                .select(pin.count())
                .from(pin)
                .where(
                        pin.member.id.eq(memberId),
                        pin.deletedAt.isNull(),
                        pin.isFeedPublic.isTrue()
                )
                .fetchOne();
    }

    @Override
    public Page<ReportedPinInfo> findReportedPins(PinReportFilter filter, Pageable pageable) {
        BooleanExpression condition = reportFilterCondition(filter);

        List<ReportedPinInfo> content = queryFactory
                .select(Projections.constructor(
                        ReportedPinInfo.class,
                        pin.id,
                        track.title,
                        track.artistName,
                        pin.introduction,
                        pin.clipStartMs,
                        place.name,
                        member.id,
                        member.nickname,
                        member.status,
                        member.penaltyPoint,
                        pin.reportCount,
                        pin.createdAt
                ))
                .from(pin)
                .join(pin.member, member)
                .join(pin.place, place)
                .join(pin.placeTrack, placeTrack)
                .join(placeTrack.track, track)
                .where(pin.deletedAt.isNull(), condition)
                .orderBy(pin.reportCount.desc(), pin.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();

        long total = Optional.ofNullable(
                queryFactory
                        .select(pin.count())
                        .from(pin)
                        .where(pin.deletedAt.isNull(), condition)
                        .fetchOne()
        ).orElse(0L);

        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public Pagination<PinResponse.Feed> getHomeRecentPinList(Long memberId, String cursor, Integer pageSize, PinRequest.UserLocation request, Boolean within500m) {
        CursorInfo cursorInfo = parseCursor(cursor, null);
        StringBuilder sql = new StringBuilder("""
        SELECT p.id
        FROM pin p
        JOIN member m ON m.id = p.member_id
        JOIN place_track pt ON pt.id = p.place_track_id
        JOIN place pl ON pl.id = pt.place_id
        WHERE p.is_feed_public = TRUE
          AND m.deleted_at IS NULL
          AND pl.deleted_at IS NULL
        """ + Visibility.pinVisibleSql("p", "memberId"));

        boolean hasCursor = cursorInfo != null
                && cursorInfo.createdAt() != null
                && cursorInfo.pinId() != null;

        if (hasCursor) {
            sql.append("""
        AND (
            p.created_at < :cursorCreatedAt
            OR (
                p.created_at = :cursorCreatedAt
                AND p.id < :cursorId
            )
        )
        """);
        }

        if (Boolean.TRUE.equals(within500m)) {
            sql.append("""
            AND ST_DWithin(
                pl.location,
                ST_SetSRID(
                    ST_MakePoint(:userLng, :userLat),
                    4326
                )::geography,
                500
            )
            """);
        }

        sql.append("""
        ORDER BY p.created_at DESC, p.id DESC
        """);

        // 1. lookahead를 pageSize + 2로 설정 (다음 짝수 페이지 존재 여부 판정용)
        Query query = entityManager.createNativeQuery(sql.toString())
                .setParameter("memberId", memberId)
                .setMaxResults(pageSize + 2);

        if (hasCursor) {
            query.setParameter("cursorCreatedAt", cursorInfo.createdAt());
            query.setParameter("cursorId", cursorInfo.pinId());
        }

        if (Boolean.TRUE.equals(within500m)) {
            query.setParameter("userLng", request.userLongitude());
            query.setParameter("userLat", request.userLatitude());
        }

        List<Long> pinIds = ((List<?>) query.getResultList())
                .stream()
                .map(id -> ((Number) id).longValue())
                .toList();

        if (pinIds.isEmpty() || (within500m && pinIds.size() <= 5)) {
            return emptyPagination(pageSize);
        }

        int resultSize = pinIds.size();

        // 실제 반환할 개수 결정
        int returnSize = Math.min(resultSize, pageSize);

        if (returnSize % 2 != 0) {
            returnSize--;
        }

        // 데이터가 1개뿐이라 returnSize가 0이 된 경우 예외 처리
        if (returnSize == 0) {
            return emptyPagination(pageSize);
        }

        List<Long> resultPinIds = pinIds.subList(0, returnSize);

        String FEED_QUERY = FEED_QUERY1  + FEED_QUERY2;
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(FEED_QUERY.formatted(REPORT_HIDE_THRESHOLD))
                .setParameter("userLng", request.userLongitude())
                .setParameter("userLat", request.userLatitude())
                .setParameter("viewerId", memberId)
                .setParameter("pinIds", resultPinIds)
                .getResultList();

        List<PinResponse.Feed> data = getFeeds(rows);

        if (data.isEmpty() || (within500m && pinIds.size() <= 5)) {
            return emptyPagination(pageSize);
        }

        // 2. 상세 조회 사이 삭제/숨김으로 개수가 줄어 홀수가 된 경우 다시 짝수 보정
        int finalSize = data.size();
        if (finalSize % 2 != 0) {
            finalSize--;
        }
        if (finalSize == 0) {
            return emptyPagination(pageSize);
        }
        if (finalSize < data.size()) {
            data = data.subList(0, finalSize);
        }

        // 3. 다음 짝수 페이지가 가능한지(남은 후보가 2개 이상인지) 판정
        int droppedInDetail = resultPinIds.size() - data.size();
        int remainingCandidates = resultSize - resultPinIds.size() + droppedInDetail;
        boolean hasNext = remainingCandidates >= 2;

        PinResponse.Feed last = data.getLast();
        String nextCursor = hasNext
                ? last.createdAt() + "/" + last.pinId()
                : null;

        return PinConverter.toPagination(data, nextCursor, hasNext, pageSize);
    }

    private BooleanExpression reportFilterCondition(PinReportFilter filter) {
        return switch (filter) {
            case ALL -> pin.reportCount.gt(0);
            case AUTO_HIDDEN -> pin.reportCount.goe(REPORT_HIDE_THRESHOLD);
            case BELOW_THRESHOLD -> pin.reportCount.gt(0).and(pin.reportCount.lt(REPORT_HIDE_THRESHOLD));
        };
    }

    private CursorInfo parseCursor(String cursor, PinSortType pinSortType) {
        if (cursor == null) {
            return new CursorInfo(null, null, null);
        }
        try {
            String[] parts = cursor.split("/");

            if (parts.length != 2) {
                throw new PinException(GeneralErrorCode.INVALID_CURSOR);
            }

            Instant createdAt = null;
            Integer like = null;
            if (pinSortType == PinSortType.POPULAR) {
                like = Integer.parseInt(parts[0]);
            }
            else {
                createdAt = Instant.parse(parts[0]);
            }
            long pinId = Long.parseLong(parts[1]);


            return new CursorInfo(createdAt, pinId, like);

        } catch (DateTimeParseException | NumberFormatException e) {
            throw new PinException(GeneralErrorCode.INVALID_CURSOR);
        }
    }

    private BooleanExpression cursorCondition(
            CursorInfo cursorInfo,
            PinSortType pinSortType
    ) {
        pinSortType = pinSortType == null? PinSortType.LATEST : pinSortType;
        return switch (pinSortType) {
            case LATEST -> {
                if (cursorInfo.createdAt() == null || cursorInfo.pinId() == null) {
                    yield null;
                }

                yield pin.createdAt.lt(cursorInfo.createdAt())
                        .or(
                                pin.createdAt.eq(cursorInfo.createdAt())
                                        .and(pin.id.lt(cursorInfo.pinId()))
                        );
            }

            case POPULAR -> {
                if (cursorInfo.likeCount() == null || cursorInfo.pinId() == null) {
                    yield null;
                }

                yield pin.likeCount.lt(cursorInfo.likeCount())
                        .or(
                                pin.likeCount.eq(cursorInfo.likeCount())
                                        .and(pin.id.lt(cursorInfo.pinId()))
                        );
            }
        };
    }

    private OrderSpecifier<?>[] getOrders(PinSortType pinSortType) {
        return switch (pinSortType) {
            case LATEST -> new OrderSpecifier[]{
                    pin.createdAt.desc(),
                    pin.id.desc()
            };
            case POPULAR -> new OrderSpecifier[]{
                    pin.likeCount.desc(),
                    pin.id.desc()
            };
        };
    }

    public static <T> Pagination<T> emptyPagination(Integer pageSize) {
        return new Pagination<>(
                List.of(),
                null,
                false,
                pageSize
        );
    }

    private JPAQuery<Long> createFriendPinIdQuery(Long memberId) {
        return queryFactory
                .select(pin.id)
                .from(pin)
                .join(pin.place, place)
                .join(pin.placeTrack, placeTrack)
                .join(pin.member, member)
                .join(memberFollow)
                .on(
                        memberFollow.follower.id.eq(memberId)
                                .and(memberFollow.following.id.eq(pin.member.id))
                )
                .where(
                        pin.isFeedPublic.isTrue(),
                        member.deletedAt.isNull(),
                        placeTrack.deletedAt.isNull(),
                        place.deletedAt.isNull(),
                        Visibility.pinVisibleTo(pin, memberId)
                );
    }
}
