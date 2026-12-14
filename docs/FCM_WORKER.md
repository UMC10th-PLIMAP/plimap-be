# FCM 발송 Worker

`FCM_WORKER_ENABLED` 기본값은 false이며 `FCM_ENABLED`도 true여야 Worker Bean이 생성된다.
`FCM_OUTBOX_ENABLED`는 신규 후보 생성만 제어한다. Worker를 켜면 기존의 유효한 후보도 처리한다.
전체 발송 정책과 실기기 검증을 완료한 뒤에만 활성화한다.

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
호출이 120초 임대를 넘기면 다른 Worker와 외부 호출이 중복될 수 있으므로 활성화 전 SDK 호출 시간 상한을 검증해야 한다.
개별 호출이 120초 미만이어도 여러 기기의 누적 처리 시간으로 임대가 만료될 수 있다.
운영 활성화 전 SDK 호출 시간 상한과 임대 갱신 방식의 필요성을 검증해야 한다.
선점 전 전체 취소 정리는 같은 Delivery 행의 잠금 대기를 유발하고 처리량을 낮출 수 있다.
대량 취소 정리를 제한된 배치로 처리하는 최적화는 후속 작업이며 이번 변경에는 포함하지 않는다.
검증과 외부 호출 사이의 로그아웃·차단·탈퇴는 원자적으로 묶을 수 없고 이미 수락된 푸시를 회수할 수 없다.
토큰 갱신 이후 기존 버전의 Delivery는 취소하며 새 버전으로 자동 재발송하지 않는다.
일일 상한, 시간당 제한, 야간 보류, 수신 설정은 후속 단계다.
