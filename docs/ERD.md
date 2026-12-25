# PLIMAP ERD

> 위치 기반 음악 공유 서비스 데이터베이스 설계서
>
> v0.31.0 | 2026-12-26

---

## 테이블 목록

| 도메인 | 테이블 | 설명 |
|---|---|---|
| **member** | member | 회원 프로필, 닉네임, 이름, 소개, 온보딩 상태, 권한·벌점/정지·신고 카운트 |
|  | member_follow | 회원 간 팔로우 관계 |
|  | member_block | 회원 간 차단 관계(직접 차단·신고 시 자동 차단), 차단 시 양방향 숨김 |
|  | social_account | 카카오, 구글, 애플 소셜 계정, 탈퇴 시 연결 끊기용 애플/구글 refresh token(암호화) |
|  | withdrawn_ban | 탈퇴 후 14일 재가입 제한 기록(HMAC 처리한 소셜 식별값만 저장, 회원과 연결 없음) |
|  | terms | 이용약관 및 개인정보 처리방침 버전 |
|  | member_terms_agreement | 회원별 약관 동의 이력 |
| **place** | place | 장소 검색·주소 검색 또는 지도에서 선택한 장소와 PostGIS 위치 |
|  | place_search_history | 회원별 최근 선택 장소와 위치 스냅샷 |
|  | place_bookmark | 회원이 저장한 장소 북마크 |
| **track** | track | 외부 음악 제공자의 곡 메타데이터 |
|  | genre_mapping | iTunes 장르 → 플리맵 장르 매핑(ADM-07) |
|  | place_track | 한 장소에 PIN으로 등록된 곡 묶음과 공개 PIN·하트 수 |
|  | track_itunes_link | 곡에 연결된 iTunes 곡 ID(싱글·앨범판처럼 여러 개일 수 있음, ADM-07) |
|  | place_track_like | 장소별 곡에 누른 하트 |
| **home** | weekly_track_ranking_snapshot | 기준일별 주간 곡 랭킹 스냅샷 |
|  | weekly_track_ranking_item | 스냅샷별 곡 순위·PIN 수·장소 수·대표 지역·재생 시작 구간 |
|  | ranking_excluded_track | 관리자가 주간 랭킹 집계에서 뺀 곡(어뷰징 대응) |
|  | magazine_post | 홈 매거진에 쓰는 인스타그램 게시물(동기화 결과)과 노출 여부 |
|  | magazine_sync_state | 마지막 매거진 동기화 시각·결과(행 1개) |
| **todaysong** | today_song | 회원이 기분 이모지와 함께 공유한 곡의 30초 구간, 만료·보관·삭제 정보 |
|  | today_song_reaction | 회원별 오늘의 곡 반응과 최초 반응·변경 시각 |
| **pin** | pin | 회원이 장소의 곡에 등록한 재생 구간·소개·피드 공개 여부·따봉 수·신고 카운트 |
|  | tag | PIN 소개에 사용하는 고정 태그 카탈로그 |
|  | pin_tag | PIN과 태그의 다대다 연결 |
|  | pin_like | 개별 사용자 PIN에 누른 따봉 |
| **report** | report | 회원 또는 공개 PIN에 대한 회원 신고 이력 |
| **notification** | notification | 팔로우·PIN 등록·PIN 좋아요에 대해 수신자에게 전달되는 알림(내소식) |
| **inquiry** | inquiry | 로그인 여부와 무관하게 접수하는 1:1 문의(카테고리·제목·내용·답변받을 이메일) |
| **admin** | admin_action_log | 관리자 처리 기록(관리자·액션·대상·결과 요약·메모·IP). 추가만 하고, 회원과 FK로 연결하지 않음 |
|  | penalty_history | 핀·프로필 벌점 처리 이력(대상·처리 후 누적 벌점·결과·처리 관리자·메모·핀 벌점으로 삭제된 신고 수). 회원 하드 삭제 시 함께 삭제 |
|  | member_withdrawal_record | 대시보드 탈퇴 통계용 탈퇴 기록(사유·시각만 저장, 회원과 연결 없음) |
| **pin** | pin_daily_count | 대시보드 일별 핀 등록 수 집계(핀 하드 삭제와 무관하게 유지) |

---

## ERD 관계도

```
member
   ├── 1:N ─ member_follow (팔로워, follower_id)
   ├── 1:N ─ member_follow (팔로잉 대상, following_id)
   ├── 1:N ─ member_block (차단한 회원, blocker_id)
   ├── 1:N ─ member_block (차단당한 회원, blocked_id)
   ├── 1:N ─ social_account (소셜 로그인: 카카오/구글/애플)
   ├── 1:N ─ member_terms_agreement ─── N:1 ─ terms (약관 버전별 동의)
   ├── 1:N ─ place_search_history (최근 선택 장소)
   ├── 1:N ─ place_bookmark (장소 북마크)
   ├── 1:N ─ pin (장소에 곡 PIN 등록)
   ├── 1:N ─ today_song ─── N:1 ─ track (오늘의 곡)
   ├── 1:N ─ today_song_reaction ─── N:1 ─ today_song (반응)
   ├── 1:N ─ place_track_like (장소별 곡 하트)
   ├── 1:N ─ pin_like (개별 PIN 따봉)
   ├── 1:N ─ report (신고자)
   ├── 1:N ─ report (신고 대상 회원, nullable)
   ├── 1:N ─ notification (수신자, recipient)
   ├── 1:N ─ notification (행위자, actor)
   └── 1:N ─ inquiry (작성자, member_id nullable — 비로그인·탈퇴 회원은 null)

place 
   ├── 1:N ─ place_search_history (저장된 장소 참조, place_id nullable)
   ├── 1:N ─ place_bookmark ─── N:1 ─ member (장소 북마크)
   └── 1:N ─ place_track ─┬─ N:1 ─ track (장소에 등록된 곡)
                          ├─ 1:N ─ pin ─┬─ N:1 ─ member (등록자)
                          │             ├─ 1:N ─ pin_tag ─── N:1 ─ tag (최대 4개)
                          │             ├─ 1:N ─ pin_like ─── N:1 ─ member (따봉)
                          │             └─ 1:N ─ notification (PIN 등록·좋아요 알림, nullable)
                          └─ 1:N ─ place_track_like ─── N:1 ─ member (하트)

weekly_track_ranking_snapshot
   └── 1:N ─ weekly_track_ranking_item ─── N:1 ─ track (주간 곡 랭킹)
ranking_excluded_track ─── 1:1 ─ track (랭킹 제외 곡)
magazine_post, magazine_sync_state (독립 테이블, 인스타그램 동기화)

member ─── N:N ─ member (via member_follow, 자기참조 팔로우)
member ─── N:N ─ member (via member_block, 자기참조 차단)
member ─── N:N ─ terms (via member_terms_agreement)
member ─── N:N ─ place (via place_bookmark)
member ─── N:N ─ place_track (via place_track_like)
member ─── N:N ─ pin (via pin_like, 따봉)
pin ─── N:N ─ tag (via pin_tag)
pin ─── N:1 ─ place (JPA 직접 참조, DB는 place_track 복합 FK로 동일 장소 보장)
pin ─── 1:N ─ report (신고 대상 PIN, nullable)
pin ─── 1:N ─ notification (PIN 등록·좋아요 알림, nullable)
```

---

## ENUM 정의

~~~java
MemberStatus: ACTIVE, SUSPENDED, WITHDRAWN
MemberRole: USER, ADMIN, TESTER
AuthProvider: KAKAO, GOOGLE, APPLE
TermsType: SERVICE, PRIVACY, LOCATION, MARKETING
PlaceSource: PLACE_SEARCH, ADDRESS_SEARCH, MAP_SELECTION
PinSortType: POPULAR, LATEST
PlaceTrackSort: POPULAR, LATEST
AvailabilityStatus: CREATABLE_NEW_PLACE, 
                       OUT_OF_RANGE, TOO_CLOSE_TO_PIN
NicknameCheckFailReason: TOO_SHORT, TOO_LONG, INVALID_FORMAT,
                         FORBIDDEN_WORD, DUPLICATE
ReportCategory: PERSONAL_INFORMATION_EXPOSURE, OBSCENE_OR_HARMFUL,
                ABUSE_OR_HATE_SPEECH, COMMERCIAL_OR_PROMOTIONAL,
                OTHER
NotificationType: FOLLOW, PIN_CREATED, PIN_LIKED, PIN_SAVED, PIN_SAVE_MILESTONE, WELCOME, FIRST_PIN_REMINDER, REPORT_RESOLVED, SUSPENSION_LIFTED
TodaySongStatus: ACTIVE, ARCHIVED, DELETED
ReactionEmoji: HOT_FACE, HUNDRED, FIRE, HEART, THUMBS_UP, PARTYING_FACE, SLIGHTLY_SMILING_FACE
InquiryCategory: ACCOUNT_SUSPENSION_OR_WITHDRAWAL, LOGIN_AUTH_ERROR,
                 PIN_REGISTRATION_OR_PLAYBACK_ERROR, REPORT_SANCTION_APPEAL,
                 APP_BUG_OR_ERROR, OTHER
AdminAction: PIN_REPORT_DISMISS, PIN_PENALTY, PROFILE_REPORT_DISMISS,
             PROFILE_PENALTY, NICKNAME_REGENERATE, MEMBER_INTERNAL_CHANGE,
             MEMBER_EMAIL_VIEW, ADMIN_LOGIN, RANKING_TRACK_EXCLUDE, RANKING_TRACK_INCLUDE,
             GENRE_MAPPING_CHANGE, TRACK_GENRE_OVERRIDE,
             TRACK_VIDEO_CHANGE, TRACK_PLAYBACK_FAILURE_CLEAR,
             MAGAZINE_VISIBILITY, MAGAZINE_SYNC
AdminActionTargetType: PIN, MEMBER, TRACK, GENRE_MAPPING, MAGAZINE_POST
MagazineSyncStatus: SUCCESS, FAILED
~~~

| Enum | 표현하는 상태 | 저장 방식 |
|---|---|---|
| `MemberStatus` | 회원의 정상 이용·정지 상태. `WITHDRAWN`은 이전 정책(소프트 삭제) 탈퇴자와 재가입 제한 응답에만 쓰며, 현재 탈퇴는 회원을 하드 삭제한다 | `member.status`에 저장 |
| `PlaceSource` | 장소가 외부 장소 검색·주소 검색·지도 직접 선택 중 어느 경로로 만들어졌는지 구분 | `place.source`에 저장 |
| `PinSortType` | 장소별 곡에 등록된 PIN 목록을 인기순·최신순 중 어떤 기준으로 조회할지 표현 | API 요청용, DB에 저장하지 않음 |
| `PlaceTrackSort` | 장소의 곡 목록을 인기순·최신순 중 어떤 기준으로 조회할지 표현 | API 요청용, DB에 저장하지 않음 |
| `AvailabilityStatus` | 현재 위치와 장소·기존 PIN 상태를 바탕으로 PIN 등록 가능 여부와 불가 사유를 표현 | API 응답용 계산값, DB에 저장하지 않음 |
| `NicknameCheckFailReason` | 닉네임 사용 불가 사유를 길이·형식·금칙어·중복 기준으로 표현 | API 응답용 계산값, DB에 저장하지 않음 |
| `MemberRole` | 일반 회원, 관리자, 핀 등록·열람 예외를 가진 테스트 회원 | `member.role`에 저장 |
| `AuthProvider` | 회원이 인증한 소셜 로그인 제공자 | `social_account.provider`에 저장 |
| `TermsType` | 약관이 서비스 이용약관인지 개인정보 처리방침인지 구분 | `terms.type`에 저장 |
| `PinRegistrationStatus` | 현재 위치와 장소·기존 PIN 상태를 바탕으로 PIN 등록 가능 여부와 불가 사유를 표현 | API 응답용 계산값, DB에 저장하지 않음 |
| `ReportCategory` | 개인정보 노출·음란/유해·욕설/혐오 표현·상업적/홍보성·기타 신고 사유 | `report.category`에 저장 |
| `NotificationType` | 팔로우, PIN 등록, 좋아요, 저장 및 소식 등 인앱 알림 유형 구분 | `notification.type`에 저장 |
| `TodaySongStatus` | 오늘의 곡 게시 상태 | `today_song.status`에 저장 |
| `ReactionEmoji` | 반응용 이모지 7종 | `today_song_reaction.reaction_emoji_id`에 enum 이름을 저장하고 API에서는 소문자 ID를 사용 |
| `MoodEmoji` | 오늘의 곡을 등록할 때 선택하는 기분 이모지 12종 | `today_song.mood_emoji_id`에 enum 이름을 저장. API에서 이모지 ID와 표시 라벨을 반환 |
| `AdminAction` | 관리자가 한 처리의 종류(신고 반려·제재, 닉네임 재생성, 내부 계정 변경, 이메일 원문 열람, 관리자 로그인, 주간 랭킹 제외·해제, 장르 매핑·곡 장르 지정) | `admin_action_log.action`에 저장 |
| `AdminActionTargetType` | 관리자 처리 대상의 종류 | `admin_action_log.target_type`에 저장 |
| `PenaltyTargetType` | 벌점 처리 대상이 핀인지 프로필인지 구분 | `penalty_history.target_type`에 저장 |
| `PenaltySanction` | 벌점 처리 결과(1·3·5일 정지, 자동 탈퇴, v1 영구 제재) | `penalty_history.sanction`에 저장 |
| `InquiryCategory` | 계정 정지/탈퇴·로그인/인증 오류·PIN 등록/재생 오류·신고/제재 이의제기·앱 버그/오류·기타 문의 사유 | `inquiry.category`에 저장 |

음악 제공자는 화면에서 특정 서비스가 확정되지 않았으므로 track.provider에 문자열로 저장하고,
연동 서비스가 확정될 때 CHECK 제약 또는 Enum으로 좁힌다.

PIN의 피드 공개 여부는 두 가지 값만 필요하므로 Enum 대신 `pin.is_feed_public` Boolean 컬럼에 저장한다.

알림은 `type`에 따라 행위자와 대상 PIN 존재 여부가 갈린다. 첫 저장은 둘 다 필요하고, 누적 저장 마일스톤은 PIN과 `save_count`만 필요하다. 소식 알림에는 행위자와 PIN이 없다.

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
    subject_hash VARCHAR(64) NOT NULL,  -- HMAC-SHA256(provider:providerSubject)
    reason       VARCHAR(20) NOT NULL,  -- VOLUNTARY / PENALTY (운영 통계용)
    banned_at    TIMESTAMPTZ NOT NULL,
    expires_at   TIMESTAMPTZ NOT NULL,  -- banned_at + 14일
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
    itunes_genre      VARCHAR(100),  -- 곡 관리(ADM-07)용 iTunes primaryGenreName, 이전에 만든 곡은 null
    genre_override_id BIGINT,        -- 곡 단위 지정 장르(genre.id), 매핑 표보다 우선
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

-- 곡에 연결된 iTunes 곡 ID(ADM-07). 싱글판·앨범판처럼 ID가 달라도 같은 영상이면 한 곡이 되므로 모두 남긴다.
-- iTunes 곡 ID 하나는 곡 하나에만 연결한다(먼저 연결된 곡 유지).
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

-- 곡 장르 결정 우선순위: track.genre_override_id → genre_mapping → 없음(장르 집계 제외)
-- genre_id가 null이면 '매핑 안 함'으로 정한 장르, 행이 없으면 아직 정하지 않은 장르다.
-- 처음 만들 때 iTunes 장르 25개의 기본 매핑(ADM-07 부록)을 updated_by = 0(배포 시 입력)으로 넣는다.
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
    registered_on  DATE,         -- 등록일(KST). 제한 도입 전 핀은 NULL
    daily_limit_applies BOOLEAN NOT NULL DEFAULT TRUE, -- 등록 당시 하루 1회 한도 적용 여부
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

-- 일반 등록에 하루 1회 한도를 적용한다. 삭제된 핀도 그날 등록으로 센다.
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

INSERT INTO tag (name, display_order)
VALUES ('감성', 0),
       ('고독', 1),
       ('낭만', 2),
       ('몽환', 3),
       ('설렘', 4),
       ('신남', 5),
       ('위로', 6),
       ('잔잔', 7),
       ('청량', 8),
       ('힙함', 9);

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
    CONSTRAINT pk_pin_like PRIMARY KEY (pin_id, member_id),
    CONSTRAINT fk_pin_like_pin
        FOREIGN KEY (pin_id) REFERENCES pin (id) ON DELETE CASCADE,
    CONSTRAINT fk_pin_like_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_pin_like_member
    ON pin_like (member_id, created_at DESC);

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
    type         TEXT        NOT NULL,
    save_count   INTEGER,
    read_at      TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_notification PRIMARY KEY (id),
    CONSTRAINT fk_notification_recipient
        FOREIGN KEY (recipient_id) REFERENCES member (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notification_actor
        FOREIGN KEY (actor_id) REFERENCES member (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notification_pin
        FOREIGN KEY (pin_id) REFERENCES pin (id) ON DELETE RESTRICT,
    CONSTRAINT chk_notification_type
        CHECK (type IN ('FOLLOW', 'PIN_CREATED', 'PIN_LIKED', 'PIN_SAVED', 'PIN_SAVE_MILESTONE',
                        'WELCOME', 'FIRST_PIN_REMINDER', 'REPORT_RESOLVED', 'SUSPENSION_LIFTED')),
    CONSTRAINT chk_notification_actor_required
        CHECK ((actor_id IS NOT NULL) = (type IN ('FOLLOW', 'PIN_CREATED', 'PIN_LIKED', 'PIN_SAVED'))),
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

CREATE TABLE notification_settings (
    member_id BIGINT NOT NULL,
    like_and_save_enabled BOOLEAN NOT NULL DEFAULT true,
    follow_enabled BOOLEAN NOT NULL DEFAULT true,
    like_and_save_enabled_since TIMESTAMPTZ,
    follow_enabled_since TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_notification_settings PRIMARY KEY (member_id),
    CONSTRAINT fk_notification_settings_member FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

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
~~~

### today_song

작성자와 곡을 연결하고, 등록 시 선택한 `itunes_track_id`를 상세 재생 실패 보고에 제공한다.
공개 상태는 `status = ACTIVE`이고 현재 시각이 `expires_at`보다 이른 경우다.
만료 시각은 등록 시각으로부터 24시간 뒤이며, 보관·삭제 시각은 해당 상태로 바뀔 때 기록한다.

~~~sql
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
    CONSTRAINT pk_today_song PRIMARY KEY (id),
    CONSTRAINT fk_today_song_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_today_song_track FOREIGN KEY (track_id) REFERENCES track (id) ON DELETE RESTRICT,
    CONSTRAINT chk_today_song_itunes_track_id CHECK (itunes_track_id > 0),
    CONSTRAINT chk_today_song_clip_start CHECK (clip_start_ms >= 0),
    CONSTRAINT chk_today_song_status CHECK (
        (status = 'ACTIVE' AND archived_at IS NULL AND deleted_at IS NULL)
        OR (status = 'ARCHIVED' AND archived_at IS NOT NULL AND deleted_at IS NULL)
        OR (status = 'DELETED' AND archived_at IS NULL AND deleted_at IS NOT NULL)
    )
);

CREATE INDEX idx_today_song_member_status_expiry ON today_song (member_id, status, expires_at);
CREATE INDEX idx_today_song_member_archived_at ON today_song (member_id, archived_at)
    WHERE archived_at IS NOT NULL;
~~~

---

### today_song_reaction

곡별로 회원당 한 행을 유지합니다. 이모지를 교체해도 `created_at`은 유지됩니다. 목록과 상세의 최근 반응자 모두 최초 반응 시각을 사용합니다.

~~~sql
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
~~~

---

### weekly_track_ranking_snapshot / weekly_track_ranking_item

`weekly_track_ranking_snapshot`은 기준일(`base_date`)별 주간 곡 랭킹을 저장한다.
`weekly_track_ranking_item`은 스냅샷에 속한 곡의 순위, PIN 수, 장소 수, 대표 지역, 기타 장소 수와 재생 시작 시점(ms)을 저장한다.
스냅샷과 순위 항목은 1:N, 기존 `track`과 순위 항목은 1:N 관계이며, 항목의 두 FK는 모두 필수다.
`pin`·`place`에는 직접 FK를 두지 않고 집계값과 대표 지역을 저장한다. 두 FK는 `ON DELETE`·`ON UPDATE`를 지정하지 않아 기본 `NO ACTION`을 따른다.

기준일은 `uk_weekly_track_ranking_snapshot_base_date`로 유일하며,
동일 스냅샷 내 순위와 곡은 각각 `uk_weekly_track_ranking_item_snapshot_rank`, `uk_weekly_track_ranking_item_snapshot_track`으로 중복을 막는다.
PK와 UNIQUE 제약에 따른 인덱스 외에 `idx_weekly_track_ranking_item_track_id`로 곡별 항목 조회를 지원한다.

두 테이블의 `id`는 IDENTITY로 생성되며 PK이므로 NULL을 허용하지 않는다.
대표 지역 코드·이름만 NULL을 허용하고, 나머지 컬럼은 모두 필수다.
스냅샷의 `created_at`·`updated_at`은 `CURRENT_TIMESTAMP`를 기본값으로 가지며 Entity에서는 `BaseEntity`의 JPA Auditing으로 관리한다.
그 외 일반 컬럼에는 DB 기본값이 없고, 순위 항목에는 생성·수정 시각 및 Soft Delete 컬럼이 없다.
순위 범위(1~9), PIN 수(양수), 장소 수(1~PIN 수), 기타 장소 수(0~장소 수), 재생 시작 시점(0 이상)은 아래 CHECK 제약으로 보장한다.

~~~sql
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
~~~

### ranking_excluded_track

관리자가 어뷰징(특정 곡 반복 등록 등) 대응으로 주간 랭킹에서 뺀 곡이다(ADM-06).
랭킹 배치는 집계 전에 이 곡들을 거르며, 이미 만든 스냅샷은 다시 만들지 않는다. 제외를 해제하면 행을 지운다.
처리 관리자 계정이 지워져도 기록은 남아야 하므로 `admin_id`에는 FK를 두지 않는다.

~~~sql
CREATE TABLE ranking_excluded_track
(
    track_id   BIGINT      NOT NULL,
    admin_id   BIGINT      NOT NULL,
    reason     VARCHAR(200),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_ranking_excluded_track PRIMARY KEY (track_id),
    CONSTRAINT fk_ranking_excluded_track_track FOREIGN KEY (track_id) REFERENCES track (id)
);
~~~

### magazine_post / magazine_sync_state

홈 매거진(HM-05)에 쓰는 plimap_magazine 인스타그램 게시물이다(ADM-06).
게시물은 동기화로만 만들고 고치며, 관리자는 `visible`만 바꾼다. 새 게시물은 노출 ON으로 들어오고, 인스타그램에서 지운 게시물은 다음 동기화에서 지운다.
인스타그램 CDN 이미지 주소는 만료되므로 `thumbnail_url`·`image_urls`는 동기화할 때마다 덮어쓴다. 썸네일은 프로필 이미지와 같은 버킷의 `magazine/{uuid}`에 한 번 저장하고 `thumbnail_object_key`에 키를 남긴다. 저장에 실패한 새 게시물은 등록하지 않고, 키가 없는 기존 게시물은 `thumbnail_url`을 쓰다가 다음 동기화 때 저장한다.
`title`은 캡션에서 빈 줄·구분선·이모지만 있는 줄을 건너뛴 첫 문구이며 맨 앞 이모지는 뺀다. 문구가 없으면 null이고 `visible`과 관계없이 홈에서 제외한다. 슬롯은 저장하지 않고 조회 시 계산한다. 영상이 아닌 노출 게시물 중 NEW는 7일 이내 최신, POPULAR는 30일 이내 `like_count` 1위, STORY는 30일이 지난 게시물 중 `last_revisited_on`이 비었거나 가장 오래된 것이며, PICK은 나머지 중에서 조회할 때마다 랜덤으로 고른다(경과일은 KST 날짜 기준).
`last_revisited_on`은 STORY로 마지막에 재추천한 KST 날짜다. 그날 첫 홈 조회, 동기화, 노출 변경 때 오늘의 STORY에 기록하며, 오늘 날짜가 기록된 게시물을 하루 동안 유지한다.
`magazine_sync_state`는 마지막 동기화 결과를 담는 행 하나(`id = 1`)이며, 여러 인스턴스의 동기화를 이 행 잠금으로 순서대로 반영한다.

~~~sql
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

-- 마지막 동기화 결과. 행은 id = 1 하나만 둔다.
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

INSERT INTO magazine_sync_state (id) VALUES (1);

-- 동기화 실행 순번. 조회 전에 발급하고, applied_generation보다 작은 실행의 목록은 반영하지 않는다.
CREATE SEQUENCE magazine_sync_generation_seq;
~~~

### admin_action_log

관리자 활동 로그(ADM-08)다. 처리와 같은 트랜잭션에서 저장하므로 저장이 실패하면 처리도 롤백된다.
대상 회원이 탈퇴(하드 삭제)하거나 관리자 계정이 지워져도 남아야 하므로 `admin_id`·`target_member_id`에 FK를 두지 않는다.
`target_member_id`는 대상 회원으로 로그를 찾기 위한 값으로, 핀 제재는 작성자 ID를 담고 핀 신고 반려는 비운다.
이메일 원문·사진 URL 같은 개인정보는 저장하지 않는다.

~~~sql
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
~~~

### penalty_history

벌점 이력(ADM-05)이다. 핀·프로필 벌점 처리(v1 제재·v2 처리)와 같은 트랜잭션에서 한 줄씩 추가한다.
벌점은 초기화되지 않으므로 전체 이력을 보여 준다. 회원 탈퇴는 하드 삭제라 `ON DELETE CASCADE`로 함께 지운다.
처리 관리자 계정이 지워져도 이력은 남아야 하므로 `admin_id`에는 FK를 두지 않는다.

~~~sql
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
    resolved_report_count INT NOT NULL DEFAULT 0, -- 핀 벌점으로 핀과 함께 삭제된 신고 수
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_penalty_history_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_penalty_history_member_id_created_at ON penalty_history (member_id, created_at);
~~~

### member_withdrawal_record

대시보드의 이번 달 탈퇴 수(ADM-01)를 위한 기록이다. `withdrawn_ban`은 14일 뒤 지워지므로 따로 남긴다.
자발적 탈퇴·벌점 자동 탈퇴 때 회원 하드 삭제와 같은 트랜잭션에서 한 줄씩 추가한다.
회원을 특정할 수 있는 값은 저장하지 않고 사유(`WithdrawnBanReason`)와 시각만 둔다. 내부 계정·관리자의 탈퇴는 남기지 않는다.

~~~sql
CREATE TABLE member_withdrawal_record
(
    id           BIGSERIAL PRIMARY KEY,
    reason       VARCHAR(20) NOT NULL,
    withdrawn_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_member_withdrawal_record_reason CHECK (reason IN ('VOLUNTARY', 'PENALTY'))
);

CREATE INDEX idx_member_withdrawal_record_withdrawn_at ON member_withdrawal_record (withdrawn_at);
~~~

### pin_daily_count

대시보드 일별 핀 등록 수(ADM-01)를 위한 집계다. 회원 탈퇴는 핀을 하드 삭제하므로 핀 행을 세면 지난 날짜의 수가 줄어든다.
핀을 등록할 때 같은 트랜잭션에서 등록일(KST) 행에 1을 더한다. 내부 계정·관리자의 핀은 더하지 않는다.
처음 만들 때 남아 있는 핀(삭제된 핀 포함)으로 지난 날짜를 채웠다.

~~~sql
CREATE TABLE pin_daily_count
(
    registered_on DATE NOT NULL,
    pin_count     INT  NOT NULL,
    CONSTRAINT pk_pin_daily_count PRIMARY KEY (registered_on),
    CONSTRAINT chk_pin_daily_count_pin_count CHECK (pin_count >= 0)
);
~~~

---

## 변경 이력

| 버전    | 날짜         | 변경 내용                                                                                                                 |
|-------|------------|-----------------------------------------------------------------------------------------------------------------------|
| 0.1.0 | 2026-06-28 | Figma 화면 분석을 기반으로 PostgreSQL 14개 테이블을 설계하고 member·place·track·pin 도메인으로 구분, tag를 pin 도메인에 포함                          |
| 0.1.1 | 2026-06-28 | 매핑 테이블을 원본으로 유지하면서 place_track에 PIN·하트·북마크 수, pin에 따봉 수를 조회용 카운트 컬럼으로 추가                                              |
| 0.2.0 | 2026-06-28 | 위치를 PostGIS geography와 GiST 인덱스로 전환하고 화면 정렬 인덱스·고정 태그 카탈로그·API용 PIN Enum을 반영                                          |
| 0.3.0 | 2026-07-02 | 모든 JPA 엔티티에 BaseEntity 공통 시간 컬럼과 소프트 삭제 정책을 적용하고, updated_at 관리를 JPA Auditing으로 통일                                    |
| 0.3.1 | 2026-07-02 | Soft Delete를 member·place·place_track·pin에만 선택 적용하고, AWS RDS에서도 단일 애플리케이션 쓰기 구조인 동안 JPA Auditing을 유지하도록 정책 명확화        |
| 0.4.0 | 2026-07-04 | PIN 피드 공개 여부를 `is_feed_public` Boolean 컬럼으로 추가하고, 공개 PIN 조회 인덱스와 `place_track.public_pin_count` 집계 정책을 반영             |
| 0.4.1 | 2026-07-04 | 장소별 곡 북마크인 `place_track_bookmark`와 `place_track.bookmark_count`를 제거하고, 장소 자체를 저장하는 `place_bookmark`로 변경               |
| 0.5.0 | 2026-07-05 | member 테이블에 `name`(이름)·`introduction`(소개) 컬럼 및 CHECK 제약 추가, 팔로우 관계 관리를 위한 `member_follow` 테이블 추가, 로컬 DB 마이그레이션 섹션 추가  |
| 0.5.1 | 2026-07-12 | `place` 테이블에 nullable `category VARCHAR(100)` 컬럼 추가                                                                   |
| 0.5.2 | 2026-07-15 | 닉네임 최대 길이를 7자에서 10자로 확장(`VARCHAR(10)`, `chk_member_nickname_length`), 이름 최소 길이를 1자에서 2자로 강화(`chk_member_name_length`) |
| 0.6.0 | 2026-07-19 | pin에서 clip_end_ms를 삭제                                                                                                 |
| 0.6.1 | 2026-07-20 | AvailabilityStatus enum 수정                                                                                            |
| 0.7.0 | 2026-07-23 | 회원·공개 PIN 신고 이력을 위한 `report` 테이블과 `ReportCategory`를 추가하고 대상·상세 내용·중복 신고 제약을 반영                         |
| 0.8.0 | 2026-07-31 | 팔로우·PIN 등록·PIN 좋아요 알림(내소식)을 위한 `notification` 테이블과 `NotificationType`을 추가하고, 알림 유형별 대상 PIN 필수 여부 제약을 반영 |
| 0.9.0 | 2026-07-31 | 회원 탈퇴/벌점/정지/관리자 인가를 위해 member에 `join_provider`·`penalty_point`·`suspended_until`·`withdrawal_reason`·`role`·`report_count` 컬럼과 `MemberRole`·`WithdrawalReason` Enum 추가, pin에 신고 자동숨김용 `report_count` 컬럼 추가. 이미 삭제된 `clip_end_ms`를 참조하던 `chk_pin_clip_range` 문서 오류도 함께 제거 |
| 0.9.1 | 2026-07-31 | 자발적 탈퇴 시 마스킹 닉네임("플리맵사용자{memberId}")을 담기 위해 `nickname` 길이를 `VARCHAR(30)`으로 확장하고, 마스킹 전 원래 닉네임을 보존하는 `withdrawn_nickname VARCHAR(10)` 컬럼과 `chk_member_withdrawn_nickname_length` 제약 추가 |
| 0.9.2 | 2026-08-01 | `place`의 행정구역·정규화 주소와 `ADDRESS_SEARCH` 제약·인덱스를 반영하고, 누락된 관계와 API Enum을 보완했으며 삭제된 `clip_end_ms` 제약을 제거 |
| 0.10.0 | 2026-08-07 | 로그인 여부와 무관하게 접수하는 문의를 위한 `inquiry` 테이블과 `InquiryCategory`를 추가. `member_id`는 nullable(비로그인·탈퇴 회원은 null)이며 `ON DELETE SET NULL`로 연결 |
| 0.11.0 | 2026-08-12 | 관리자가 기간·사유를 직접 선택/작성하는 최종 제재 API를 위해 member에 `last_penalty_category`·`last_penalty_detail` 컬럼과 `report`와 동일한 카테고리·detail 정합성 제약 추가 |
| 0.11.1 | 2026-08-13 | 프론트가 "누적 N회차 (N일 정지)" 형태로 제재 상태를 표시할 수 있도록 member에 `last_penalty_period` 컬럼과 `SuspensionPeriod` 값 제약 추가 |
| 0.12.0 | 2026-11-02 | 회원 탈퇴 시 애플/구글 연결을 끊기(revoke) 위해 social_account에 provider refresh token을 AES-GCM으로 암호화해 담는 `encrypted_refresh_token` 컬럼 추가. 카카오는 어드민 키로 연결을 끊으므로 저장하지 않음 |
| 0.13.0 | 2026-11-29 | 오늘의 곡 등록·상세·보관·삭제를 위한 `today_song` 테이블 추가 |
| 0.14.0 | 2026-12-01 | 주간 곡 랭킹 스냅샷·순위 항목 테이블과 관계도, 기준일·스냅샷 내 순위 및 곡 유일성, CHECK 제약과 인덱스 반영 |
| 0.14.1 | 2026-12-02 | 탈퇴 하드 삭제로 member의 `withdrawn_nickname`·`join_provider`·`withdrawal_reason` 컬럼을 앱에서 더 이상 읽고 쓰지 않음. 무중단 배포 중 기존 revision이 이 컬럼을 쓰므로, 기존 revision이 트래픽·롤백 대상에서 빠진 뒤 후속 Migration으로 삭제 (정책 8) |
| 0.15.0 | 2026-12-03 | 관리자 활동 로그 `admin_action_log` 테이블과 `AdminAction`·`AdminActionTargetType` Enum 추가 (ADM-08) |
| 0.16.0 | 2026-12-07 | member에 내부 계정 `is_internal`·최근 접속 `last_active_at` 컬럼 추가, 벌점 이력 `penalty_history` 테이블과 `PenaltyTargetType`·`PenaltySanction` Enum 추가 (ADM-05) |
| 0.17.0 | 2026-12-07 | 대시보드 탈퇴 통계용 `member_withdrawal_record` 테이블, 일별 핀 등록 수 `pin_daily_count` 테이블 추가 (ADM-01) |
| 0.18.0 | 2026-12-08 | 주간 랭킹 제외 곡 `ranking_excluded_track` 테이블과 `AdminAction`(랭킹 제외·해제)·`AdminActionTargetType.TRACK` 추가 (ADM-06) |
| 0.19.0 | 2026-12-08 | track에 iTunes 장르 `itunes_genre` 컬럼, 곡별 iTunes 곡 ID 연결 `track_itunes_link` 테이블 추가 (ADM-07 선행) |
| 0.20.0 | 2026-12-08 | 장르 매핑 `genre_mapping` 테이블, track 곡 단위 장르 `genre_override_id`·`idx_track_itunes_genre` 추가 (ADM-07) |
| 0.21.0 | 2026-12-08 | 관리자 활동 로그 `action`에 곡 영상 교체·재생 실패 캐시 초기화 값 추가, track `provider_track_id`는 관리자 영상 교체로만 변경 (ADM-07) |
| 0.22.0 | 2026-12-08 | `MemberRole.TESTER`와 역할 CHECK 제약 추가. TESTER의 500m 밖 PIN 등록·열람과 하루 여러 건 등록을 허용하고, `pin.daily_limit_applies`와 부분 유니크 인덱스로 일반 등록의 일일 한도 유지 (#424) |
| 0.23.0 | 2026-12-18 | 홈 매거진 `magazine_post`·`magazine_sync_state` 테이블, 동기화 순번 `magazine_sync_generation_seq`와 관리자 활동 로그 `action`(`MAGAZINE_VISIBILITY`, `MAGAZINE_SYNC`)·`target_type`(`MAGAZINE_POST`) 값 추가 (HM-05, ADM-06) |
| 0.24.0 | 2026-12-19 | FCM 발송 제한 이력을 위한 `notification_push_admission`·`notification_push_pin_gate` 추가. `notification_push_outbox`에 발송 제한 사유와 야간 묶음 자기 참조 FK를 추가하고, 기존 한도 초과 Outbox와 미발송 Delivery를 종료 (#453) |
| 0.25.0 | 2026-12-19 | `notification`에 저장·소식 유형 6개와 nullable `save_count` 추가. 유형별 행위자 및 PIN 필수 여부와 저장 마일스톤 값 제약 반영 (#458) |
| 0.26.0 | 2026-12-19 | `place`의 최초 PIN 상태 및 참조, `pin_save_milestone` 단계 이력, 첫 저장 회수 사유와 저장 푸시의 야간 묶음 제약 추가 (#458) |
| 0.27.0 | 2026-12-19 | 가입 안내 이력 `notification_onboarding`, 삭제와 독립적인 최초 PIN 등록 이력 `notification_first_pin`, 신고별 처리 알림 이력 `notification_report_resolution` 추가 (#458) |
| 0.28.0 | 2026-12-19 | `notification_suspension_episode` 추가. 제재 회차 UUID와 해제 이력을 저장하고 회원별 열린 회차를 하나로 제한하며, 회원 물리 삭제 시 정리 (#458) |
| 0.28.1 | 2026-12-22 | 사용을 중단한 member의 `withdrawn_nickname`·`join_provider`·`withdrawal_reason` 컬럼과 관련 CHECK 제약 4개, `WithdrawalReason` Enum 설명 삭제 (#412) |
| 0.29.0 | 2026-12-22 | `magazine_post`에 좋아요 수 `like_count`와 마지막 재추천 날짜 `last_revisited_on` 추가, 슬롯별 선정 기준 반영 (HM-05, #474) |
| 0.30.0 | 2026-12-22 | `magazine_post`에 자체 스토리지 썸네일 키 `thumbnail_object_key` 추가, 타이틀 추출 규칙 변경 (HM-05, #475) |
| 0.31.0 | 2026-12-26 | 오늘의 곡 반응 테이블과 최초 반응순 조회 인덱스 추가 (#389) |

## 저장 알림 데이터

- `place.first_pin_state`는 `LEGACY_PENDING`, `UNREGISTERED`, `ACTIVE`, `DISABLED` 상태를 가진다. `ACTIVE`만 nullable FK `first_pin_id`를 보유하며 최초 PIN 삭제 시 연결을 해제하고 영구 중단한다.
- `pin_save_milestone`의 PK는 `(pin_id, step)`이다. 단계는 1, 5, 10, 50, 100만 허용하고, `event_id`는 유일하다. 인앱 보관 만료로 이력이 삭제되지 않으며 PIN 물리 삭제 시에는 함께 정리한다.
- 저장 관계는 기존 `place_bookmark`를 사용한다. 배포 초기화와 최초 PIN 확인 절차는 [알림 생명주기 정책](policy/NOTIFICATION_LIFECYCLE.md#저장-알림-초기화-및-활성화)을 따른다.

## FCM Outbox 및 Delivery

`V202612141900__add_notification_push_delivery.sql` 기준이다.

| 테이블 | 주요 컬럼 및 제약 |
|---|---|
| notification_push_outbox | 기존 후보 정보 외 deliveries_initialized BOOLEAN NOT NULL DEFAULT false, lease_id UUID nullable, lease_until TIMESTAMPTZ nullable |
| notification_push_delivery | id BIGINT PK, outbox_id BIGINT NOT NULL, session_id UUID NOT NULL, registration_version UUID NOT NULL |
| Delivery 처리 정보 | status VARCHAR(20), attempts INTEGER >= 0, next_attempt_at TIMESTAMPTZ, failure_reason VARCHAR(40) nullable, created_at 및 updated_at |
| 관계 | Outbox 1 : N Delivery. fk_push_delivery_outbox는 ON DELETE CASCADE |
| 중복 방지 | uk_push_delivery_session UNIQUE(outbox_id, session_id) |
| 조회 인덱스 | Outbox의 PENDING 조건부 available_at/id 인덱스, Delivery의 outbox_id/status/next_attempt_at 인덱스 |

Delivery는 FCM 토큰을 복제하지 않는다. session_id와 registration_version은 발송 당시 등록의 스냅샷이며
fcm_session에 대한 FK는 없다. 세션 삭제와 별개로 시도 결과를 보존하고, 발송 직전 현재 등록을 확인한다.

```mermaid
erDiagram
    notification_push_outbox ||--o{ notification_push_delivery : "ON DELETE CASCADE"
    notification_push_outbox {
        bigint id PK
        boolean deliveries_initialized
        uuid lease_id
        timestamptz lease_until
    }
    notification_push_delivery {
        bigint id PK
        bigint outbox_id FK
        uuid session_id
        uuid registration_version
        varchar status
        integer attempts
        timestamptz next_attempt_at
        varchar failure_reason
    }
```

## FCM 발송 제한 및 야간 묶음

```mermaid
erDiagram
    member ||--o{ notification_push_admission : "ON DELETE CASCADE"
    member ||--o{ notification_push_pin_gate : "ON DELETE CASCADE"
    notification_push_outbox o|--o{ notification_push_outbox : "digest_parent_id ON DELETE CASCADE"
    notification_push_admission {
        bigint member_id PK,FK
        date quota_date PK
        bigint outbox_id PK
        timestamptz admitted_at
    }
    notification_push_pin_gate {
        bigint member_id PK,FK
        bigint pin_id PK
        timestamptz next_allowed_at
        bigint last_outbox_id
    }
    notification_push_outbox {
        bigint id PK
        varchar admission_block_reason
        timestamptz admission_blocked_at
        bigint digest_parent_id FK
    }
```

