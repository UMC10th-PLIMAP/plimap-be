package com.example.plimap.domain.admin.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;

import com.example.plimap.domain.pin.exception.PinErrorCode;
import com.example.plimap.domain.pin.exception.PinException;
import java.util.concurrent.ExecutionException;

import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.repository.PinRepository;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.place.repository.PlaceRepository;
import com.example.plimap.domain.report.entity.Report;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.domain.report.repository.ReportRepository;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.repository.PlaceTrackRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 동일 회원에 대한 벌점 부여 요청이 동시에 들어와도 penaltyPoint 증가가 유실되지 않는지
 * 실제 DB로 검증한다(PESSIMISTIC_WRITE 잠금 없이는 재현되는 lost-update 시나리오).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
class MemberPenaltyPointConcurrencyIntegrationTest {

    private static final Long ADMIN_ID = 999L;

    private static final int PIN_COUNT = 3;
    private static final GeometryFactory GEOMETRY_FACTORY = new GeometryFactory(new PrecisionModel(), 4326);

    @Autowired
    private AdminCommandService adminCommandService;

    @MockitoSpyBean
    private PinQueryService pinQueryService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private PinRepository pinRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private TrackRepository trackRepository;

    @Autowired
    private PlaceTrackRepository placeTrackRepository;

    @Autowired
    private ReportRepository reportRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long ownerId;
    private Long reporterId;
    private final List<Long> pinIds = new ArrayList<>();
    private final List<Long> reportIds = new ArrayList<>();
    private final List<Long> placeTrackIds = new ArrayList<>();
    private final List<Long> trackIds = new ArrayList<>();
    private final List<Long> placeIds = new ArrayList<>();

    @AfterEach
    void tearDown() {
        for (Long reportId : reportIds) {
            jdbcTemplate.update("DELETE FROM report WHERE id = ?", reportId);
        }
        for (Long pinId : pinIds) {
            jdbcTemplate.update("DELETE FROM pin WHERE id = ?", pinId);
        }
        for (Long placeTrackId : placeTrackIds) {
            jdbcTemplate.update("DELETE FROM place_track WHERE id = ?", placeTrackId);
        }
        for (Long trackId : trackIds) {
            jdbcTemplate.update("DELETE FROM track WHERE id = ?", trackId);
        }
        for (Long placeId : placeIds) {
            jdbcTemplate.update("DELETE FROM place WHERE id = ?", placeId);
        }
        if (ownerId != null) {
            jdbcTemplate.update("DELETE FROM member WHERE id = ?", ownerId);
        }
        if (reporterId != null) {
            jdbcTemplate.update("DELETE FROM member WHERE id = ?", reporterId);
        }
        pinIds.clear();
        reportIds.clear();
        placeTrackIds.clear();
        trackIds.clear();
        placeIds.clear();
        ownerId = null;
        reporterId = null;
    }

    @Test
    void 같은_회원에_대한_동시_벌점_부여_요청은_증가분이_유실되지_않는다() throws Exception {
        Member owner = memberRepository.save(Member.builder().nickname("동시탈퇴대상").build());
        ownerId = owner.getId();
        Member reporter = memberRepository.save(Member.builder().nickname("동시신고자").build());
        reporterId = reporter.getId();

        Map<Long, Long> reportIdByPinId = new HashMap<>();
        for (int i = 0; i < PIN_COUNT; i++) {
            Pin pin = savePin(owner, i);
            pinIds.add(pin.getId());
            Report report = reportRepository.save(
                    Report.createPinReport(reporter, pin, ReportCategory.OBSCENE_OR_HARMFUL, null));
            reportIds.add(report.getId());
            reportIdByPinId.put(pin.getId(), report.getId());
        }

        ExecutorService executor = Executors.newFixedThreadPool(PIN_COUNT);
        CountDownLatch ready = new CountDownLatch(PIN_COUNT);
        CountDownLatch start = new CountDownLatch(1);

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (Long pinId : pinIds) {
                Long reportId = reportIdByPinId.get(pinId);
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    adminCommandService.grantPinSanction(ADMIN_ID, pinId, reportId, SuspensionPeriod.ONE_DAY);
                    return null;
                }));
            }
            ready.await();
            start.countDown();
            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        Member reloaded = memberRepository.findById(ownerId).orElseThrow();
        assertThat(reloaded.getPenaltyPoint()).isEqualTo(PIN_COUNT);
        assertThat(reloaded.getStatus()).isEqualTo(MemberStatus.SUSPENDED);
    }

    @Test
    void 같은_핀을_동시에_벌점_처리하면_먼저_끝난_처리만_반영하고_나중_요청은_404다() throws Exception {
        Member owner = memberRepository.save(Member.builder().nickname("동시핀작성자").build());
        ownerId = owner.getId();
        Long pinId = savePin(owner, 0).getId();
        pinIds.add(pinId);

        int requests = 2;
        // 두 요청이 모두 활성 핀을 읽은 뒤에 진행해야 잠금으로 막히는 경로를 검증한다.
        CyclicBarrier bothReadActivePin = new CyclicBarrier(requests);
        doAnswer(invocation -> {
            Object pin = invocation.callRealMethod();
            bothReadActivePin.await(10, TimeUnit.SECONDS);
            return pin;
        }).when(pinQueryService).getActivePin(pinId);
        ExecutorService executor = Executors.newFixedThreadPool(requests);
        CountDownLatch ready = new CountDownLatch(requests);
        CountDownLatch start = new CountDownLatch(1);
        int succeeded = 0;
        int notFound = 0;

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    adminCommandService.processPinReport(ADMIN_ID, pinId, true, ReportCategory.OTHER, "동시 처리 테스트", null);
                    return null;
                }));
            }
            ready.await();
            start.countDown();
            for (Future<?> future : futures) {
                try {
                    future.get(30, TimeUnit.SECONDS);
                    succeeded++;
                } catch (ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOfSatisfying(PinException.class, exception ->
                            assertThat(exception.getErrorCode()).isEqualTo(PinErrorCode.PIN_NOT_FOUND));
                    notFound++;
                }
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(succeeded).isEqualTo(1);
        assertThat(notFound).isEqualTo(1);
        assertThat(memberRepository.findById(ownerId).orElseThrow().getPenaltyPoint()).isEqualTo(1);
    }

    private Pin savePin(Member author, int index) {
        Place place = placeRepository.save(Place.createMapSelection(
                "동시성 테스트 장소" + index,
                "서울특별시 테스트구",
                null,
                GEOMETRY_FACTORY.createPoint(new Coordinate(127.0 + index * 0.001, 37.0))
        ));
        Track track = trackRepository.save(Track.create(
                "YOUTUBE",
                "concurrency-test-track-" + index,
                "테스트 곡" + index,
                "테스트 가수",
                null,
                null,
                null,
                null
        ));
        PlaceTrack placeTrack = placeTrackRepository.save(PlaceTrack.create(place, track));
        placeIds.add(place.getId());
        trackIds.add(track.getId());
        placeTrackIds.add(placeTrack.getId());

        Pin pin = Pin.builder()
                .member(author)
                .place(place)
                .placeTrack(placeTrack)
                .clipStartMs(0)
                .introduction("동시성 테스트 PIN" + index)
                .isFeedPublic(true)
                .build();

        return pinRepository.save(pin);
    }
}
