# 알림 조회 및 보관 정책

## API 계약

모든 API는 기존 Bearer Access Token 또는 쿠키 인증과 `ApiResponse`를 사용한다. 기존 정지·탈퇴 접근 제한 및 쿠키 요청의 CSRF 정책도 유지한다.

| Method | Endpoint | 요청 및 응답 |
| --- | --- | --- |
| GET | `/api/v1/notifications` | 기존 `pageSize`, `cursor` 유지. 선택적 `category=ALL\|MAJOR\|SERVICE`, 기본 ALL. 기존 페이지·Item 구조 유지 |
| PATCH | `/api/v1/notifications/{notificationId}/read` | 양수 ID, 본문 없음. HTTP 200, `NOTIFICATION_READ_SUCCESS`, `result: null` |
| PATCH | `/api/v1/notifications/read-all` | 본문 없음. HTTP 200, `NOTIFICATION_ALL_READ_SUCCESS`, `result: {"readThrough":"2026-12-14T03:30:00Z"}` |
| GET | `/api/v1/notifications/unread-count` | HTTP 200, `NOTIFICATION_UNREAD_COUNT_RETRIEVED_SUCCESS`, `result: {"unreadCount":12}` |
| GET | `/api/v1/notifications/settings` | HTTP 200, `NOTIFICATION_SETTINGS_RETRIEVED_SUCCESS`, `result: {"likeAndSaveEnabled":true,"followEnabled":true}` |
| PATCH | `/api/v1/notifications/settings` | 전달한 boolean 필드만 변경. HTTP 200, `NOTIFICATION_SETTINGS_UPDATED_SUCCESS`, 변경 후 두 설정 반환 |

- MAJOR는 좋아요·팔로우·첫 저장·저장 마일스톤, SERVICE는 환영·첫 PIN 등록 유도·신고 처리 완료·이용 제한 해제를 조회한다. 신규 유형의 생성은 후속 단계에서 연결한다. PIN_CREATED는 ALL에서만 제공한다.
- 필터를 바꿀 때는 이전 커서를 폐기한다. 응답에 category 필드를 새로 추가하지 않는다.
- 개별 읽음의 타인 소유·미존재·회수·차단·핀 숨김·만료는 모두 HTTP 404 `COMMON_404_NOT_FOUND`다.
- 0 이하 알림 ID는 HTTP 400 `COMMON_400_VALIDATION_FAILED`(`알림 ID는 1 이상이어야 합니다.`), ID 및 category 형식 오류는 `COMMON_400_TYPE_MISMATCH`다.
- 전체 읽음은 readThrough 이하에 생성된 가시 알림만 처리한다. 동시 생성 알림이 있을 수 있으므로 응답 후 목록·미읽음 수를 다시 조회한다.
- 전체 읽음은 회원 락 획득 후 DB `clock_timestamp()`를 한 번 조회하며, 이 시각을 생성 시각 비교·최초 읽음 시각·만료 판정 및 응답의 `readThrough`에 동일하게 사용한다. 기존 읽음 시각은 덮어쓰지 않는다.
- 모든 Notification 생성 경로는 DB 시각을 사용한다. 좋아요는 기존 DB 기본값, FOLLOW·PIN_CREATED는 Notification 전용 DB 생성 타임스탬프를 사용한다.
- 기존 SSE 이벤트와 actorCount를 유지한다. 읽음·삭제 전용 SSE 이벤트는 추가하지 않는다.
- 서버는 실제 미읽음 수를 반환한다. 99+ 문자열과 iOS 아이콘 배지 숫자 표시는 FE 정책으로 구분한다.

전달받은 이전 API 명세의 경로·필터 값·응답 코드 및 필드와 일치한다. 보관 정책에 따라 30일 만료도 읽음 404 대상에 포함한다.

## 가시성 및 읽음

### 저장 알림 초기화 및 활성화

- `PIN_SAVE_NOTIFICATIONS_ENABLED` 기본값은 false다. 최초 PIN 추적은 이 설정과 독립적으로 시작한다. Migration 이전 장소는 `LEGACY_PENDING`으로 두며 남아 있는 PIN의 순서로 자동 활성화하지 않는다.
- Migration 및 리비전 전환 전에 장소 생성과 PIN 등록·삭제를 일시 중지하고 구버전의 진행 중 쓰기가 모두 종료됐는지 확인한다. 구버전은 최초 PIN 상태를 기록하지 않으므로 이 쓰기를 혼용하면 안 된다. 권한 있는 운영 작업에서 최초 등록을 입증한 장소와 PIN을 대조한 뒤 유효한 최초 PIN만 지정하고, 삭제됐거나 입증할 수 없는 장소는 `DISABLED`로 종결한다. 최초 PIN 삭제 이후에는 등록을 승계하지 않는다.
- 같은 적용 시점의 저장 수를 사용하려면 전환 중 북마크 변경, PIN 및 회원 삭제를 잠시 중지한다. `PlaceBookmarkCommandService.initializeVerifiedFirstPin`은 검증된 PIN 지정과 기존 단계 소진을 함께 수행한다. 이미 활성 상태인 장소의 기존 단계는 `initializeActiveMilestones`로 소진하고, 입증되지 않은 장소는 `disableUnverifiedFirstPin`으로 종결한다. 이 진입점은 내부용이며 현재 배포에는 호출용 공개 API나 운영 잡이 없다.
- 활성화 전에 집계 결과가 최초 등록자 본인을 제외한 현재 `place_bookmark` 행 수와 일치하는지 검증한다. 이전 도달 단계에는 알림을 만들지 않는다. 모든 쓰기가 동일한 호환 리비전에서 처리될 때 설정을 켜고 쓰기를 재개한다. 운영 호출 방법과 근거 데이터는 초기화 작업에서 정한다.
- 활성화 이후 생성한 장소에서 최초 PIN 등록 전에 쌓인 저장도 최초 PIN 등록 트랜잭션에서 소급 알림 없이 소진한다. 롤백 시에는 저장 알림 생성을 끄고, 신규 저장 타입을 모르는 Worker로 트래픽을 돌리기 전에 Outbox와 Worker를 중지한다. 생성 플래그를 끄는 것만으로 기존 대기 푸시는 취소되지 않는다.
- 저장 관계 변경, 단계 이력, 인앱 알림과 Outbox는 동일한 DB 트랜잭션에서 처리한다. 알림 저장 실패는 저장 트랜잭션도 롤백한다. SSE는 커밋 이후에 전송한다. 신고 숨김 상태에서는 집계와 단계 소진만 계속한다.
- 생성이 꺼진 동안에는 저장 알림의 락을 획득하지 않고 장소 북마크를 변경한다. 다만 저장 취소로 이전에 생성된 미읽음 첫 저장 알림이나 대기 후보를 회수해야 하면 기존 회수 경로를 사용한다. 이미 FCM이 수락한 푸시는 회수할 수 없다.
- 저장 알림을 처리할 때 PIN이 이미 잠겨 있으면 회원 락을 해제하고 별도 트랜잭션에서 PIN만 기다린 뒤 재시도한다. 탈퇴의 신고 정리가 PIN을 먼저 잠그고 피신고 회원을 갱신할 때 서로의 락을 기다리지 않도록 한다.

- 목록, 미읽음 수, 개별·전체 읽음은 같은 가시성 조건을 사용한다.
- 본인 수신 알림 중 회수되지 않았고 양방향 차단이 없으며 생성 후 30일 미만인 알림만 대상이다.
- 연결된 핀이 삭제되거나 신고 누적 숨김 기준에 도달한 알림도 제외한다.
- 행위자가 없는 알림에도 수신자, 회수, 만료 및 관련 PIN 가시성 조건을 적용한다.
- `PIN_CREATED`는 기획 분류 확정 전까지 전체 목록에서만 기존 동작을 유지한다.
- 읽음 요청은 최초 `read_at`을 유지한다. 숨겨진 알림 및 타인의 알림은 개별 읽음 대상이 아니다.
- 미읽음 수는 묶음의 행위자 수가 아닌 알림 행 수이며, 99개를 넘더라도 실제 개수를 사용한다.
- 읽음 처리로 Outbox 및 Delivery 상태를 바꾸지 않는다. 좋아요 추가·팔로우 복구 시 기존 읽음 유지 정책도 변경하지 않는다.
- 목록 정렬과 커서는 기존 `created_at DESC, id DESC`를 유지한다. 시간은 UTC ISO 8601이며 상대시간 표시는 FE 책임이다.
- 목록 및 SSE `notification` 이벤트의 `actorCount`는 좋아요 알림에서 표시 행위자 수, 다른 유형에서 null이다.
- 목록과 SSE에서 `saveCount`는 `PIN_SAVE_MILESTONE`의 도달 인원(5, 10, 50, 100)이며 다른 유형은 null이다. 행위자 없는 알림은 행위자 ID·닉네임·이미지가 null이고 두 팔로우 값은 false다.

## 30일 보관 및 정리

- 기준은 `created_at`이며 묶음 갱신 시각 또는 읽음 시각으로 보관 기간을 연장하지 않는다.
- `created_at <= 현재 시각 - 30일`이면 조회·집계·읽음 대상에서 제외한다.
- 기존 공통 스케줄러에서 시작 60초 후부터 60초 간격으로 최대 100건을 삭제한다.
- 최초 후보 조회에는 잠금이 없으므로 여러 인스턴스가 동일한 만료 후보를 조회할 수 있다.
- 기존 회원 락과 삭제 시 후보 ID·만료 조건 재검증으로 삭제 정합성을 유지한다. 삭제 단계의 기존 `FOR UPDATE SKIP LOCKED`는 유지하지만 인스턴스별 서로 다른 후보 처리를 보장하지 않는다.
- 중복 후보 조회 및 회원 락 대기가 발생할 수 있으며, 다른 인스턴스가 먼저 삭제하면 후행 실행의 삭제 결과가 0건일 수 있다.
- 만료 후보의 수신·표시 행위자 회원을 ID 오름차순으로 먼저 잠그고 후보 ID와 만료 조건을 재검증한다. 언팔로우·차단의 회원→알림 잠금 순서와 맞춰 FK의 팔로우 이력 갱신 경합을 줄인다.
- `V202612152000__index_notification_retention.sql`은 `(created_at, id)` 인덱스만 추가한다. 기존 Migration과 데이터는 수정하지 않는다.
- 기존 FK에 따라 좋아요 기여 이력은 삭제된다. Outbox 및 팔로우 이력의 알림 참조만 null이 되며 행 자체는 유지된다.
- Delivery는 Outbox에 연결되어 있으므로 알림 삭제로 삭제되거나 발송 상태가 변경되지 않는다.
- 팔로우 이력의 `unfollowed_at`, `blocked_at`은 보존되므로 24시간 재발송 제한 및 차단 이력은 알림 보관 기간과 독립적이다.
- 24시간 내 재팔로우여도 생성 후 30일이 지난 알림은 복구/재사용하지 않는다. 물리 삭제된 경우와 동일하게 새 인앱을 생성하되 푸시는 계속 억제한다. 기존 생성 시각은 변경하지 않으며 SSE 전송 시에도 만료를 확인한다.
- Cloud Run 요청 기반 CPU에서는 정리 주기를 보장하지 않는다. 실행이 늦어져도 만료 알림은 API에 노출되지 않으며 다음 실행에서 정리를 이어간다.
- 새 외부 스케줄러, GCP 리소스 및 배포 설정은 추가하지 않는다.

## Migration 적용 시 유의사항

추가 인덱스는 기존 Flyway 트랜잭션에서 생성된다. 운영 데이터가 많으면 생성 동안 쓰기 대기가 발생할 수 있으므로 머지 후 배포 전 데이터 규모와 적용 시간을 확인해야 한다.

## 푸시 수신 설정

- `likeAndSaveEnabled`: 좋아요·최초 저장·누적 저장 푸시 통합 설정. `followEnabled`: 팔로우 푸시 설정.
- 두 값 모두 기본 true다. 설정 행이 없는 기존·신규 회원도 true로 조회하며 첫 변경 시 저장한다. `V202612152100__create_notification_settings.sql`은 회원 FK CASCADE를 가진 설정 테이블만 추가한다.
- PATCH에서 생략한 필드는 유지한다. `{}`는 `COMMON_400_VALIDATION_FAILED` / `변경할 알림 설정을 하나 이상 입력해 주세요.`, 명시적 null은 같은 코드 / `알림 설정은 null일 수 없습니다.`다. boolean이 아닌 필드 타입이나 잘못된 JSON은 `COMMON_400_MALFORMED_JSON`이다.
- 인증 회원 ID만 사용하며 정지·탈퇴 접근 제한은 기존 정책을 유지한다. OS 알림 권한은 별도로 관리한다.
- OFF여도 인앱 생성·조회·SSE는 유지하고 필수 푸시는 설정 대상에서 제외한다.
- 설정을 변경해도 대기 후보는 유지한다. 발송 시점에 OFF인 일반 후보는 종료하고, 야간 묶음은 OFF인 원본을 제외한다. 발송 전에 ON으로 변경하면 대기 후보에 새 설정이 적용된다.
- 주간 후보 생성 시에는 원본 이벤트 발생 시각과 재활성화 시각을 비교한다. 원본 시각이 야간인 좋아요·팔로우에는 주간 재활성화 시각 검사를 적용하지 않는다. 08:00 이후 처리되더라도 원래 묶음의 확정 시각과 10:00 마감을 적용한다. 같은 ON 값 재요청은 재활성화 시각을 갱신하지 않는다.
- 재활성화 시각은 회원 잠금 획득 후 PostgreSQL `clock_timestamp()`에서 읽어 원본 좋아요·팔로우 이벤트와 같은 DB 시계를 사용한다. 이 판정에는 애플리케이션 Clock을 사용하지 않는다.
- 설정 변경과 발송 준비는 기존 회원 행 잠금으로 직렬화한다. 원본 행위 취소·차단·탈퇴와 같은 기존 종료 상태는 유지한다. 야간 묶음의 읽음 제외와 푸시 계약은 [FCM_WORKER.md](FCM_WORKER.md)를 따른다.

### Notification 시간원

- 좋아요 native INSERT는 기존 DB 기본값을 유지한다. FOLLOW/PIN_CREATED의 JPA 생성은 Notification 내부의 DB 생성 타임스탬프를 사용하며 전역 BaseEntity/Auditing을 상속하지 않는다. 기존 행은 변경하지 않는다.
- 생성 시각은 PostgreSQL current_timestamp(트랜잭션 시작 시각), 가시성·읽음·SSE·정리 기준은 DB clock_timestamp()를 사용한다. JVM Clock과 무관하며 UTC Instant 응답을 유지한다.
- 목록/집계/개별 읽음은 작업당 한 번 기준 시각을 조회한다. 전체 읽음은 회원 락 이후 조회한 동일 시각을 만료 비교, created_at 상한, read_at 및 readThrough에 사용한다.
- SSE는 커밋 이후 전송 묶음당 한 번 DB 시각을 조회한다. 정리는 배치 시작의 DB 만료 기준을 후보 조회와 회원 락 이후 DELETE 조건 재검증에 동일하게 적용한다. 정확히 30일인 행은 만료된다.
- 이전 JVM 시계 오차로 미래 created_at이 저장된 기존 행은 자동 보정하지 않는다. 전체 읽음의 created_at <= readThrough 조건 때문에 DB 시각이 따라잡기 전에는 해당 행이 전체 읽음에서 제외될 수 있다.
