package com.example.plimap.domain.notification.repository.query.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.entity.MemberFollow;
import com.example.plimap.domain.member.repository.MemberFollowRepository;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.notification.dto.Pagination;
import com.example.plimap.domain.notification.entity.Notification;
import com.example.plimap.domain.notification.enums.NotificationCategory;
import com.example.plimap.domain.notification.service.command.NotificationReadCommandService;
import com.example.plimap.domain.notification.service.command.NotificationRetentionService;
import com.example.plimap.domain.notification.service.query.NotificationQueryService;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.global.apiPayload.code.GeneralErrorCode;
import com.example.plimap.domain.notification.exception.NotificationException;
import com.example.plimap.domain.notification.repository.NotificationRepository;
import com.example.plimap.domain.notification.repository.NotificationReadRepository;
import com.example.plimap.domain.notification.repository.query.NotificationQueryRepository;
import com.example.plimap.domain.notification.repository.query.NotificationRow;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.repository.PinRepository;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.place.entity.PlaceSource;
import com.example.plimap.domain.place.repository.PlaceRepository;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.repository.PlaceTrackRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.support.PostgisContainerConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
@Transactional
class NotificationQueryRepositoryImplTest {

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.example.plimap.domain.notification.repository.NotificationTimeRepository timeRepository;
    @MockitoBean private Clock clock;
    @Autowired private NotificationReadCommandService readService;
    @Autowired private NotificationRetentionService retention;
    @Autowired private NotificationReadRepository readRepository;
    @Autowired private NotificationQueryService notifications;
    @Autowired private ObjectMapper jsonMapper;
    private Instant now;

    @Autowired
    private NotificationQueryRepository notificationQueryRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private MemberFollowRepository memberFollowRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private TrackRepository trackRepository;

    @Autowired
    private PlaceTrackRepository placeTrackRepository;

    @Autowired
    private PinRepository pinRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member recipient;
    private Member actor;
    private Notification followNotification;
    private Notification pinLikedNotification;
    private Notification pinCreatedNotification;

    @BeforeEach
    void setup() {
        now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        org.mockito.Mockito.when(clock.instant()).thenReturn(now);
        recipient = memberRepository.save(createMember("받는이", "받는이닉네임"));
        actor = memberRepository.save(createMember("보낸이", "보낸이닉네임"));

        Place place = placeRepository.save(Place.builder()
                .name("여의도 한강공원")
                .address("서울 영등포구 여의동로 330")
                .source(PlaceSource.MAP_SELECTION)
                .location(new GeometryFactory(new PrecisionModel(), 4326)
                        .createPoint(new Coordinate(126.9326, 37.5283)))
                .build());

        Track track = trackRepository.save(Track.create(
                "provider", "providerTrackId", "title", "artist", null, "album", "url_test", null
        ));

        PlaceTrack placeTrack = placeTrackRepository.save(PlaceTrack.create(place, track));

        Pin pin = pinRepository.save(Pin.builder()
                .member(actor)
                .place(place)
                .placeTrack(placeTrack)
                .clipStartMs(70000)
                .introduction("좋아요")
                .isFeedPublic(true)
                .build());

        followNotification = notificationRepository.save(
                Notification.create(recipient, actor, null, NotificationType.FOLLOW));
        pinLikedNotification = notificationRepository.save(
                Notification.create(recipient, actor, pin, NotificationType.PIN_LIKED));
        pinCreatedNotification = notificationRepository.save(
                Notification.create(recipient, actor, pin, NotificationType.PIN_CREATED));

        entityManager.flush();
        entityManager.clear();
        now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        org.mockito.Mockito.when(clock.instant()).thenReturn(now);
    }

    @Autowired
    private org.springframework.data.auditing.AuditingHandler auditingHandler;

    @ParameterizedTest
    @ValueSource(longs = {-3600, 3600})
    void JPA_Auditing과_앱시계_오차에도_실제_생성시각과_읽음은_DB를_사용한다(long offset) {
        // given: 주입 Clock뿐 아니라 실제 Auditing의 DateTimeProvider도 변경한다.
        Instant skewed = Instant.now().plusSeconds(offset);
        org.mockito.Mockito.when(clock.instant()).thenReturn(skewed);
        auditingHandler.setDateTimeProvider(() -> java.util.Optional.of(skewed));
        try {
            Member probe = memberRepository.save(createMember("시계확인", "시계확인닉네임"));
            assertThat(probe.getCreatedAt()).isEqualTo(skewed);
            Instant transactionStart = jdbcTemplate.queryForObject(
                    "SELECT current_timestamp", java.time.OffsetDateTime.class).toInstant();

            // when: 실제 JPA INSERT가 수행되며, 전역 Auditing 설정은 그대로 유지된다.
            Notification follow = notificationRepository.saveAndFlush(
                    Notification.create(recipient, actor, null, NotificationType.FOLLOW));
            Notification pinCreated = notificationRepository.saveAndFlush(
                    Notification.create(recipient, actor, pinCreatedNotification.getPin(), NotificationType.PIN_CREATED));
            entityManager.clear();

            // then: 엔티티와 실제 저장값 모두 DB 생성 시각이며 전체 읽음에 포함된다.
            for (Long id : java.util.List.of(follow.getId(), pinCreated.getId())) {
                Instant stored = jdbcTemplate.queryForObject("SELECT created_at FROM notification WHERE id = ?",
                        java.time.OffsetDateTime.class, id).toInstant();
                assertThat(stored).isEqualTo(transactionStart);
                assertThat(notificationRepository.findById(id).orElseThrow().getCreatedAt()).isEqualTo(stored);
            }
            Instant readThrough = readService.markAllRead(recipient.getId());
            for (Long id : java.util.List.of(follow.getId(), pinCreated.getId())) {
                assertThat(jdbcTemplate.queryForObject("SELECT read_at FROM notification WHERE id = ?",
                        java.time.OffsetDateTime.class, id).toInstant()).isEqualTo(readThrough);
            }
        } finally {
            auditingHandler.setDateTimeProvider(org.springframework.data.auditing.CurrentDateTimeProvider.INSTANCE);
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {-3600, 3600})
    void 앱시계_오차는_가시성_개별읽음과_조기삭제에_영향을_주지_않는다(long offset) {
        // given
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.now().plusSeconds(offset));
        Long valid = insertFollowNotification(recipient.getId(), actor.getId(),
                timeRepository.currentTime().minus(Duration.ofDays(30)).plusSeconds(120).toString());
        Long expired = insertFollowNotification(recipient.getId(), actor.getId(),
                timeRepository.currentTime().minus(Duration.ofDays(30)).minusSeconds(120).toString());
        // when / then
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(4);
        assertThat(notificationQueryRepository.findNotifications(recipient.getId(), null, 10).data())
                .extracting(row -> row.notification().getId()).contains(valid).doesNotContain(expired);
        readService.markRead(recipient.getId(), valid);
        assertThat(catchThrowable(() -> readService.markRead(recipient.getId(), expired)))
                .isInstanceOf(NotificationException.class);
        assertThat(retention.deleteExpiredBatch()).isEqualTo(1);
        assertThat(notificationRepository.existsById(valid)).isTrue();
    }

    @Test
    void 알림_목록을_최신순_커서_페이지네이션으로_조회한다() {
        // when
        Pagination<NotificationRow> firstPage =
                notificationQueryRepository.findNotifications(recipient.getId(), null, 2);

        // then
        assertThat(firstPage.data()).hasSize(2);
        assertThat(firstPage.hasNext()).isTrue();
        assertThat(firstPage.data())
                .extracting(row -> row.notification().getId())
                .containsExactly(pinCreatedNotification.getId(), pinLikedNotification.getId());

        // when
        Pagination<NotificationRow> secondPage =
                notificationQueryRepository.findNotifications(recipient.getId(), firstPage.nextCursor(), 2);

        // then
        assertThat(secondPage.data()).hasSize(1);
        assertThat(secondPage.hasNext()).isFalse();
        assertThat(secondPage.nextCursor()).isNull();
        assertThat(secondPage.data())
                .extracting(row -> row.notification().getId())
                .containsExactly(followNotification.getId());
    }

    @Test
    void 알림에는_알림_유형과_대상_핀_존재_여부가_반영된다() {
        // when
        Pagination<NotificationRow> page =
                notificationQueryRepository.findNotifications(recipient.getId(), null, 10);

        // then
        assertThat(page.data())
                .filteredOn(row -> row.notification().getType() == NotificationType.FOLLOW)
                .extracting(row -> row.notification().getPin() != null ? row.notification().getPin().getId() : null)
                .containsExactly((Long) null);
        assertThat(page.data())
                .filteredOn(row -> row.notification().getType() == NotificationType.PIN_LIKED)
                .extracting(row -> row.notification().getPin() != null ? row.notification().getPin().getId() : null)
                .doesNotContainNull();
    }

    @Test
    void 팔로우_상태와_핀의_장소명_앨범이미지가_함께_반환된다() {
        // given
        memberFollowRepository.save(MemberFollow.create(recipient, actor));
        entityManager.flush();
        entityManager.clear();

        // when
        Pagination<NotificationRow> page =
                notificationQueryRepository.findNotifications(recipient.getId(), null, 10);

        // then
        assertThat(page.data())
                .filteredOn(row -> row.notification().getType() == NotificationType.FOLLOW)
                .allSatisfy(row -> {
                    assertThat(row.isFollowing()).isTrue();
                    assertThat(row.isFollowingViewer()).isFalse();
                });
        assertThat(page.data())
                .filteredOn(row -> row.notification().getType() == NotificationType.PIN_LIKED)
                .allSatisfy(row -> {
                    Pin pin = row.notification().getPin();
                    assertThat(pin.getPlace().getName()).isEqualTo("여의도 한강공원");
                    assertThat(pin.getPlaceTrack().getTrack().getAlbumImageUrl()).isEqualTo("album");
                });
    }

    @Test
    void 뒤에_빈_구간이_붙은_잘못된_커서는_예외가_발생한다() {
        // given
        String cursor = "2026-01-01T00:00:00Z/1/";

        // when
        Throwable thrown = catchThrowable(() ->
                notificationQueryRepository.findNotifications(recipient.getId(), cursor, 10));

        // then
        assertThat(thrown).isInstanceOfSatisfying(NotificationException.class, exception ->
                assertThat(exception.getErrorCode()).isEqualTo(GeneralErrorCode.INVALID_CURSOR));
    }

    @Test
    void id가_0인_커서는_예외가_발생한다() {
        // given
        String cursor = "2026-01-01T00:00:00Z/0";

        // when
        Throwable thrown = catchThrowable(() ->
                notificationQueryRepository.findNotifications(recipient.getId(), cursor, 10));

        // then
        assertThat(thrown).isInstanceOfSatisfying(NotificationException.class, exception ->
                assertThat(exception.getErrorCode()).isEqualTo(GeneralErrorCode.INVALID_CURSOR));
    }

    @Test
    void id가_음수인_커서는_예외가_발생한다() {
        // given
        String cursor = "2026-01-01T00:00:00Z/-1";

        // when
        Throwable thrown = catchThrowable(() ->
                notificationQueryRepository.findNotifications(recipient.getId(), cursor, 10));

        // then
        assertThat(thrown).isInstanceOfSatisfying(NotificationException.class, exception ->
                assertThat(exception.getErrorCode()).isEqualTo(GeneralErrorCode.INVALID_CURSOR));
    }

    @Test
    void 생성_시각이_같으면_id_내림차순으로_보조_정렬하고_페이지_간_누락이나_중복이_없다() {
        // given
        Member tieRecipient = memberRepository.save(createMember("동시받는이", "동시받는이닉네임"));
        String sameCreatedAt = now.minusSeconds(60).toString();
        Long tieId1 = insertFollowNotification(tieRecipient.getId(), actor.getId(), sameCreatedAt);
        Long tieId2 = insertFollowNotification(tieRecipient.getId(), actor.getId(), sameCreatedAt);
        Long tieId3 = insertFollowNotification(tieRecipient.getId(), actor.getId(), sameCreatedAt);

        // when
        Pagination<NotificationRow> firstPage =
                notificationQueryRepository.findNotifications(tieRecipient.getId(), null, 1);
        Pagination<NotificationRow> secondPage =
                notificationQueryRepository.findNotifications(tieRecipient.getId(), firstPage.nextCursor(), 1);
        Pagination<NotificationRow> thirdPage =
                notificationQueryRepository.findNotifications(tieRecipient.getId(), secondPage.nextCursor(), 1);

        // then
        assertThat(firstPage.data())
                .extracting(row -> row.notification().getId())
                .containsExactly(tieId3);
        assertThat(secondPage.data())
                .extracting(row -> row.notification().getId())
                .containsExactly(tieId2);
        assertThat(thirdPage.data())
                .extracting(row -> row.notification().getId())
                .containsExactly(tieId1);
        assertThat(thirdPage.hasNext()).isFalse();
        assertThat(thirdPage.nextCursor()).isNull();
    }

    @Test
    void 다른_회원에게_온_알림은_노출되지_않는다() {
        // when
        Pagination<NotificationRow> page =
                notificationQueryRepository.findNotifications(actor.getId(), null, 10);

        // then
        assertThat(page.data()).isEmpty();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    void 삭제된_핀을_가리키는_알림은_노출되지_않는다() {
        // given: 알림을 만든 뒤 핀이 소프트 삭제된 경우(알림 생성과 핀 삭제가 겹친 경우)
        Pin pin = pinRepository.findById(pinLikedNotification.getPin().getId()).orElseThrow();
        pin.delete();
        entityManager.flush();
        entityManager.clear();

        // when
        Pagination<NotificationRow> page =
                notificationQueryRepository.findNotifications(recipient.getId(), null, 10);

        // then
        assertThat(page.data()).extracting(row -> row.notification().getId())
                .containsExactly(followNotification.getId());
    }

    @Test
    void 주요_필터는_좋아요와_팔로우만_반환하고_핀생성은_전체에서만_유지한다() {
        // when
        var main = notificationQueryRepository.findNotifications(recipient.getId(), null, 10, NotificationCategory.MAJOR);
        var news = notificationQueryRepository.findNotifications(recipient.getId(), null, 10, NotificationCategory.SERVICE);

        // then
        assertThat(main.data()).extracting(row -> row.notification().getType())
                .containsExactly(NotificationType.PIN_LIKED, NotificationType.FOLLOW);
        assertThat(news.data()).isEmpty();
        assertThat(notificationQueryRepository.findNotifications(recipient.getId(), null, 10).data()).hasSize(3);
    }

    @Test
    void 읽음_처리는_멱등이며_다른_알림은_미읽음으로_유지한다() {
        // when
        readService.markRead(recipient.getId(), followNotification.getId());
        Instant originalReadAt = jdbcTemplate.queryForObject("SELECT read_at FROM notification WHERE id = ?",
                java.time.OffsetDateTime.class, followNotification.getId()).toInstant();
        org.mockito.Mockito.when(clock.instant()).thenReturn(now.plusSeconds(10));
        readService.markRead(recipient.getId(), followNotification.getId());
        entityManager.clear();

        // then
        assertThat(notificationRepository.findById(followNotification.getId()).orElseThrow().getReadAt()).isEqualTo(originalReadAt);
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(2);
    }

    @ParameterizedTest
    @EnumSource(value = NotificationType.class, names = {
        "PIN_SAVED", "PIN_SAVE_MILESTONE", "WELCOME", "FIRST_PIN_REMINDER", "REPORT_RESOLVED", "SUSPENSION_LIFTED"
    })
    void 신규_알림_유형을_해당_분류에서_공통_DTO로_직렬화한다(NotificationType type) {
        // given
        boolean firstSave = type == NotificationType.PIN_SAVED;
        boolean milestone = type == NotificationType.PIN_SAVE_MILESTONE;
        Pin pin = firstSave || milestone ? pinLikedNotification.getPin() : null;
        var saved = notificationRepository.saveAndFlush(
                Notification.create(recipient, firstSave ? actor : null, pin, type, milestone ? 5 : null));
        entityManager.clear();

        // when
        var category = pin == null ? NotificationCategory.SERVICE : NotificationCategory.MAJOR;
        var item = notifications.findNotifications(recipient.getId(), null, 10, category).data().stream()
                .filter(row -> row.notificationId().equals(saved.getId())).findFirst().orElseThrow();
        var json = jsonMapper.readTree(jsonMapper.writeValueAsString(item));

        // then
        assertThat(json.path("type").asText()).isEqualTo(type.name());
        assertThat(json.path("actorCount").isNull()).isTrue();
        if (firstSave) {
            assertThat(json.path("actorId").asLong()).isEqualTo(actor.getId());
            assertThat(json.path("actorNickname").asText()).isEqualTo(actor.getNickname());
        } else {
            for (String field : new String[]{"actorId", "actorNickname", "actorProfileImageUrl"}) {
                assertThat(json.path(field).isNull()).as(field).isTrue();
            }
            assertThat(json.path("isFollowing").isBoolean()).isTrue();
            assertThat(json.path("isFollowing").asBoolean()).isFalse();
            assertThat(json.path("isFollowingViewer").asBoolean()).isFalse();
        }
        if (pin == null) {
            for (String field : new String[]{"pinId", "placeName", "albumImageUrl"}) {
                assertThat(json.path(field).isNull()).as(field).isTrue();
            }
        } else {
            assertThat(json.path("pinId").asLong()).isEqualTo(pin.getId());
        }
        if (milestone) {
            assertThat(json.path("saveCount").asInt()).isEqualTo(5);
        } else {
            assertThat(json.path("saveCount").isNull()).isTrue();
        }
        var otherCategory = pin == null ? NotificationCategory.MAJOR : NotificationCategory.SERVICE;
        assertThat(notifications.findNotifications(recipient.getId(), null, 10, otherCategory).data())
                .noneMatch(row -> row.notificationId().equals(saved.getId()));
    }

    @Test
    void 행위자_없는_알림은_차단과_상관없이_조회하고_읽고_만료시_정리한다() {
        // given
        var welcome = notificationRepository.saveAndFlush(Notification.create(recipient, null, null, NotificationType.WELCOME));
        var report = notificationRepository.saveAndFlush(Notification.create(recipient, null, null, NotificationType.REPORT_RESOLVED));
        jdbcTemplate.update("INSERT INTO member_block (blocker_id, blocked_id, source) VALUES (?, ?, 'MANUAL')",
                actor.getId(), recipient.getId());
        var first = notifications.findNotifications(recipient.getId(), null, 1, NotificationCategory.ALL);
        assertThat(first.data()).hasSize(1);
        assertThat(first.hasNext()).isTrue();
        var second = notifications.findNotifications(recipient.getId(), first.nextCursor(), 1, NotificationCategory.ALL);
        assertThat(java.util.stream.Stream.concat(first.data().stream(), second.data().stream()).toList())
                .extracting(item -> item.notificationId()).containsExactlyInAnyOrder(welcome.getId(), report.getId());
        assertThat(notifications.countUnread(recipient.getId())).isEqualTo(2);

        // when / then
        readService.markRead(recipient.getId(), welcome.getId());
        assertThat(notifications.countUnread(recipient.getId())).isEqualTo(1);
        readService.markAllRead(recipient.getId());
        assertThat(notifications.countUnread(recipient.getId())).isZero();
        jdbcTemplate.update("UPDATE notification SET created_at = clock_timestamp() - interval '31 days' WHERE id = ?",
                welcome.getId());
        assertThat(notifications.findNotifications(recipient.getId(), null, 10, NotificationCategory.SERVICE).data())
                .extracting(item -> item.notificationId()).containsExactly(report.getId());
        assertThat(retention.deleteExpiredBatch()).isPositive();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM notification WHERE id = ?", Long.class, welcome.getId()))
                .isZero();
    }

    @ParameterizedTest
    @CsvSource({
        "PIN_SAVED,false,true,", "WELCOME,true,false,", "WELCOME,false,true,", "WELCOME,false,false,5",
        "PIN_SAVE_MILESTONE,false,true,", "PIN_SAVE_MILESTONE,false,true,1", "PIN_SAVE_MILESTONE,false,false,5",
        "SUSPENSION,false,false,", "NIGHT_DIGEST,false,false,"
    })
    void DB가_유형에_맞지_않는_행위자_PIN_저장인원을_거부한다(String type, boolean withActor,
                                                            boolean withPin, Integer saveCount) {
        // when / then
        assertThat(catchThrowable(() -> jdbcTemplate.update("""
                INSERT INTO notification (recipient_id, actor_id, pin_id, type, save_count)
                VALUES (?, ?, ?, ?, ?)
                """, recipient.getId(), withActor ? actor.getId() : null,
                withPin ? pinLikedNotification.getPin().getId() : null, type, saveCount)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 타인의_알림과_없는_알림은_읽을_수_없다() {
        // when / then
        assertThat(catchThrowable(() -> readService.markRead(actor.getId(), followNotification.getId())))
                .isInstanceOf(NotificationException.class);
        assertThat(catchThrowable(() -> readService.markRead(recipient.getId(), Long.MAX_VALUE)))
                .isInstanceOf(NotificationException.class);
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(3);
    }

    @Test
    void 회수된_알림은_목록과_집계_읽음처리에서_제외한다() {
        // given
        jdbcTemplate.update("UPDATE notification SET withdrawn_at = now(), withdrawal_reason = 'UNFOLLOW' WHERE id = ?", followNotification.getId());

        // when / then
        assertThat(notificationQueryRepository.findNotifications(recipient.getId(), null, 10).data()).hasSize(2);
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(2);
        assertThat(catchThrowable(() -> readService.markRead(recipient.getId(), followNotification.getId())))
                .isInstanceOf(NotificationException.class);
        readService.markAllRead(recipient.getId());
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT read_at IS NULL FROM notification WHERE id = ?", Boolean.class, followNotification.getId())).isTrue();
    }

    @Test
    void 차단과_신고숨김은_목록_미읽음_전체읽음에_같이_적용한다() {
        // given
        jdbcTemplate.update("UPDATE pin SET report_count = 10 WHERE id = ?", pinLikedNotification.getPin().getId());
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(1);
        assertThat(notificationQueryRepository.findNotifications(recipient.getId(), null, 10).data()).hasSize(1);
        jdbcTemplate.update("INSERT INTO member_block (blocker_id, blocked_id, source) VALUES (?, ?, 'MANUAL')", actor.getId(), recipient.getId());

        // when
        readService.markAllRead(recipient.getId());

        // then
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isZero();
        assertThat(notificationQueryRepository.findNotifications(recipient.getId(), null, 10).data()).isEmpty();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM notification WHERE recipient_id = ? AND read_at IS NULL", Integer.class, recipient.getId())).isEqualTo(3);
    }

    @Test
    void 전체읽음은_본인의_보이는_알림만_멱등으로_처리한다() {
        // given
        Notification other = notificationRepository.saveAndFlush(Notification.create(actor, recipient, null, NotificationType.FOLLOW));

        // when
        readService.markAllRead(recipient.getId());
        readService.markAllRead(recipient.getId());

        // then
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isZero();
        entityManager.clear();
        assertThat(notificationRepository.findById(other.getId()).orElseThrow().isRead()).isFalse();
        assertThat(notificationQueryRepository.findNotifications(recipient.getId(), null, 10).data())
                .allSatisfy(row -> assertThat(row.notification().isRead()).isTrue());
    }

    @Test
    void 좋아요_묶음은_행위자_수와_무관하게_한건으로_센다() {
        // given
        jdbcTemplate.update("UPDATE notification SET actor_count = 5 WHERE id = ?", pinLikedNotification.getId());

        // then
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(3);
    }

    @Test
    void 생성후_30일_경계는_목록_집계_읽음_정리에_동일하게_적용한다() {
        // given
        now = timeRepository.currentTime();
        org.mockito.Mockito.doReturn(now).when(timeRepository).currentTime();
        Instant cutoff = now.minus(Duration.ofDays(30));
        Long expired = insertFollowNotification(recipient.getId(), actor.getId(), cutoff.toString());
        Long valid = insertFollowNotification(recipient.getId(), actor.getId(), cutoff.plusNanos(1000).toString());

        // when / then
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(4);
        assertThat(notificationQueryRepository.findNotifications(recipient.getId(), null, 10).data())
                .extracting(row -> row.notification().getId()).contains(valid).doesNotContain(expired);
        assertThat(catchThrowable(() -> readService.markRead(recipient.getId(), expired))).isInstanceOf(NotificationException.class);
        readService.markAllRead(recipient.getId());
        assertThat(jdbcTemplate.queryForObject("SELECT read_at IS NULL FROM notification WHERE id = ?", Boolean.class, expired)).isTrue();
        assertThat(retention.deleteExpiredBatch()).isEqualTo(1);
        entityManager.clear();
        assertThat(notificationRepository.existsById(expired)).isFalse();
        assertThat(notificationRepository.existsById(valid)).isTrue();
    }

    @Test
    void 만료정리는_100건으로_제한하고_다음_실행에서_이어간다() {
        // given
        jdbcTemplate.update("""
                INSERT INTO notification (recipient_id, actor_id, type, created_at, updated_at)
                SELECT ?, ?, 'FOLLOW', ?::timestamptz, ?::timestamptz FROM generate_series(1, 101)
                """, recipient.getId(), actor.getId(), now.minus(Duration.ofDays(31)).toString(), now.toString());

        // when / then
        assertThat(retention.deleteExpiredBatch()).isEqualTo(100);
        assertThat(retention.deleteExpiredBatch()).isEqualTo(1);
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(3);
    }

    @Test
    void 알림_삭제는_푸시상태와_재팔로우_억제이력을_보존한다() {
        // given
        Long expired = insertFollowNotification(recipient.getId(), actor.getId(), now.minus(Duration.ofDays(31)).toString());
        Long outbox = jdbcTemplate.queryForObject("""
                INSERT INTO notification_push_outbox (recipient_id, actor_id, notification_id, type,
                    event_id, deduplication_key, available_at, expires_at, status, created_at, updated_at)
                VALUES (?, ?, ?, 'FOLLOW', ?, ?, now(), now() + interval '1 day', 'PENDING', now(), now()) RETURNING id
                """, Long.class, recipient.getId(), actor.getId(), expired, UUID.randomUUID(), UUID.randomUUID().toString());
        jdbcTemplate.update("""
                INSERT INTO notification_push_delivery (outbox_id, session_id, registration_version, status, attempts, next_attempt_at)
                VALUES (?, ?, ?, 'SENDING', 1, now())
                """, outbox, UUID.randomUUID(), UUID.randomUUID());
        jdbcTemplate.update("INSERT INTO notification_follow_history (recipient_id, actor_id, notification_id, unfollowed_at) VALUES (?, ?, ?, now())",
                recipient.getId(), actor.getId(), expired);
        jdbcTemplate.update("INSERT INTO notification_like_contribution (notification_id, actor_id, occurred_at) VALUES (?, ?, now())", expired, actor.getId());

        // when
        retention.deleteExpiredBatch();

        // then
        assertThat(jdbcTemplate.queryForObject("SELECT notification_id IS NULL AND status = 'PENDING' FROM notification_push_outbox WHERE id = ?", Boolean.class, outbox)).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM notification_push_delivery WHERE outbox_id = ?", String.class, outbox)).isEqualTo("SENDING");
        assertThat(jdbcTemplate.queryForObject("SELECT notification_id IS NULL AND unfollowed_at IS NOT NULL FROM notification_follow_history WHERE recipient_id = ? AND actor_id = ?", Boolean.class, recipient.getId(), actor.getId())).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM notification_like_contribution WHERE notification_id = ?", Integer.class, expired)).isZero();
    }

    @Test
    void 미읽음수는_99를_넘어도_실제_개수를_반환한다() {
        // given
        jdbcTemplate.update("""
                INSERT INTO notification (recipient_id, actor_id, type)
                SELECT ?, ?, 'FOLLOW' FROM generate_series(1, 100)
                """, recipient.getId(), actor.getId());

        // when / then
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(103);
    }

    @Test
    void 주요_필터에서도_커서_페이지가_누락없이_이어진다() {
        // when
        var first = notificationQueryRepository.findNotifications(recipient.getId(), null, 1, NotificationCategory.MAJOR);
        var second = notificationQueryRepository.findNotifications(recipient.getId(), first.nextCursor(), 1, NotificationCategory.MAJOR);

        // then
        assertThat(first.data()).extracting(row -> row.notification().getId()).containsExactly(pinLikedNotification.getId());
        assertThat(second.data()).extracting(row -> row.notification().getId()).containsExactly(followNotification.getId());
        assertThat(second.hasNext()).isFalse();
    }

    @Test
    void 읽음처리는_Outbox와_Delivery의_상태를_변경하지_않는다() {
        // given
        Long outbox = jdbcTemplate.queryForObject("""
                INSERT INTO notification_push_outbox (recipient_id, actor_id, notification_id, type,
                    event_id, deduplication_key, available_at, expires_at, status, created_at, updated_at)
                VALUES (?, ?, ?, 'FOLLOW', ?, ?, now(), now() + interval '1 day', 'PENDING', now(), now()) RETURNING id
                """, Long.class, recipient.getId(), actor.getId(), followNotification.getId(), UUID.randomUUID(), UUID.randomUUID().toString());
        jdbcTemplate.update("""
                INSERT INTO notification_push_delivery (outbox_id, session_id, registration_version, status, attempts, next_attempt_at)
                VALUES (?, ?, ?, 'RETRY', 1, now())
                """, outbox, UUID.randomUUID(), UUID.randomUUID());

        // when
        readService.markRead(recipient.getId(), followNotification.getId());
        readService.markAllRead(recipient.getId());

        // then
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM notification_push_outbox WHERE id = ?", String.class, outbox)).isEqualTo("PENDING");
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM notification_push_delivery WHERE outbox_id = ?", String.class, outbox)).isEqualTo("RETRY");
    }

    @Test
    void 전체읽음은_readThrough_이후에_생성된_알림을_읽지_않는다() {
        // given
        Instant before = databaseTime();
        Long later = insertFollowNotification(recipient.getId(), actor.getId(), before.plus(Duration.ofDays(1)).toString());

        // when
        Instant readThrough = readService.markAllRead(recipient.getId());

        // then
        assertThat(readThrough).isBetween(before, databaseTime());
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT read_at IS NULL FROM notification WHERE id = ?", Boolean.class, later)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(longs = {-3600, 3600})
    void 앱시계가_빠르거나_느려도_DB기준_readThrough와_실제_읽음시각이_일치한다(long appOffsetSeconds) {
        // given
        jdbcTemplate.update("UPDATE notification SET read_at = clock_timestamp() WHERE id = ?", followNotification.getId());
        Instant previousRead = readAt(followNotification.getId());
        Instant before = databaseTime();
        Long later = insertFollowNotification(recipient.getId(), actor.getId(), before.plus(Duration.ofMinutes(30)).toString());
        org.mockito.Mockito.when(clock.instant()).thenReturn(before.plusSeconds(appOffsetSeconds));

        // when
        Instant readThrough = readService.markAllRead(recipient.getId());

        // then
        assertThat(readThrough).isBetween(before, databaseTime());
        assertThat(readAt(pinLikedNotification.getId())).isEqualTo(readThrough);
        assertThat(readAt(pinCreatedNotification.getId())).isEqualTo(readThrough);
        assertThat(readAt(followNotification.getId())).isEqualTo(previousRead);
        assertThat(readAt(later)).isNull();
        assertThat(notificationQueryRepository.countUnread(recipient.getId())).isEqualTo(1);
    }

    @Test
    void 전체읽음_쿼리는_DB기준_이전과_동일시각을_포함하고_직후는_제외한다() {
        // given
        Instant criterion = databaseTime();
        Long before = insertFollowNotification(recipient.getId(), actor.getId(), criterion.minusNanos(1000).toString());
        Long equal = insertFollowNotification(recipient.getId(), actor.getId(), criterion.toString());
        Long after = insertFollowNotification(recipient.getId(), actor.getId(), criterion.plusNanos(1000).toString());

        // when
        readRepository.markAllRead(recipient.getId(), criterion, criterion.minus(Duration.ofDays(30)));

        // then
        assertThat(readAt(before)).isEqualTo(criterion);
        assertThat(readAt(equal)).isEqualTo(criterion);
        assertThat(readAt(after)).isNull();
    }

    private Instant databaseTime() {
        return jdbcTemplate.queryForObject("SELECT clock_timestamp()", java.time.OffsetDateTime.class).toInstant();
    }

    private Instant readAt(Long notificationId) {
        var value = jdbcTemplate.queryForObject("SELECT read_at FROM notification WHERE id = ?", java.time.OffsetDateTime.class, notificationId);
        return value == null ? null : value.toInstant();
    }

    private Member createMember(String name, String nickname) {
        return Member.builder()
                .name(name)
                .nickname(nickname)
                .introduction("안녕하세요")
                .build();
    }

    private Long insertFollowNotification(Long recipientId, Long actorId, String createdAt) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO notification (recipient_id, actor_id, pin_id, type, created_at, updated_at)
                VALUES (?, ?, NULL, 'FOLLOW', ?::timestamptz, ?::timestamptz)
                RETURNING id
                """, Long.class, recipientId, actorId, createdAt, createdAt);
    }
}
