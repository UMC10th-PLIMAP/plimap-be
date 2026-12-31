# PLIMAP ERD

> 위치 기반 음악 공유 서비스 데이터베이스 설계서
>
> v0.33.0 | 2026-12-30

---

## 테이블 목록

| 도메인 | 테이블 | 설명 |
|---|---|---|
| **member** | member | 회원 프로필·권한·상태·대표곡 |
|  | member_follow | 회원 간 팔로우 |
|  | member_block | 회원 간 차단 |
|  | social_account | 소셜 로그인 계정 |
|  | withdrawn_ban | 탈퇴 회원 재가입 제한 기록 |
|  | terms | 약관 버전 |
|  | member_terms_agreement | 회원별 약관 동의 이력 |
|  | member_genre | 회원별 선호 장르와 표시 순서 |
| **place** | place | 장소 정보·PostGIS 위치·최초 PIN |
|  | place_search_history | 회원별 최근 선택 장소와 위치 |
|  | place_bookmark | 회원별 장소 북마크 |
| **track** | track | 곡 메타데이터와 지정 장르 |
|  | track_itunes_link | 곡과 iTunes 곡 ID 연결 |
|  | genre | 장르 목록 |
|  | genre_mapping | iTunes 장르와 플리맵 장르 매핑 |
|  | place_track | 장소별 곡과 공개 PIN·하트 수 |
|  | place_track_like | 장소별 곡에 누른 하트 |
| **home** | weekly_track_ranking_snapshot | 기준일별 주간 곡 랭킹 |
|  | weekly_track_ranking_item | 순위별 곡·PIN 수·장소 수·대표 지역·재생 구간 |
|  | ranking_excluded_track | 주간 랭킹 제외 곡 |
|  | magazine_post | 매거진 게시물과 노출 여부 |
|  | magazine_sync_state | 매거진 동기화 시각·결과 |
| **todaysong** | today_song | 회원별 오늘의 곡·재생 구간·기분·게시 상태 |
|  | today_song_reaction | 회원별 오늘의 곡 반응과 최초 반응·변경 시각 |
|  | today_song_reaction_notice | 곡별 반응 알림의 마지막 판정 단계와 다음 묶음 판정 시각 |
|  | today_song_view | 조회자별 오늘의 곡 최근 읽음 시각 |
|  | emotion_emoji | 기분 이모지 ID·표시 이름·이미지 URL·순서·활성 상태 |
|  | emotion_keyword | 기분 이모지별 검색 키워드·가중치·설명 |
| **pin** | pin | 장소별 곡에 등록한 PIN과 공개 여부 |
|  | tag | PIN 소개 태그 목록 |
|  | pin_tag | PIN과 태그 연결 |
|  | pin_like | PIN에 누른 따봉 |
|  | pin_save_milestone | PIN별 저장 단계 도달 기록 |
|  | pin_daily_count | 일별 PIN 등록 수 |
| **report** | report | 회원·PIN 신고와 검토 여부 |
| **notification** | notification | 회원별 인앱 알림 |
|  | notification_settings | 회원별 알림 수신 설정 |
|  | notification_like_contribution | 좋아요 묶음 알림에 포함된 회원과 시각 |
|  | notification_follow_history | 팔로우 알림과 언팔로우·차단 시각 |
|  | notification_onboarding | 온보딩 후 첫 PIN 안내 예정·처리 시각 |
|  | notification_first_pin | 첫 PIN 등록 회원 |
|  | notification_report_resolution | 신고별 처리 결과 알림 기록 |
|  | notification_suspension_episode | 회원별 정지·해제 알림 이력 |
|  | fcm_session | 회원별 FCM 세션 |
|  | device_token | 기기별 푸시 토큰과 등록 버전 |
|  | notification_push_outbox | 푸시 발송 후보와 야간 묶음 |
|  | notification_push_delivery | 발송 후보별 기기 전송 상태 |
|  | notification_push_admission | 회원별 일일 발송 한도 사용 이력 |
|  | notification_push_pin_gate | 회원·PIN별 다음 발송 가능 시각 |
| **inquiry** | inquiry | 회원·비회원 문의 |
| **admin** | admin_action_log | 관리자 작업 이력 |
|  | penalty_history | 회원별 PIN·프로필 벌점과 제재 이력 |
|  | member_withdrawal_record | 탈퇴 사유와 시각 |

---

## ERD 관계도

```text
member
   ├── 1:N ─ member_follow (follower_id, following_id)
   ├── 1:N ─ member_block (blocker_id, blocked_id)
   ├── 1:N ─ social_account
   ├── 1:N ─ member_terms_agreement ─── N:1 ─ terms
   ├── 1:N ─ member_genre ─── N:1 ─ genre
   ├── N:1 ─ track (representative_track_id, 선택)
   ├── 1:N ─ place_search_history ─── N:1 ─ place (선택)
   ├── 1:N ─ place_bookmark ─── N:1 ─ place
   ├── 1:N ─ today_song ─── N:1 ─ track
   ├── 1:N ─ today_song_reaction ─── N:1 ─ today_song
   ├── 1:N ─ today_song_view (viewer_id) ─── N:1 ─ today_song
   ├── 1:N ─ report (reporter_member_id, reported_member_id 선택)
   ├── 1:N ─ inquiry (member_id, 선택)
   └── 1:N ─ penalty_history

emotion_emoji
   ├── 1:N ─ emotion_keyword
   └── 1:N ─ today_song (mood_emoji_id)

genre
   ├── 1:N ─ genre_mapping (genre_id 선택)
   └── 1:N ─ track (genre_override_id 선택)
track
   ├── 1:N ─ track_itunes_link
   ├── 1:N ─ weekly_track_ranking_item ─── N:1 ─ weekly_track_ranking_snapshot
   └── 1:0..1 ─ ranking_excluded_track

place
   ├── 1:N ─ place_track ─── N:1 ─ track
   └── 0..1:0..1 ─ pin (first_pin_id)
place_track
   ├── 1:N ─ place_track_like ─── N:1 ─ member
   └── 1:N ─ pin (place_track_id, place_id) ─── N:1 ─ member
pin
   ├── 1:N ─ pin_tag ─── N:1 ─ tag
   ├── 1:N ─ pin_like ─── N:1 ─ member
   ├── 1:N ─ pin_save_milestone
   └── 1:N ─ report (reported_pin_id 선택)

member
   ├── 1:0..1 ─ notification_settings
   ├── 1:0..1 ─ notification_onboarding
   ├── 1:0..1 ─ notification_first_pin
   ├── 1:N ─ notification_suspension_episode
   ├── 1:N ─ notification (recipient_id, actor_id 선택) ─── N:1 ─ pin (선택)
   ├── 1:N ─ notification_follow_history (recipient_id, actor_id) ─── N:1 ─ notification (선택)
   ├── 1:N ─ notification_like_contribution ─── N:1 ─ notification
   ├── 1:N ─ fcm_session
   ├── 1:N ─ device_token ─── 0..1:0..1 ─ fcm_session (fcm_session_id, member_id)
   ├── 1:N ─ notification_push_admission
   ├── 1:N ─ notification_push_pin_gate
   └── 1:N ─ notification_push_outbox (recipient_id, actor_id 선택)
notification_push_outbox
   ├── N:1 ─ notification (선택)
   ├── N:1 ─ pin (선택)
   ├── 1:N ─ notification_push_outbox (digest_parent_id 선택)
   └── 1:N ─ notification_push_delivery

독립 테이블 (외래키 없음)
   withdrawn_ban, member_withdrawal_record, admin_action_log, pin_daily_count,
   magazine_post, magazine_sync_state, notification_report_resolution
```

---

## ENUM 정의

| Enum | 저장 컬럼 | 값 |
|---|---|---|
| `MemberStatus` | `member.status` | ACTIVE, SUSPENDED, WITHDRAWN |
| `MemberRole` | `member.role` | USER, ADMIN, TESTER |
| `AuthProvider` | `social_account.provider`, `withdrawn_ban.provider` | KAKAO, GOOGLE, APPLE |
| `WithdrawnBanReason` | `withdrawn_ban.reason` | VOLUNTARY, PENALTY |
| `TermsType` | `terms.type` | SERVICE, PRIVACY, LOCATION, MARKETING |
| `PlaceSource` | `place.source` | PLACE_SEARCH, ADDRESS_SEARCH, MAP_SELECTION |
| `MagazineSyncStatus` | `magazine_sync_state.last_status` | SUCCESS, FAILED |
| `TodaySongStatus` | `today_song.status` | ACTIVE, ARCHIVED, DELETED |
| `ReactionEmoji` | `today_song_reaction.reaction_emoji_id` | HOT_FACE, HUNDRED, FIRE, HEART, THUMBS_UP, PARTYING_FACE, SLIGHTLY_SMILING_FACE |
| `ReportCategory` | `report.category` | PERSONAL_INFORMATION_EXPOSURE, OBSCENE_OR_HARMFUL, ABUSE_OR_HATE_SPEECH, COMMERCIAL_OR_PROMOTIONAL, OTHER |
| `MoodSelectionSource` | `today_song.selected_via` | GRID, SEARCH (선택 정보 생략 시 NULL) |
| `NotificationType` | `notification.type` | FOLLOW, PIN_CREATED, PIN_LIKED, PIN_SAVED, PIN_SAVE_MILESTONE, TODAY_SONG_REACTION, WELCOME, FIRST_PIN_REMINDER, REPORT_RESOLVED, SUSPENSION_LIFTED |
| `NotificationChannelPolicy` | `notification_push_outbox.type` | PIN_CREATED, PIN_LIKED, PIN_SAVED, PIN_SAVE_MILESTONE, TODAY_SONG_REACTION, FOLLOW, WELCOME, FIRST_PIN_REMINDER, REPORT_RESOLVED, SUSPENSION_LIFTED, SUSPENSION, NIGHT_DIGEST |
| `PushOutboxStatus` | `notification_push_outbox.status` | PENDING, CANCELLED, COMPLETED, EXPIRED |
| `InquiryCategory` | `inquiry.category` | ACCOUNT_SUSPENSION_OR_WITHDRAWAL, LOGIN_AUTH_ERROR, PIN_REGISTRATION_OR_PLAYBACK_ERROR, REPORT_SANCTION_APPEAL, APP_BUG_OR_ERROR, OTHER |
| `AdminAction` | `admin_action_log.action` | PIN_REPORT_DISMISS, PIN_PENALTY, PROFILE_REPORT_DISMISS, PROFILE_PENALTY, NICKNAME_REGENERATE, MEMBER_INTERNAL_CHANGE, MEMBER_EMAIL_VIEW, ADMIN_LOGIN, RANKING_TRACK_EXCLUDE, RANKING_TRACK_INCLUDE, GENRE_MAPPING_CHANGE, TRACK_GENRE_OVERRIDE, TRACK_VIDEO_CHANGE, TRACK_PLAYBACK_FAILURE_CLEAR, MAGAZINE_VISIBILITY, MAGAZINE_SYNC |
| `AdminActionTargetType` | `admin_action_log.target_type` | PIN, MEMBER, TRACK, GENRE_MAPPING, MAGAZINE_POST |
| `PenaltyTargetType` | `penalty_history.target_type` | PIN, PROFILE |
| `PenaltySanction` | `penalty_history.sanction` | SUSPEND_1D, SUSPEND_3D, SUSPEND_5D, AUTO_WITHDRAW, PERMANENT_WITHDRAW |

---

## PostgreSQL DDL

~~~sql
-- ============================================
-- PLIMAP Database Schema (PostgreSQL)
-- ============================================

CREATE EXTENSION IF NOT EXISTS postgis;

-- ============================================
-- 1. MEMBER
-- ============================================

CREATE TABLE member
(
    id                       BIGINT GENERATED BY DEFAULT AS IDENTITY,
    nickname                 VARCHAR(30),
    name                     VARCHAR(7),
    introduction             VARCHAR(100),
    profile_image_object_key VARCHAR(500),
    status                   VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    onboarding_completed_at  TIMESTAMPTZ,
    penalty_point            INTEGER     NOT NULL DEFAULT 0,
    suspended_until          TIMESTAMPTZ,
    role                     VARCHAR(20) NOT NULL DEFAULT 'USER',
    report_count             INTEGER     NOT NULL DEFAULT 0,
    last_penalty_category    TEXT,
    last_penalty_detail      TEXT,
    last_penalty_period      TEXT,
    is_internal              BOOLEAN     NOT NULL DEFAULT FALSE,
    last_active_at           TIMESTAMPTZ,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at               TIMESTAMPTZ,
    representative_track_id  BIGINT,
    CONSTRAINT pk_member PRIMARY KEY (id),
    CONSTRAINT chk_member_nickname_length
        CHECK (nickname IS NULL OR char_length(nickname) BETWEEN 2 AND 30),
    CONSTRAINT chk_member_nickname_format
        CHECK (nickname IS NULL OR nickname ~ '^[가-힣A-Za-z0-9]+$'),
    CONSTRAINT chk_member_name_length
        CHECK (name IS NULL OR char_length(name) BETWEEN 2 AND 7),
    CONSTRAINT chk_member_name_format
        CHECK (name IS NULL OR name ~ '^[가-힣A-Za-z0-9]+$'),
    CONSTRAINT chk_member_status
        CHECK (status IN ('ACTIVE', 'SUSPENDED', 'WITHDRAWN')),
    CONSTRAINT chk_member_onboarding
        CHECK (onboarding_completed_at IS NULL OR nickname IS NOT NULL),
    CONSTRAINT chk_member_penalty_point
        CHECK (penalty_point >= 0),
    CONSTRAINT chk_member_suspended_until_status
        CHECK (suspended_until IS NULL OR status = 'SUSPENDED'),
    CONSTRAINT chk_member_role
        CHECK (role IN ('USER', 'ADMIN', 'TESTER')),
    CONSTRAINT chk_member_report_count
        CHECK (report_count >= 0),
    CONSTRAINT chk_member_last_penalty_category
        CHECK (
            last_penalty_category IS NULL OR last_penalty_category IN (
                'PERSONAL_INFORMATION_EXPOSURE',
                'OBSCENE_OR_HARMFUL',
                'ABUSE_OR_HATE_SPEECH',
                'COMMERCIAL_OR_PROMOTIONAL',
                'OTHER'
            )
        ),
    CONSTRAINT chk_member_last_penalty_detail
        CHECK (
            (last_penalty_category = 'OTHER' AND last_penalty_detail IS NOT NULL AND last_penalty_detail ~ '[^[:space:]]')
            OR (last_penalty_category IS DISTINCT FROM 'OTHER' AND last_penalty_detail IS NULL)
        ),
    CONSTRAINT chk_member_last_penalty_period
        CHECK (
            last_penalty_period IS NULL OR last_penalty_period IN (
                'ONE_DAY',
                'THREE_DAYS',
                'FIVE_DAYS',
                'PERMANENT'
            )
        )
);

CREATE UNIQUE INDEX uk_member_nickname_ci
    ON member (lower(nickname))
    WHERE nickname IS NOT NULL AND deleted_at IS NULL;

CREATE TABLE member_follow
(
    follower_id  BIGINT      NOT NULL,
    following_id BIGINT      NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    notification_event_id UUID,
    notification_event_at TIMESTAMPTZ,
    CONSTRAINT pk_member_follow PRIMARY KEY (follower_id, following_id),
    CONSTRAINT fk_member_follow_follower
        FOREIGN KEY (follower_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_member_follow_following
        FOREIGN KEY (following_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT chk_member_follow_self
        CHECK (follower_id <> following_id)
);

CREATE INDEX idx_member_follow_following_id ON member_follow (following_id);

CREATE TABLE member_block
(
    blocker_id BIGINT      NOT NULL,
    blocked_id BIGINT      NOT NULL,
    source     VARCHAR(10) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_member_block PRIMARY KEY (blocker_id, blocked_id),
    CONSTRAINT fk_member_block_blocker
        FOREIGN KEY (blocker_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_member_block_blocked
        FOREIGN KEY (blocked_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT chk_member_block_self CHECK (blocker_id <> blocked_id),
    CONSTRAINT chk_member_block_source CHECK (source IN ('MANUAL', 'REPORT'))
);

CREATE INDEX idx_member_block_blocked_id ON member_block (blocked_id, blocker_id);

CREATE TABLE social_account
(
    id               BIGINT GENERATED BY DEFAULT AS IDENTITY,
    member_id        BIGINT       NOT NULL,
    provider         VARCHAR(20)  NOT NULL,
    provider_subject VARCHAR(255) NOT NULL,
    email            VARCHAR(320),
    encrypted_refresh_token TEXT,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_social_account PRIMARY KEY (id),
    CONSTRAINT uk_social_account_provider_subject
        UNIQUE (provider, provider_subject),
    CONSTRAINT uk_social_account_member_provider
        UNIQUE (member_id, provider),
    CONSTRAINT fk_social_account_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT chk_social_account_provider
        CHECK (provider IN ('KAKAO', 'GOOGLE', 'APPLE'))
);

CREATE INDEX idx_social_account_member
    ON social_account (member_id);

CREATE TABLE withdrawn_ban
(
    provider     VARCHAR(20) NOT NULL,
    subject_hash VARCHAR(64) NOT NULL,
    reason       VARCHAR(20) NOT NULL,
    banned_at    TIMESTAMPTZ NOT NULL,
    expires_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_withdrawn_ban PRIMARY KEY (provider, subject_hash),
    CONSTRAINT chk_withdrawn_ban_provider CHECK (provider IN ('KAKAO', 'GOOGLE', 'APPLE')),
    CONSTRAINT chk_withdrawn_ban_reason CHECK (reason IN ('VOLUNTARY', 'PENALTY'))
);

CREATE INDEX idx_withdrawn_ban_expires_at ON withdrawn_ban (expires_at);

CREATE TABLE terms
(
    id           BIGINT GENERATED BY DEFAULT AS IDENTITY,
    type         VARCHAR(20)  NOT NULL,
    version      VARCHAR(20)  NOT NULL,
    title        VARCHAR(200) NOT NULL,
    content      TEXT         NOT NULL,
    is_required  BOOLEAN      NOT NULL DEFAULT TRUE,
    is_active    BOOLEAN      NOT NULL DEFAULT TRUE,
    effective_at TIMESTAMPTZ  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_terms PRIMARY KEY (id),
    CONSTRAINT uk_terms_type_version UNIQUE (type, version),
    CONSTRAINT chk_terms_type CHECK (type IN ('SERVICE', 'PRIVACY', 'LOCATION', 'MARKETING'))
);

CREATE INDEX idx_terms_active
    ON terms (type, is_active, effective_at DESC);

CREATE TABLE member_terms_agreement
(
    member_id    BIGINT      NOT NULL,
    terms_id     BIGINT      NOT NULL,
    agreed       BOOLEAN     NOT NULL,
    agreed_at    TIMESTAMPTZ,
    withdrawn_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_member_terms_agreement PRIMARY KEY (member_id, terms_id),
    CONSTRAINT fk_member_terms_agreement_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_member_terms_agreement_terms
        FOREIGN KEY (terms_id) REFERENCES terms (id) ON DELETE RESTRICT,
    CONSTRAINT chk_member_terms_agreed_at
        CHECK (agreed = FALSE OR agreed_at IS NOT NULL)
);

CREATE INDEX idx_member_terms_agreement_terms
    ON member_terms_agreement (terms_id);

-- ============================================
-- 2. PLACE
-- ============================================

CREATE TABLE place
(
    id                BIGINT GENERATED BY DEFAULT AS IDENTITY,
    name              VARCHAR(100) NOT NULL,
    category          VARCHAR(100),
    address           VARCHAR(255) NOT NULL,
    road_address      VARCHAR(255),
    administrative_region_code VARCHAR(20),
    sido              VARCHAR(100),
    sigungu           VARCHAR(100),
    eup_myeon_dong    VARCHAR(100),
    place_provider    VARCHAR(30),
    provider_place_id VARCHAR(255),
    normalized_address VARCHAR(255),
    source            VARCHAR(20)  NOT NULL,
    location          GEOGRAPHY(POINT, 4326) NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at        TIMESTAMPTZ,
    first_pin_state VARCHAR(16) NOT NULL DEFAULT 'UNREGISTERED',
    first_pin_id    BIGINT,
    CONSTRAINT ck_place_first_pin_state CHECK (
        (first_pin_state = 'ACTIVE' AND first_pin_id IS NOT NULL)
        OR (first_pin_state IN ('LEGACY_PENDING', 'UNREGISTERED', 'DISABLED') AND first_pin_id IS NULL)
    ),
    CONSTRAINT pk_place PRIMARY KEY (id),
    CONSTRAINT chk_place_source
        CHECK (source IN ('PLACE_SEARCH', 'ADDRESS_SEARCH', 'MAP_SELECTION')),
    CONSTRAINT chk_place_location_not_empty
        CHECK (NOT ST_IsEmpty(location::geometry)),
    CONSTRAINT chk_place_provider
        CHECK (
            (
                source = 'PLACE_SEARCH'
                AND place_provider IS NOT NULL
                AND provider_place_id IS NOT NULL
            )
            OR (
                source = 'ADDRESS_SEARCH'
                AND place_provider = 'KAKAO'
                AND provider_place_id IS NULL
            )
            OR (
                source = 'MAP_SELECTION'
                AND place_provider IS NULL
                AND provider_place_id IS NULL
            )
        ),
    CONSTRAINT chk_place_normalized_address
        CHECK (
            (source = 'ADDRESS_SEARCH' AND normalized_address IS NOT NULL)
            OR (source <> 'ADDRESS_SEARCH' AND normalized_address IS NULL)
        ),
    CONSTRAINT chk_place_address_search_category
        CHECK (source <> 'ADDRESS_SEARCH' OR category IS NULL)
);

CREATE UNIQUE INDEX uk_place_provider_id
    ON place (place_provider, provider_place_id)
    WHERE place_provider IS NOT NULL
      AND provider_place_id IS NOT NULL
      AND deleted_at IS NULL;

CREATE INDEX idx_place_location_gist
    ON place USING GIST (location)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_place_name_ci
    ON place (lower(name))
    WHERE deleted_at IS NULL;

CREATE INDEX idx_place_active_administrative_region_code
    ON place (administrative_region_code)
    WHERE deleted_at IS NULL
      AND administrative_region_code IS NOT NULL;

CREATE UNIQUE INDEX uk_place_active_address_search_normalized_address
    ON place (normalized_address)
    WHERE source = 'ADDRESS_SEARCH'
      AND deleted_at IS NULL;

CREATE UNIQUE INDEX uk_place_first_pin ON place (first_pin_id) WHERE first_pin_id IS NOT NULL;

CREATE TABLE place_bookmark
(
    place_id   BIGINT      NOT NULL,
    member_id  BIGINT      NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_place_bookmark PRIMARY KEY (place_id, member_id),
    CONSTRAINT fk_place_bookmark_place
        FOREIGN KEY (place_id) REFERENCES place (id) ON DELETE CASCADE,
    CONSTRAINT fk_place_bookmark_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_place_bookmark_member
    ON place_bookmark (member_id, created_at DESC);

CREATE TABLE place_search_history
(
    id                BIGINT GENERATED BY DEFAULT AS IDENTITY,
    member_id         BIGINT       NOT NULL,
    place_id          BIGINT,
    place_provider    VARCHAR(30),
    provider_place_id VARCHAR(255),
    place_name        VARCHAR(100) NOT NULL,
    category          VARCHAR(100),
    address           VARCHAR(255) NOT NULL,
    location          GEOGRAPHY(POINT, 4326) NOT NULL,
    selected_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_place_search_history PRIMARY KEY (id),
    CONSTRAINT fk_place_search_history_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_place_search_history_place
        FOREIGN KEY (place_id) REFERENCES place (id) ON DELETE CASCADE,
    CONSTRAINT chk_place_search_history_target
        CHECK (
            place_id IS NOT NULL
            OR (
                place_provider IS NOT NULL
                AND provider_place_id IS NOT NULL
            )
        ),
    CONSTRAINT chk_place_search_history_provider
        CHECK (
            (place_provider IS NULL AND provider_place_id IS NULL)
            OR (
                place_provider IS NOT NULL
                AND provider_place_id IS NOT NULL
            )
        ),
    CONSTRAINT chk_place_search_history_location_not_empty
        CHECK (NOT ST_IsEmpty(location::geometry))
);

CREATE INDEX idx_place_search_history_member_recent
    ON place_search_history (member_id, selected_at DESC);

CREATE UNIQUE INDEX uk_place_search_history_member_place
    ON place_search_history (member_id, place_id)
    WHERE place_id IS NOT NULL;

CREATE UNIQUE INDEX uk_place_search_history_member_provider
    ON place_search_history (member_id, place_provider, provider_place_id)
    WHERE place_provider IS NOT NULL
      AND provider_place_id IS NOT NULL;

-- ============================================
-- 3. TRACK
-- ============================================

CREATE TABLE genre
(
    id            BIGINT GENERATED BY DEFAULT AS IDENTITY,
    name          VARCHAR(20) NOT NULL,
    display_order SMALLINT NOT NULL,
    is_active     BOOLEAN NOT NULL DEFAULT true,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT genre_pkey PRIMARY KEY (id)
);

CREATE TABLE member_genre
(
    id            BIGINT GENERATED BY DEFAULT AS IDENTITY,
    display_order SMALLINT NOT NULL,
    member_id     BIGINT NOT NULL,
    genre_id      BIGINT NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    CONSTRAINT member_genre_pkey PRIMARY KEY (id),
    CONSTRAINT uk_member_genre_member_genre UNIQUE (member_id, genre_id),
    CONSTRAINT fk_member_genre_genre FOREIGN KEY (genre_id) REFERENCES genre(id),
    CONSTRAINT fk_member_genre_member FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

CREATE TABLE track
(
    id                BIGINT GENERATED BY DEFAULT AS IDENTITY,
    provider          VARCHAR(30)   NOT NULL,
    provider_track_id VARCHAR(255)  NOT NULL,
    title             VARCHAR(200)  NOT NULL,
    artist_name       VARCHAR(200)  NOT NULL,
    album_title       VARCHAR(200),
    album_image_url   VARCHAR(1000),
    preview_url       VARCHAR(1000),
    duration_ms       INTEGER,
    itunes_genre      VARCHAR(100),
    genre_override_id BIGINT,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_track PRIMARY KEY (id),
    CONSTRAINT uk_track_provider_id UNIQUE (provider, provider_track_id),
    CONSTRAINT fk_track_genre_override FOREIGN KEY (genre_override_id) REFERENCES genre (id),
    CONSTRAINT chk_track_duration
        CHECK (duration_ms IS NULL OR duration_ms >= 0)
);

CREATE INDEX idx_track_title_ci
    ON track (lower(title));

CREATE INDEX idx_track_artist_ci
    ON track (lower(artist_name));

ALTER TABLE member ADD CONSTRAINT fk_member_representative_track_id
    FOREIGN KEY (representative_track_id) REFERENCES track (id);

CREATE TABLE track_itunes_link
(
    itunes_track_id BIGINT      NOT NULL,
    track_id        BIGINT      NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_track_itunes_link PRIMARY KEY (itunes_track_id),
    CONSTRAINT fk_track_itunes_link_track FOREIGN KEY (track_id) REFERENCES track (id) ON DELETE CASCADE
);

CREATE INDEX idx_track_itunes_link_track_id
    ON track_itunes_link (track_id);

CREATE INDEX idx_track_itunes_genre
    ON track (itunes_genre);

CREATE TABLE genre_mapping
(
    itunes_genre VARCHAR(100) NOT NULL,
    genre_id     BIGINT,
    updated_by   BIGINT       NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_genre_mapping PRIMARY KEY (itunes_genre),
    CONSTRAINT fk_genre_mapping_genre FOREIGN KEY (genre_id) REFERENCES genre (id)
);

CREATE TABLE place_track
(
    id             BIGINT GENERATED BY DEFAULT AS IDENTITY,
    place_id       BIGINT      NOT NULL,
    track_id       BIGINT      NOT NULL,
    public_pin_count INTEGER   NOT NULL DEFAULT 0,
    like_count     INTEGER     NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at     TIMESTAMPTZ,
    CONSTRAINT pk_place_track PRIMARY KEY (id),
    CONSTRAINT uk_place_track_id_place UNIQUE (id, place_id),
    CONSTRAINT fk_place_track_place
        FOREIGN KEY (place_id) REFERENCES place (id) ON DELETE CASCADE,
    CONSTRAINT fk_place_track_track
        FOREIGN KEY (track_id) REFERENCES track (id) ON DELETE RESTRICT,
    CONSTRAINT chk_place_track_public_pin_count
        CHECK (public_pin_count >= 0),
    CONSTRAINT chk_place_track_like_count
        CHECK (like_count >= 0)
);

CREATE UNIQUE INDEX uk_place_track_active
    ON place_track (place_id, track_id)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_place_track_track
    ON place_track (track_id)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_place_track_place_popular
    ON place_track (place_id, like_count DESC, id DESC)
    WHERE deleted_at IS NULL AND public_pin_count > 0;

CREATE INDEX idx_place_track_place_latest
    ON place_track (place_id, created_at DESC, id DESC)
    WHERE deleted_at IS NULL AND public_pin_count > 0;

CREATE TABLE place_track_like
(
    place_track_id BIGINT      NOT NULL,
    member_id      BIGINT      NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_place_track_like PRIMARY KEY (place_track_id, member_id),
    CONSTRAINT fk_place_track_like_place_track
        FOREIGN KEY (place_track_id) REFERENCES place_track (id) ON DELETE CASCADE,
    CONSTRAINT fk_place_track_like_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_place_track_like_member
    ON place_track_like (member_id, created_at DESC);

-- ============================================
-- 4. PIN
-- ============================================

CREATE TABLE pin
(
    id             BIGINT GENERATED BY DEFAULT AS IDENTITY,
    member_id      BIGINT       NOT NULL,
    place_id       BIGINT       NOT NULL,
    place_track_id BIGINT       NOT NULL,
    clip_start_ms  INTEGER      NOT NULL,
    introduction   VARCHAR(100) NOT NULL DEFAULT '',
    is_feed_public BOOLEAN      NOT NULL DEFAULT TRUE,
    like_count     INTEGER      NOT NULL DEFAULT 0,
    report_count   INTEGER      NOT NULL DEFAULT 0,
    registered_on  DATE,
    daily_limit_applies BOOLEAN NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at     TIMESTAMPTZ,
    CONSTRAINT pk_pin PRIMARY KEY (id),
    CONSTRAINT fk_pin_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pin_place_track
        FOREIGN KEY (place_track_id, place_id)
        REFERENCES place_track (id, place_id) ON DELETE CASCADE,
    CONSTRAINT chk_pin_clip_start
        CHECK (clip_start_ms >= 0),
    CONSTRAINT chk_pin_introduction
        CHECK (char_length(introduction) <= 100),
    CONSTRAINT chk_pin_like_count
        CHECK (like_count >= 0),
    CONSTRAINT chk_pin_report_count
        CHECK (report_count >= 0)
);

CREATE UNIQUE INDEX uk_pin_member_place_active
    ON pin (member_id, place_id)
    WHERE deleted_at IS NULL;

CREATE UNIQUE INDEX uk_pin_member_registered_on
    ON pin (member_id, registered_on)
    WHERE daily_limit_applies;

CREATE INDEX idx_pin_member_registered_on
    ON pin (member_id, registered_on)
    WHERE registered_on IS NOT NULL;

CREATE INDEX idx_pin_place_created
    ON pin (place_id, created_at DESC)
    WHERE deleted_at IS NULL AND is_feed_public = TRUE;

CREATE INDEX idx_pin_place_track_popular
    ON pin (place_track_id, like_count DESC, id DESC)
    WHERE deleted_at IS NULL AND is_feed_public = TRUE;

CREATE INDEX idx_pin_place_track_latest
    ON pin (place_track_id, created_at DESC, id DESC)
    WHERE deleted_at IS NULL AND is_feed_public = TRUE;

CREATE INDEX idx_pin_place_active ON pin (place_id) WHERE deleted_at IS NULL;

ALTER TABLE place ADD CONSTRAINT fk_place_first_pin
    FOREIGN KEY (first_pin_id) REFERENCES pin (id) DEFERRABLE INITIALLY DEFERRED;

-- ============================================
-- 4-1. PIN TAG
-- ============================================

CREATE TABLE tag
(
    id            BIGINT GENERATED BY DEFAULT AS IDENTITY,
    name          VARCHAR(20) NOT NULL,
    display_order SMALLINT    NOT NULL,
    is_active     BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_tag PRIMARY KEY (id),
    CONSTRAINT uk_tag_display_order UNIQUE (display_order),
    CONSTRAINT chk_tag_name_not_blank
        CHECK (char_length(name) BETWEEN 1 AND 20),
    CONSTRAINT chk_tag_name_trimmed
        CHECK (name = trim(name)),
    CONSTRAINT chk_tag_name_without_hash
        CHECK (position('#' IN name) = 0),
    CONSTRAINT chk_tag_display_order
        CHECK (display_order >= 0)
);

CREATE UNIQUE INDEX uk_tag_name_ci
    ON tag (lower(name));

CREATE TABLE pin_tag
(
    pin_id        BIGINT      NOT NULL,
    tag_id        BIGINT      NOT NULL,
    display_order SMALLINT    NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_pin_tag PRIMARY KEY (pin_id, tag_id),
    CONSTRAINT uk_pin_tag_order UNIQUE (pin_id, display_order),
    CONSTRAINT fk_pin_tag_pin
        FOREIGN KEY (pin_id) REFERENCES pin (id) ON DELETE CASCADE,
    CONSTRAINT fk_pin_tag_tag
        FOREIGN KEY (tag_id) REFERENCES tag (id) ON DELETE RESTRICT,
    CONSTRAINT chk_pin_tag_order
        CHECK (display_order BETWEEN 0 AND 3)
);

CREATE INDEX idx_pin_tag_tag
    ON pin_tag (tag_id);

-- ============================================
-- 4-2. PIN INTERACTION
-- ============================================

CREATE TABLE pin_like
(
    pin_id     BIGINT      NOT NULL,
    member_id  BIGINT      NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    notification_event_id UUID,
    CONSTRAINT pk_pin_like PRIMARY KEY (pin_id, member_id),
    CONSTRAINT fk_pin_like_pin
        FOREIGN KEY (pin_id) REFERENCES pin (id) ON DELETE CASCADE,
    CONSTRAINT fk_pin_like_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_pin_like_member
    ON pin_like (member_id, created_at DESC);

CREATE TABLE pin_save_milestone
(
    pin_id     BIGINT NOT NULL,
    step       INTEGER NOT NULL,
    reached_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    event_id   UUID NOT NULL,
    CONSTRAINT pk_pin_save_milestone PRIMARY KEY (pin_id, step),
    CONSTRAINT uk_pin_save_milestone_event UNIQUE (event_id),
    CONSTRAINT pin_save_milestone_pin_id_fkey FOREIGN KEY (pin_id) REFERENCES pin(id) ON DELETE CASCADE,
    CONSTRAINT ck_pin_save_milestone_step CHECK (step IN (1, 5, 10, 50, 100))
);

-- ============================================
-- 5. REPORT
-- ============================================

CREATE TABLE report
(
    id                 BIGINT GENERATED BY DEFAULT AS IDENTITY,
    reporter_member_id BIGINT      NOT NULL,
    reported_member_id BIGINT,
    reported_pin_id    BIGINT,
    category           TEXT        NOT NULL,
    detail             TEXT,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed           BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_report PRIMARY KEY (id),
    CONSTRAINT fk_report_reporter_member
        FOREIGN KEY (reporter_member_id) REFERENCES member (id) ON DELETE RESTRICT,
    CONSTRAINT fk_report_reported_member
        FOREIGN KEY (reported_member_id) REFERENCES member (id) ON DELETE RESTRICT,
    CONSTRAINT fk_report_reported_pin
        FOREIGN KEY (reported_pin_id) REFERENCES pin (id) ON DELETE RESTRICT,
    CONSTRAINT chk_report_target
        CHECK (
            (reported_member_id IS NOT NULL AND reported_pin_id IS NULL)
            OR (reported_member_id IS NULL AND reported_pin_id IS NOT NULL)
        ),
    CONSTRAINT chk_report_member_self
        CHECK (reported_member_id IS NULL OR reporter_member_id <> reported_member_id),
    CONSTRAINT chk_report_category
        CHECK (
            category IN (
                'PERSONAL_INFORMATION_EXPOSURE',
                'OBSCENE_OR_HARMFUL',
                'ABUSE_OR_HATE_SPEECH',
                'COMMERCIAL_OR_PROMOTIONAL',
                'OTHER'
            )
        ),
    CONSTRAINT chk_report_detail
        CHECK (
            (category = 'OTHER' AND detail IS NOT NULL AND char_length(btrim(detail)) >= 1)
            OR (category <> 'OTHER' AND detail IS NULL)
        )
);

CREATE UNIQUE INDEX uk_report_reporter_member
    ON report (reporter_member_id, reported_member_id)
    WHERE reported_member_id IS NOT NULL;

CREATE UNIQUE INDEX uk_report_reporter_pin
    ON report (reporter_member_id, reported_pin_id)
    WHERE reported_pin_id IS NOT NULL;

-- ============================================
-- 6. NOTIFICATION
-- ============================================

CREATE TABLE notification
(
    id           BIGINT GENERATED BY DEFAULT AS IDENTITY,
    recipient_id BIGINT      NOT NULL,
    actor_id     BIGINT,
    pin_id       BIGINT,
    today_song_id BIGINT,
    reaction_emoji_id VARCHAR(32),
    type         TEXT        NOT NULL,
    save_count   INTEGER,
    read_at      TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    group_date   DATE,
    actor_count  INTEGER NOT NULL DEFAULT 1,
    withdrawn_at TIMESTAMPTZ,
    withdrawal_reason VARCHAR(20),
    CONSTRAINT ck_notification_actor_count CHECK (actor_count >= 0),
    CONSTRAINT ck_notification_group_type CHECK (group_date IS NULL OR type = 'PIN_LIKED'),
    CONSTRAINT ck_notification_withdrawal CHECK (
        (withdrawn_at IS NULL AND withdrawal_reason IS NULL)
        OR (withdrawn_at IS NOT NULL AND withdrawal_reason IS NOT NULL
            AND withdrawal_reason IN ('LIKE_CANCELLED', 'UNFOLLOW', 'BLOCKED', 'SAVE_CANCELLED'))
    ),
    CONSTRAINT pk_notification PRIMARY KEY (id),
    CONSTRAINT fk_notification_recipient
        FOREIGN KEY (recipient_id) REFERENCES member (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notification_actor
        FOREIGN KEY (actor_id) REFERENCES member (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notification_pin
        FOREIGN KEY (pin_id) REFERENCES pin (id) ON DELETE RESTRICT,
    CONSTRAINT chk_notification_type
        CHECK (type IN ('FOLLOW', 'PIN_CREATED', 'PIN_LIKED', 'PIN_SAVED', 'PIN_SAVE_MILESTONE',
                        'WELCOME', 'FIRST_PIN_REMINDER', 'REPORT_RESOLVED', 'SUSPENSION_LIFTED', 'TODAY_SONG_REACTION')),
    CONSTRAINT chk_notification_actor_required
        CHECK ((actor_id IS NOT NULL) = (type IN ('FOLLOW', 'PIN_CREATED', 'PIN_LIKED', 'PIN_SAVED')
            OR (type = 'TODAY_SONG_REACTION' AND actor_count > 0))),
    CONSTRAINT chk_notification_today_song CHECK (
        (today_song_id IS NOT NULL) = (type = 'TODAY_SONG_REACTION')
        AND (reaction_emoji_id IS NOT NULL) = (type = 'TODAY_SONG_REACTION' AND actor_count > 0)
    ),
    CONSTRAINT chk_notification_pin_required
        CHECK ((pin_id IS NOT NULL) = (type IN ('PIN_CREATED', 'PIN_LIKED', 'PIN_SAVED', 'PIN_SAVE_MILESTONE'))),
    CONSTRAINT chk_notification_save_count
        CHECK (
            (type = 'PIN_SAVE_MILESTONE' AND save_count IS NOT NULL AND save_count IN (5, 10, 50, 100))
            OR (type <> 'PIN_SAVE_MILESTONE' AND save_count IS NULL)
        )
);

CREATE INDEX idx_notification_recipient_latest
    ON notification (recipient_id, created_at DESC, id DESC);

CREATE INDEX idx_notification_retention ON notification (created_at, id);

CREATE UNIQUE INDEX uk_notification_like_group ON notification (recipient_id, pin_id, group_date)
    WHERE group_date IS NOT NULL;

CREATE UNIQUE INDEX uk_notification_today_song ON notification (today_song_id) WHERE today_song_id IS NOT NULL;

CREATE TABLE notification_settings (
    member_id BIGINT NOT NULL,
    like_and_save_enabled BOOLEAN NOT NULL DEFAULT true,
    follow_enabled BOOLEAN NOT NULL DEFAULT true,
    like_and_save_enabled_since TIMESTAMPTZ,
    follow_enabled_since TIMESTAMPTZ,
    today_song_reaction_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    today_song_reaction_enabled_since TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_notification_settings PRIMARY KEY (member_id),
    CONSTRAINT fk_notification_settings_member FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

CREATE TABLE notification_like_contribution
(
    notification_id BIGINT NOT NULL,
    actor_id        BIGINT NOT NULL,
    occurred_at     TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_notification_like_contribution PRIMARY KEY (notification_id, actor_id),
    CONSTRAINT fk_like_contribution_actor FOREIGN KEY (actor_id) REFERENCES member(id) ON DELETE CASCADE,
    CONSTRAINT fk_like_contribution_notification
        FOREIGN KEY (notification_id) REFERENCES notification(id) ON DELETE CASCADE
);

CREATE INDEX idx_like_contribution_actor
    ON notification_like_contribution (actor_id, notification_id);

CREATE TABLE notification_follow_history
(
    recipient_id    BIGINT NOT NULL,
    actor_id        BIGINT NOT NULL,
    unfollowed_at   TIMESTAMPTZ,
    notification_id BIGINT,
    blocked_at      TIMESTAMPTZ,
    CONSTRAINT pk_notification_follow_history PRIMARY KEY (recipient_id, actor_id),
    CONSTRAINT fk_follow_history_actor FOREIGN KEY (actor_id) REFERENCES member(id) ON DELETE CASCADE,
    CONSTRAINT fk_follow_history_notification
        FOREIGN KEY (notification_id) REFERENCES notification(id) ON DELETE SET NULL,
    CONSTRAINT fk_follow_history_recipient
        FOREIGN KEY (recipient_id) REFERENCES member(id) ON DELETE CASCADE
);

CREATE INDEX idx_follow_history_actor ON notification_follow_history (actor_id);

CREATE INDEX idx_follow_history_notification ON notification_follow_history (notification_id);

CREATE TABLE notification_onboarding
(
    member_id             BIGINT NOT NULL,
    reminder_due_at       TIMESTAMPTZ NOT NULL,
    reminder_processed_at TIMESTAMPTZ,
    CONSTRAINT notification_onboarding_pkey PRIMARY KEY (member_id),
    CONSTRAINT notification_onboarding_member_id_fkey
        FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

CREATE INDEX idx_notification_onboarding_due
    ON notification_onboarding (reminder_due_at, member_id)
    WHERE (reminder_processed_at IS NULL);

CREATE TABLE notification_first_pin
(
    member_id BIGINT NOT NULL,
    CONSTRAINT notification_first_pin_pkey PRIMARY KEY (member_id),
    CONSTRAINT notification_first_pin_member_id_fkey
        FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

CREATE TABLE notification_report_resolution
(
    report_id   BIGINT NOT NULL,
    reporter_id BIGINT,
    CONSTRAINT notification_report_resolution_pkey PRIMARY KEY (report_id)
);

CREATE INDEX idx_notification_report_resolution_pending
    ON notification_report_resolution (report_id)
    WHERE (reporter_id IS NOT NULL);

CREATE TABLE notification_suspension_episode
(
    episode_id  UUID NOT NULL,
    member_id   BIGINT NOT NULL,
    notify_lift BOOLEAN NOT NULL,
    lifted_at   TIMESTAMPTZ,
    CONSTRAINT notification_suspension_episode_pkey PRIMARY KEY (episode_id),
    CONSTRAINT notification_suspension_episode_member_id_fkey
        FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

CREATE INDEX idx_notification_suspension_member ON notification_suspension_episode (member_id);

CREATE UNIQUE INDEX uk_notification_open_suspension
    ON notification_suspension_episode (member_id)
    WHERE (lifted_at IS NULL);

-- ============================================
-- 6-1. FCM
-- ============================================

CREATE TABLE fcm_session
(
    id         UUID NOT NULL,
    member_id  BIGINT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT pk_fcm_session PRIMARY KEY (id),
    CONSTRAINT uk_fcm_session_member UNIQUE (id, member_id),
    CONSTRAINT fk_fcm_session_member FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

CREATE INDEX idx_fcm_session_expiry ON fcm_session (expires_at);

CREATE INDEX idx_fcm_session_member ON fcm_session (member_id);

CREATE TABLE device_token
(
    id                   BIGINT GENERATED BY DEFAULT AS IDENTITY,
    member_id            BIGINT NOT NULL,
    token                TEXT NOT NULL,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fcm_session_id       UUID,
    registration_version UUID,
    CONSTRAINT pk_device_token PRIMARY KEY (id),
    CONSTRAINT uk_device_token_fcm_session UNIQUE (fcm_session_id),
    CONSTRAINT uk_device_token_token UNIQUE (token),
    CONSTRAINT fk_device_token_fcm_session
        FOREIGN KEY (fcm_session_id, member_id) REFERENCES fcm_session(id, member_id) ON DELETE CASCADE,
    CONSTRAINT fk_device_token_member FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE,
    CONSTRAINT chk_device_token_registration_version
        CHECK ((fcm_session_id IS NULL) = (registration_version IS NULL))
);

CREATE INDEX idx_device_token_member ON device_token (member_id);

CREATE TABLE notification_push_outbox
(
    id                     BIGINT GENERATED BY DEFAULT AS IDENTITY,
    recipient_id           BIGINT NOT NULL,
    actor_id               BIGINT,
    pin_id                 BIGINT,
    notification_id        BIGINT,
    reaction_tier           INTEGER,
    type                   VARCHAR(40) NOT NULL,
    event_id               UUID NOT NULL,
    deduplication_key      VARCHAR(100) NOT NULL,
    available_at           TIMESTAMPTZ NOT NULL,
    expires_at             TIMESTAMPTZ NOT NULL,
    status                 VARCHAR(20) NOT NULL,
    created_at             TIMESTAMPTZ NOT NULL,
    updated_at             TIMESTAMPTZ NOT NULL,
    deliveries_initialized BOOLEAN NOT NULL DEFAULT false,
    lease_id               UUID,
    lease_until            TIMESTAMPTZ,
    admission_block_reason VARCHAR(30),
    admission_blocked_at   TIMESTAMPTZ,
    digest_parent_id       BIGINT,
    CONSTRAINT pk_notification_push_outbox PRIMARY KEY (id),
    CONSTRAINT uk_notification_push_outbox_dedup UNIQUE (deduplication_key),
    CONSTRAINT fk_push_digest_parent
        FOREIGN KEY (digest_parent_id) REFERENCES notification_push_outbox(id) ON DELETE CASCADE,
    CONSTRAINT fk_push_outbox_actor FOREIGN KEY (actor_id) REFERENCES member(id) ON DELETE CASCADE,
    CONSTRAINT fk_push_outbox_notification
        FOREIGN KEY (notification_id) REFERENCES notification(id) ON DELETE SET NULL,
    CONSTRAINT fk_push_outbox_pin FOREIGN KEY (pin_id) REFERENCES pin(id) ON DELETE CASCADE,
    CONSTRAINT fk_push_outbox_recipient FOREIGN KEY (recipient_id) REFERENCES member(id) ON DELETE CASCADE,
    CONSTRAINT ck_notification_push_outbox_window CHECK (available_at <= expires_at),
    CONSTRAINT ck_push_digest_parent
        CHECK (
            digest_parent_id IS NULL
            OR (digest_parent_id <> id AND type IN ('PIN_LIKED', 'FOLLOW', 'PIN_SAVED', 'PIN_SAVE_MILESTONE', 'TODAY_SONG_REACTION'))
        ),
    CONSTRAINT ck_push_reaction_tier CHECK (
        (reaction_tier IS NOT NULL) = (type = 'TODAY_SONG_REACTION') AND (reaction_tier IS NULL OR reaction_tier > 0)
    ),
    CONSTRAINT ck_push_outbox_admission_block
        CHECK (
            (admission_block_reason IS NULL AND admission_blocked_at IS NULL)
            OR (admission_block_reason IS NOT NULL AND admission_blocked_at IS NOT NULL
                AND admission_block_reason IN ('DAILY_LIMIT', 'PIN_HOURLY_LIMIT'))
        ),
    CONSTRAINT ck_push_outbox_status CHECK (status IN ('PENDING', 'CANCELLED', 'COMPLETED', 'EXPIRED'))
);

CREATE INDEX idx_push_digest_children
    ON notification_push_outbox (digest_parent_id, id)
    WHERE (digest_parent_id IS NOT NULL);

CREATE INDEX idx_push_dispatch_due
    ON notification_push_outbox (available_at, id)
    WHERE ((status = 'PENDING') AND (admission_block_reason IS NULL) AND (digest_parent_id IS NULL));

CREATE INDEX idx_push_dispatch_expiry
    ON notification_push_outbox (expires_at, id)
    WHERE ((status = 'PENDING') OR (type = 'NIGHT_DIGEST'));

CREATE INDEX idx_push_outbox_actor ON notification_push_outbox (actor_id);

CREATE INDEX idx_push_outbox_admission_due
    ON notification_push_outbox (available_at, id)
    WHERE ((status = 'PENDING') AND (admission_block_reason IS NULL));

CREATE INDEX idx_push_outbox_due ON notification_push_outbox (status, available_at, id);

CREATE INDEX idx_push_outbox_lease
    ON notification_push_outbox (available_at, id)
    WHERE (status = 'PENDING');

CREATE INDEX idx_push_outbox_notification ON notification_push_outbox (notification_id);

CREATE INDEX idx_push_outbox_pending_activity
    ON notification_push_outbox (recipient_id, actor_id, type, pin_id)
    WHERE (status = 'PENDING');

CREATE INDEX idx_push_outbox_pin ON notification_push_outbox (pin_id);

CREATE INDEX idx_push_outbox_recipient ON notification_push_outbox (recipient_id);

CREATE TABLE notification_push_delivery
(
    id                   BIGINT GENERATED BY DEFAULT AS IDENTITY,
    outbox_id            BIGINT NOT NULL,
    session_id           UUID NOT NULL,
    registration_version UUID NOT NULL,
    status               VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempts             INTEGER NOT NULL DEFAULT 0,
    next_attempt_at      TIMESTAMPTZ NOT NULL,
    failure_reason       VARCHAR(40),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_notification_push_delivery PRIMARY KEY (id),
    CONSTRAINT uk_push_delivery_session UNIQUE (outbox_id, session_id),
    CONSTRAINT fk_push_delivery_outbox
        FOREIGN KEY (outbox_id) REFERENCES notification_push_outbox(id) ON DELETE CASCADE,
    CONSTRAINT ck_push_delivery_attempts CHECK (attempts >= 0),
    CONSTRAINT ck_push_delivery_status
        CHECK (status IN ('PENDING', 'SENDING', 'RETRY', 'ACCEPTED', 'FAILED', 'CANCELLED'))
);

CREATE INDEX idx_push_delivery_due
    ON notification_push_delivery (outbox_id, status, next_attempt_at);

CREATE TABLE notification_push_admission
(
    member_id   BIGINT NOT NULL,
    quota_date  DATE NOT NULL,
    outbox_id   BIGINT NOT NULL,
    admitted_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_notification_push_admission PRIMARY KEY (member_id, quota_date, outbox_id),
    CONSTRAINT fk_push_admission_member FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

CREATE INDEX idx_push_admission_outbox ON notification_push_admission (member_id, outbox_id);

CREATE INDEX idx_push_admission_retention
    ON notification_push_admission (quota_date, member_id);

CREATE TABLE notification_push_pin_gate
(
    member_id       BIGINT NOT NULL,
    pin_id          BIGINT NOT NULL,
    next_allowed_at TIMESTAMPTZ NOT NULL,
    last_outbox_id  BIGINT NOT NULL,
    CONSTRAINT pk_notification_push_pin_gate PRIMARY KEY (member_id, pin_id),
    CONSTRAINT fk_push_pin_gate_member FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

CREATE INDEX idx_push_pin_gate_retention
    ON notification_push_pin_gate (next_allowed_at, member_id);

-- ============================================
-- 7. INQUIRY
-- ============================================

CREATE TABLE inquiry
(
    id             BIGINT GENERATED BY DEFAULT AS IDENTITY,
    member_id      BIGINT,
    category       TEXT          NOT NULL,
    title          VARCHAR(100)  NOT NULL,
    content        TEXT          NOT NULL,
    contact_email  VARCHAR(320)  NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_inquiry PRIMARY KEY (id),
    CONSTRAINT fk_inquiry_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE SET NULL,
    CONSTRAINT chk_inquiry_category
        CHECK (
            category IN (
                'ACCOUNT_SUSPENSION_OR_WITHDRAWAL',
                'LOGIN_AUTH_ERROR',
                'PIN_REGISTRATION_OR_PLAYBACK_ERROR',
                'REPORT_SANCTION_APPEAL',
                'APP_BUG_OR_ERROR',
                'OTHER'
            )
        ),
    CONSTRAINT chk_inquiry_title
        CHECK (char_length(btrim(title)) >= 1),
    CONSTRAINT chk_inquiry_content
        CHECK (char_length(btrim(content)) >= 1),
    CONSTRAINT chk_inquiry_contact_email
        CHECK (char_length(btrim(contact_email)) >= 1)
);

CREATE INDEX idx_inquiry_member_id ON inquiry (member_id);

-- ============================================
-- 8. TODAY SONG
-- ============================================

CREATE TABLE emotion_emoji
(
    emoji_id    VARCHAR(32) NOT NULL,
    label       VARCHAR(20) NOT NULL,
    asset_url   VARCHAR(255) NOT NULL,
    sort_order  INTEGER     NOT NULL,
    is_active   BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_emotion_emoji PRIMARY KEY (emoji_id),
    CONSTRAINT chk_emotion_emoji_sort_order CHECK (sort_order > 0)
);

CREATE TABLE emotion_keyword
(
    emoji_id VARCHAR(32) NOT NULL,
    keyword  VARCHAR(20) NOT NULL,
    weight   INTEGER     NOT NULL,
    hint     VARCHAR(30),
    CONSTRAINT pk_emotion_keyword PRIMARY KEY (emoji_id, keyword),
    CONSTRAINT fk_emotion_keyword_emoji FOREIGN KEY (emoji_id) REFERENCES emotion_emoji (emoji_id) ON DELETE CASCADE,
    CONSTRAINT chk_emotion_keyword_weight CHECK (weight BETWEEN 1 AND 3)
);

CREATE TABLE today_song
(
    id              BIGINT GENERATED BY DEFAULT AS IDENTITY,
    member_id       BIGINT       NOT NULL,
    track_id        BIGINT       NOT NULL,
    itunes_track_id BIGINT       NOT NULL,
    clip_start_ms   INTEGER      NOT NULL,
    mood_emoji_id   VARCHAR(32)  NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at      TIMESTAMPTZ  NOT NULL,
    archived_at     TIMESTAMPTZ,
    deleted_at      TIMESTAMPTZ,
    selected_via    VARCHAR(6),
    search_keyword  VARCHAR(20),
    CONSTRAINT pk_today_song PRIMARY KEY (id),
    CONSTRAINT chk_today_song_mood_selection CHECK (
        CASE selected_via
            WHEN 'GRID' THEN search_keyword IS NULL
            WHEN 'SEARCH' THEN search_keyword IS NOT NULL AND char_length(search_keyword) BETWEEN 1 AND 20
            ELSE selected_via IS NULL AND search_keyword IS NULL
        END
    ),
    CONSTRAINT fk_today_song_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_today_song_track FOREIGN KEY (track_id) REFERENCES track (id) ON DELETE RESTRICT,
    CONSTRAINT fk_today_song_mood_emoji FOREIGN KEY (mood_emoji_id) REFERENCES emotion_emoji (emoji_id) ON DELETE RESTRICT,
    CONSTRAINT chk_today_song_itunes_track_id CHECK (itunes_track_id > 0),
    CONSTRAINT chk_today_song_clip_start CHECK (clip_start_ms >= 0),
    CONSTRAINT chk_today_song_status CHECK (
        (status = 'ACTIVE' AND archived_at IS NULL AND deleted_at IS NULL)
        OR (status = 'ARCHIVED' AND archived_at IS NOT NULL AND deleted_at IS NULL)
        OR (status = 'DELETED' AND archived_at IS NULL AND deleted_at IS NOT NULL)
    )
);

CREATE INDEX idx_today_song_member_status_expiry ON today_song (member_id, status, expires_at);
CREATE INDEX idx_today_song_mood_emoji ON today_song (mood_emoji_id);
CREATE INDEX idx_today_song_member_archived_at ON today_song (member_id, archived_at)
    WHERE archived_at IS NOT NULL;

CREATE TABLE today_song_reaction
(
    today_song_id     BIGINT      NOT NULL,
    member_id         BIGINT      NOT NULL,
    reaction_emoji_id VARCHAR(32) NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_today_song_reaction PRIMARY KEY (today_song_id, member_id),
    CONSTRAINT fk_today_song_reaction_song FOREIGN KEY (today_song_id) REFERENCES today_song (id) ON DELETE CASCADE,
    CONSTRAINT fk_today_song_reaction_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_today_song_reaction_created ON today_song_reaction (today_song_id, created_at, member_id);

CREATE TABLE today_song_view
(
    today_song_id BIGINT      NOT NULL,
    viewer_id     BIGINT      NOT NULL,
    viewed_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_today_song_view PRIMARY KEY (today_song_id, viewer_id),
    CONSTRAINT fk_today_song_view_song FOREIGN KEY (today_song_id) REFERENCES today_song (id) ON DELETE CASCADE,
    CONSTRAINT fk_today_song_view_viewer FOREIGN KEY (viewer_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_today_song_view_viewer ON today_song_view (viewer_id, today_song_id);

CREATE TABLE today_song_reaction_notice (
    today_song_id BIGINT NOT NULL,
    last_notified_tier INTEGER NOT NULL DEFAULT 0,
    dispatch_at TIMESTAMPTZ,
    CONSTRAINT pk_today_song_reaction_notice PRIMARY KEY (today_song_id),
    CONSTRAINT fk_today_song_reaction_notice_song FOREIGN KEY (today_song_id)
        REFERENCES today_song (id) ON DELETE CASCADE,
    CONSTRAINT ck_today_song_reaction_notice_tier CHECK (last_notified_tier >= 0)
);

CREATE INDEX idx_today_song_reaction_notice_dispatch
    ON today_song_reaction_notice (dispatch_at, today_song_id) WHERE dispatch_at IS NOT NULL;

ALTER TABLE notification
    ADD CONSTRAINT fk_notification_today_song FOREIGN KEY (today_song_id)
        REFERENCES today_song (id) ON DELETE CASCADE;

-- ============================================
-- 9. HOME
-- ============================================

CREATE TABLE weekly_track_ranking_snapshot
(
    id         BIGINT GENERATED BY DEFAULT AS IDENTITY,
    base_date  DATE        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_weekly_track_ranking_snapshot PRIMARY KEY (id),
    CONSTRAINT uk_weekly_track_ranking_snapshot_base_date UNIQUE (base_date)
);

CREATE TABLE weekly_track_ranking_item
(
    id                         BIGINT GENERATED BY DEFAULT AS IDENTITY,
    snapshot_id                BIGINT       NOT NULL,
    track_id                   BIGINT       NOT NULL,
    rank                       SMALLINT     NOT NULL,
    pin_count                  BIGINT       NOT NULL,
    place_count                BIGINT       NOT NULL,
    representative_region_code VARCHAR(20),
    representative_region      VARCHAR(100),
    other_place_count          BIGINT       NOT NULL,
    clip_start_ms              INTEGER      NOT NULL,
    CONSTRAINT pk_weekly_track_ranking_item PRIMARY KEY (id),
    CONSTRAINT fk_weekly_track_ranking_item_snapshot
        FOREIGN KEY (snapshot_id) REFERENCES weekly_track_ranking_snapshot (id),
    CONSTRAINT fk_weekly_track_ranking_item_track
        FOREIGN KEY (track_id) REFERENCES track (id),
    CONSTRAINT uk_weekly_track_ranking_item_snapshot_rank UNIQUE (snapshot_id, rank),
    CONSTRAINT uk_weekly_track_ranking_item_snapshot_track UNIQUE (snapshot_id, track_id),
    CONSTRAINT chk_weekly_track_ranking_item_rank CHECK (rank BETWEEN 1 AND 9),
    CONSTRAINT chk_weekly_track_ranking_item_pin_count CHECK (pin_count > 0),
    CONSTRAINT chk_weekly_track_ranking_item_place_count CHECK (place_count BETWEEN 1 AND pin_count),
    CONSTRAINT chk_weekly_track_ranking_item_other_place_count CHECK (other_place_count BETWEEN 0 AND place_count),
    CONSTRAINT chk_weekly_track_ranking_item_clip_start_ms CHECK (clip_start_ms >= 0)
);

CREATE INDEX idx_weekly_track_ranking_item_track_id ON weekly_track_ranking_item (track_id);

CREATE TABLE ranking_excluded_track
(
    track_id   BIGINT      NOT NULL,
    admin_id   BIGINT      NOT NULL,
    reason     VARCHAR(200),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_ranking_excluded_track PRIMARY KEY (track_id),
    CONSTRAINT fk_ranking_excluded_track_track FOREIGN KEY (track_id) REFERENCES track (id)
);

CREATE TABLE magazine_post
(
    id            BIGSERIAL,
    instagram_id  VARCHAR(64) NOT NULL,
    caption       TEXT,
    title         VARCHAR(200),
    media_type    VARCHAR(20) NOT NULL,
    thumbnail_url TEXT,
    thumbnail_object_key VARCHAR(500),
    image_urls    TEXT[]      NOT NULL DEFAULT '{}',
    image_object_keys TEXT[]  NOT NULL DEFAULT '{}',
    permalink     TEXT        NOT NULL,
    posted_at     TIMESTAMPTZ NOT NULL,
    visible       BOOLEAN     NOT NULL DEFAULT TRUE,
    like_count    INTEGER     NOT NULL DEFAULT 0,
    last_revisited_on DATE,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_magazine_post PRIMARY KEY (id),
    CONSTRAINT uk_magazine_post_instagram_id UNIQUE (instagram_id)
);

CREATE INDEX idx_magazine_post_posted_at ON magazine_post (posted_at DESC);

CREATE TABLE magazine_sync_state
(
    id             SMALLINT    NOT NULL,
    last_synced_at TIMESTAMPTZ,
    last_status    VARCHAR(20),
    last_error     VARCHAR(500),
    applied_generation BIGINT  NOT NULL DEFAULT 0,
    CONSTRAINT pk_magazine_sync_state PRIMARY KEY (id),
    CONSTRAINT ck_magazine_sync_state_single_row CHECK (id = 1)
);

CREATE SEQUENCE magazine_sync_generation_seq;

-- ============================================
-- 10. ADMIN
-- ============================================

CREATE TABLE admin_action_log
(
    id               BIGSERIAL PRIMARY KEY,
    admin_id         BIGINT       NOT NULL,
    action           VARCHAR(40)  NOT NULL,
    target_type      VARCHAR(20)  NOT NULL,
    target_id        VARCHAR(100) NOT NULL,
    target_member_id BIGINT,
    summary          VARCHAR(200),
    memo             VARCHAR(200),
    ip               VARCHAR(45),
    created_at       TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_admin_action_log_created_at ON admin_action_log (created_at);
CREATE INDEX idx_admin_action_log_target ON admin_action_log (target_type, target_id);
CREATE INDEX idx_admin_action_log_target_member_id ON admin_action_log (target_member_id);

CREATE TABLE penalty_history
(
    id          BIGSERIAL PRIMARY KEY,
    member_id   BIGINT      NOT NULL,
    target_type VARCHAR(10) NOT NULL,
    target_id   BIGINT      NOT NULL,
    point_after INT         NOT NULL,
    sanction    VARCHAR(20) NOT NULL,
    admin_id    BIGINT      NOT NULL,
    memo        VARCHAR(200),
    resolved_report_count INT NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_penalty_history_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_penalty_history_member_id_created_at ON penalty_history (member_id, created_at);

CREATE TABLE member_withdrawal_record
(
    id           BIGSERIAL PRIMARY KEY,
    reason       VARCHAR(20) NOT NULL,
    withdrawn_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_member_withdrawal_record_reason CHECK (reason IN ('VOLUNTARY', 'PENALTY'))
);

CREATE INDEX idx_member_withdrawal_record_withdrawn_at ON member_withdrawal_record (withdrawn_at);

CREATE TABLE pin_daily_count
(
    registered_on DATE NOT NULL,
    pin_count     INT  NOT NULL,
    CONSTRAINT pk_pin_daily_count PRIMARY KEY (registered_on),
    CONSTRAINT chk_pin_daily_count_pin_count CHECK (pin_count >= 0)
);
~~~
