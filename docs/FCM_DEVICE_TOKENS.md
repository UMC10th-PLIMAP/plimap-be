# FCM 기기 토큰 API

앱 로그인과 재발급의 JSON 형식은 기존과 같습니다. FCM_SESSION_ENABLED가 켜진 상태에서 새 앱 로그인으로 발급하는 두 JWT에는 동일한 `fcmSessionId`가 포함됩니다. FE는 JWT를 기존 방식으로 보관하고 이 클레임을 읽거나 별도 저장하지 않습니다.

## 등록과 갱신

로그인과 알림 권한 승인 뒤, 그리고 Firebase SDK의 토큰 갱신 콜백에서 `PUT /api/v2/notifications/device-token`을 호출합니다. 기존 Bearer Access Token을 사용합니다. 현재 계정의 등록 호출을 직렬화하고 SDK의 최신 토큰을 보냅니다.

```json
{"token":"example-fcm-token"}
```

```json
{"isSuccess":true,"code":"NOTIFICATION_DEVICE_TOKEN_REGISTERED_SUCCESS","message":"FCM 토큰을 등록했습니다.","result":null}
```

`DELETE /api/v2/notifications/device-token`은 Bearer Access Token만 필요합니다. 본문 없이 현재 세션의 등록을 삭제합니다. 등록이 없으면 같은 성공 응답을 반환합니다. 정지 중에도 현재 세션의 수신 해제는 가능합니다.

```json
{"isSuccess":true,"code":"NOTIFICATION_DEVICE_TOKEN_DELETED_SUCCESS","message":"FCM 토큰을 삭제했습니다.","result":null}
```

| HTTP | 코드 | 메시지 또는 처리 |
| --- | --- | --- |
| 400 | `COMMON_400_VALIDATION_FAILED` | 토큰은 공백 없는 ASCII 1~2048자입니다. |
| 401 | `COMMON_401_UNAUTHORIZED` | Bearer Access Token 오류 또는 미인증 요청입니다. |
| 401 | `FCM_RELOGIN_REQUIRED` | 푸시 알림 등록을 위해 다시 로그인해 주세요. |
| 401 | `FCM_SESSION_INACTIVE` | 푸시 알림 세션이 만료되었거나 종료되었습니다. |
| 403 | `MEMBER_SUSPENDED` | 정지 중 신규 등록은 제한됩니다. |
| 409 | `FCM_TOKEN_CONFLICT` | 다른 세션에 등록된 토큰입니다. |

v2 등록은 정리 배치 전에도 폐기·만료된 세션의 토큰을 회수할 수 있습니다. 활성 세션 또는 다른 트랜잭션이 정리 중인 세션과 충돌하면 409를 반환합니다.

## 로그아웃과 계정 전환

`DELETE /api/v1/auth/logout`에 현재 Bearer Access Token을 보냅니다. FCM 세션과 등록을 DB에서 폐기한 후 기존 인증을 무효화합니다. DB 또는 Redis 작업이 실패하면 성공으로 처리하지 않습니다. Redis 삭제가 실패하면 기존 Access Token으로 재시도할 수 있고, 이미 폐기한 FCM 세션은 재등록할 수 없습니다. 기존 회원 단위 Redis refresh 정책 때문에 로그아웃은 다른 기기의 인증 갱신에 영향을 줄 수 있습니다.

계정 전환은 기존 계정의 서버 로그아웃 성공, 새 계정 로그인, 최신 FCM 토큰 등록 순서로 진행합니다. 오프라인 로그아웃은 서버에서 즉시 반영되지 않습니다. 앱의 이전 계정 알림 표시와 상세 열기를 막고, 연결이 복구되면 서버 로그아웃을 재시도합니다. 앱 재설치 또는 409 충돌 시 서버가 기존 세션을 임의로 이전하지 않습니다. 기존 세션을 종료할 수 없으면 Firebase SDK가 새 토큰을 발급하는 실기기 복구 흐름과 이전 토큰 정리 시점을 확인해야 합니다.

로그아웃은 인증 필터에서 확인한 세션 ID를 사용하므로 요청 처리 중 Access Token이 만료되어도 해당 FCM 세션을 폐기합니다. Redis는 회원 키를 유지하고, 세션이 표시된 refresh 값은 해당 세션의 로그아웃으로만 삭제합니다. 기존 JTI 값에 세션 표시가 없으면 앱 로그아웃에서 Redis 값을 삭제하지 않으며, 폐기된 세션은 앱 재발급을 거부합니다.

## 세션 만료와 발송 준비

세션은 기존 refresh 수명과 같이 생성되며, 성공한 앱 재발급에서 활성 세션의 만료를 연장합니다. 폐기 또는 만료된 세션은 재활성화하지 않습니다. 만료된 세션과 토큰은 배치에서 최대 500행씩 삭제하며 회원을 물리 삭제할 때도 함께 제거합니다. 런타임이 배치를 실행하기 전이라도 만료된 세션은 발송 자격이 없습니다. 요청 기반 실행 환경에서 배치가 지연될 수 있으므로 운영 정리 주기를 검증합니다.

앱 재발급은 Redis의 현재 refresh를 확인하고 DB 만료를 연장한 뒤 Redis 값을 회전합니다. DB 오류로 실패하면 기존 Refresh Token으로 재시도합니다. 세션이 이미 만료되었거나 폐기되어 `FCM_SESSION_INACTIVE`가 반환되면 다시 로그인합니다. 앱 세션 클레임이 있는 Refresh Token은 앱 재발급 API에서 사용합니다. 웹 재발급은 그 토큰을 `AUTH_INVALID_REFRESH_TOKEN`으로 거부합니다.

후속 발송 작업은 발송 직전에 현재 회원 상태, 세션, 토큰, 등록 버전을 검증합니다. UNREGISTERED 정리에도 발송 당시의 세션·토큰·버전을 사용합니다. 이미 FCM이 수락한 메시지는 회수할 수 없습니다. 계정 확인 전에 OS가 표시하는 푸시에는 개인정보를 넣지 않고, 탭 이후 현재 계정으로만 상세를 조회합니다.

FCM 발송은 기본 비활성입니다. dev/prod 변수는 각각 `DEV_FCM_ENABLED`, `PROD_FCM_ENABLED`입니다. 발송을 활성화하는 런타임은 Spring AOT를 끄고 Firebase 프로젝트와 ADC를 확인합니다. 토큰 저장은 이 발송 설정과 독립적으로 동작합니다.

## Redis 호환 배포와 롤백

1. dev와 prod에 호환 리비전을 먼저 배포합니다. GitHub Actions 변수 `DEV_FCM_SESSION_ENABLED`, `PROD_FCM_SESSION_ENABLED`의 기본값은 각각 `false`입니다. 수동 배포의 `-FcmSessionEnabled`도 기본값은 `false`이며 Cloud Run에 `FCM_SESSION_ENABLED`로 전달됩니다. OFF에서는 새 앱 로그인이 세션이나 클레임을 발급하지 않으며 Redis는 JTI 값으로 저장합니다.
2. 환경별 트래픽을 호환 리비전으로 모두 전환하고 구 리비전의 요청 처리가 종료되었는지 확인합니다. 신규 형식 쓰기를 켜기 전 이 호환 리비전을 롤백 대상으로 확보합니다.
3. 해당 환경 변수만 `true`로 바꾸어 신규 앱 세션을 발급합니다. 기존 클레임 없는 JWT는 재발급해도 JTI 형식을 유지하며, 신규 FCM 등록에는 다음 로그인이 필요합니다. 기존 FCM 클레임에 JTI 단독 Redis 값이 있다면 ON일 때만 앱 재발급이 세션 표기 형식으로 전환합니다.
4. 롤백 시 두 형식을 읽는 호환 리비전으로 트래픽을 돌립니다. OFF 리비전도 이미 발급된 FCM 세션을 재발급·폐기하며, Redis 값은 현재 형식을 그대로 유지합니다. 신규 형식을 읽지 못하는 구 리비전을 롤백 대상으로 사용하면 해당 앱 재발급이 401로 실패할 수 있습니다.

이 플래그는 발송 플래그 `FCM_ENABLED`와 독립적입니다. DB 적용 이력을 확인할 수 없는 동안 기존 Migration 파일은 보존합니다. 기존 Migration의 물리 컬럼은 nullable이며, 현재 등록 경로는 세션 ID와 버전을 모두 채웁니다. 세션 연결이 없는 행은 발송 자격에서 제외되고 자동 소유권 이전 대상에도 포함되지 않습니다.