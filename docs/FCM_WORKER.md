# FCM 발송 Worker

`FCM_WORKER_ENABLED` 기본값은 false이며 `FCM_ENABLED`도 true여야 Worker Bean이 생성된다.
`FCM_OUTBOX_ENABLED`는 신규 후보 생성만 제어한다. Worker를 켜면 기존의 유효한 후보도 처리한다.
전체 발송 정책과 실기기 검증을 완료한 뒤에만 활성화한다.

## 수신 설정 검증

- 좋아요·저장은 `likeAndSaveEnabled`, 팔로우는 `followEnabled`를 적용하며 기본 ON이다. 필수 푸시는 수신 설정 대상이 아니다.
- Outbox 생성 시 설정과 원본 이벤트 시각을 확인한다. OFF 후 ON 전환 시각보다 오래된 지연 이벤트는 후보를 생성하지 않는다.
- 재활성화 시각은 회원 잠금 이후 DB `clock_timestamp()`로 기록하며 원본 이벤트와 동일한 시계를 사용한다.
- Worker는 기존 `isEligible` 경로에서 최초 발송 및 각 재시도 준비 직전에 현재 설정을 확인한다. 세션·토큰 등록 버전 등 기존 검증은 유지한다.
- OFF 변경은 설정 저장과 대기 Outbox/미발송 Delivery 취소를 같은 트랜잭션에서 수행한다. ON 전환으로 CANCELLED를 복구하지 않는다.
- SENDING은 보존하여 유효 임대의 수락/실패 결과를 기록한다. 부모가 취소된 경우 추가 RETRY는 CANCELLED로 종료한다.
- 발송 준비 검증과 외부 HTTP 호출은 원자적이지 않다. 이미 준비/진행 중인 요청이나 FCM이 수락한 메시지는 OFF 변경으로 회수할 수 없다.
- 인앱 알림·SSE 및 FCM 활성화 기본값은 변경하지 않는다. 저장/필수 유형의 실제 생성 및 Worker 지원 확대는 별도 작업이다.

Worker는 기존 Spring 스케줄러에서 5초 간격으로 한 Outbox를 처리한다.
FCM 전용 TaskScheduler를 사용하며 SSE heartbeat 및 세션 정리의 공통 스케줄러와 실행 스레드를 분리한다.
공통 스케줄러는 기존 Boot builder의 설정을 그대로 사용한다.
Cloud Run의 요청 기반 CPU 환경에서는 요청이 없을 때 실행 시각을 보장할 수 없다.
운영 활성화에는 인스턴스 기반 CPU와 최소 인스턴스 유지 또는 별도의 반복 실행 환경 검토가 필요하다.
이번 변경에는 GCP 리소스와 배포 설정 변경을 포함하지 않는다.

## 상태 및 재시도

- Outbox는 처리 중에도 PENDING이며 UUID 임대와 120초 만료 시각을 사용한다.
- 취소 정책은 선점된 PENDING에도 적용한다. CANCELLED는 다시 활성화하지 않는다.
- 만료는 EXPIRED로 종료한다. 모든 Delivery가 끝나면 COMPLETED이며 기기 수신 성공을 의미하지 않는다.
- 최초 처리 시 유효 세션을 한 번 스냅샷한다. 세션당 Delivery 하나이며 등록 버전도 고정한다.
- Delivery는 PENDING에서 SENDING으로 전환한 뒤 ACCEPTED, FAILED, RETRY 또는 CANCELLED가 된다.
- UNAVAILABLE은 30초, 60초, QUOTA_EXCEEDED는 60초, 120초 후 재시도하며 총 시도는 3회다.
- 임대 만료 시 SENDING을 RETRY로 복구한다. 이전 임대의 결과 저장은 거부한다.
- 발송 직전 현재 후보, 회원, 차단, 핀, 관계, 세션 및 등록 버전을 확인한다.
- FCM 호출은 DB 트랜잭션 밖에서 수행한다. UNREGISTERED는 기존 버전 조건부 삭제를 사용한다.

## payload

현재 FOLLOW와 PIN_LIKED만 처리한다. data는 문자열 값으로 schemaVersion, pushId,
type, sentAt, landing과 존재하는 notificationId를 담는다.
FOLLOW는 actorId와 MEMBER_FEED, PIN_LIKED는 pinId와 PIN_DETAIL을 사용한다.
OS 표시 본문에는 닉네임을 포함하지 않는 공통 문구를 사용하며 최종 문구는 기획 확인이 필요하다.

## 한계

FCM 수락 직후 결과 저장 전에 중단되면 같은 푸시가 재발송될 수 있다.
임대 보호는 전체 시도 제한 및 잔여 임대 검사에 의존하므로 운영 활성화 전 실제 환경에서 검증해야 한다.
개별 호출이 120초 미만이어도 여러 기기의 누적 처리 시간으로 임대가 만료될 수 있다.
잔여 임대가 부족하면 다음 선점으로 작업을 넘기며 장기 프로세스 정지는 별도 한계로 남는다.
선점 전 전체 취소 정리는 같은 Delivery 행의 잠금 대기를 유발하고 처리량을 낮출 수 있다.
대량 취소 정리를 제한된 배치로 처리하는 최적화는 후속 작업이며 이번 변경에는 포함하지 않는다.
검증과 외부 호출 사이의 로그아웃·차단·탈퇴는 원자적으로 묶을 수 없고 이미 수락된 푸시를 회수할 수 없다.
토큰 갱신 이후 기존 버전의 Delivery는 취소하며 새 버전으로 자동 재발송하지 않는다.
일일 상한, 시간당 제한, 야간 보류, 수신 설정은 후속 단계다.

## 리뷰 후 취소·만료 및 재시도 처리

유효 임대를 가진 SENDING은 취소 정리에서 보존한다. 취소 또는 만료 후에도 해당 임대의 ACCEPTED/FAILED 결과를 기록하며,
재시도가 필요한 결과는 CANCELLED로 종료한다. 만료된 이전 임대의 결과는 계속 거부한다.
선점은 expires_at이 현재보다 미래인 후보만 대상으로 한다. 만료 상태 전이는 회당 최대 100건을 SKIP LOCKED로 처리한다.

INTERNAL(500), UNAVAILABLE(503), QUOTA_EXCEEDED(429)를 재시도 대상으로 분류한다.
Retry-After의 초 단위 및 RFC 1123 날짜를 해석하며 기존 backoff보다 늦은 시각을 적용한다.
없거나 유효하지 않은 헤더는 기존 backoff를 사용한다. 429는 최소 60초부터 시작하며 최대 Worker 시도는 3회다.

## HTTP v1 단일 요청

FcmSendService 인터페이스는 유지하고 발송 구현체만 ADC 기반 HTTP v1 단일 POST로 교체했다.
Firebase SDK 의존성은 유지하지만 실제 발송에는 FirebaseMessaging.send를 호출하지 않는다.
기존 Cloud Run 실행 서비스 계정과 FCM IAM 권한을 재사용하며 서비스 계정 JSON 키는 추가하지 않는다.

전용 Apache HttpClient 5에서 자동 재시도, 자동 리다이렉트 및 인증 challenge 재실행을 비활성화한다.
ADC는 firebase.messaging scope로 사용하고 자격 증명을 재사용한다.
연결 5초, 연결 풀 대기 2초, 소켓/응답 10초 제한을 설정한다.
ADC 토큰 갱신과 HTTP 응답 본문 수신을 포함한 전체 전송 시도는 20초로 제한한다.
시간 초과와 인터럽트 시 요청과 실행 Future를 취소한다.
ADC 갱신이 인터럽트에 늦게 반응해도 취소/마감시간을 확인해 메시지를 나중에 발송하지 않는다.
HTTP 401이나 리다이렉트 이후 구현체 내부에서 메시지를 다시 보내지 않는다.
FCM 응답 name을 기존 인터페이스의 수락 ID로 반환하며 오류/Retry-After는 기존 Worker 정책으로 전달한다.

발송 준비 시 유효 임대가 30초 이상 남았는지 확인한다.
부족하면 Delivery 상태 및 시도 횟수를 유지하고, 임대를 반환해 다음 선점에서 이어 처리한다.
기기별 임대 갱신과 DB 스키마 변경은 수행하지 않는다.
프로세스의 긴 정지나 FCM 수락 직후 결과 저장 전 중단으로 인한 중복은 여전히 가능하다.
timeout과 요청 취소도 이미 FCM이 수락한 메시지를 회수하지는 못한다.
