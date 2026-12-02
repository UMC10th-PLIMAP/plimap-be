# HM-03 Cloud Run Job 운영 안내

## 실행 계약

기존 Dockerfile의 runtime 이미지 하나를 API와 Job이 공유한다. 이미지 command/entrypoint를 덮어쓰지 않는다.
실행 모드가 없거나 `api`이면 기존 API를 시작하고, `weekly-ranking`이면 비웹 JPA 컨텍스트에서 한 번 실행하고 종료한다.
배치에서는 `ranking-batch.yml`과 환경별 `ranking-batch-dev.yml`/`ranking-batch-prod.yml`만 로드한다.
웹·Security·OAuth·Redis·Storage·SSE·스케줄러와 Flyway는 등록하지 않는다. Hibernate `validate`로 기존 스키마를 검증한다.
기존 API용 AOT 산출물을 배치에서 사용할 수 없으므로 AOT와 AppCDS를 끈다. JVM 기본 CDS는 유지한다.

| 환경변수 | 값/설명 |
| --- | --- |
| `PLIMAP_EXECUTION_MODE` | `weekly-ranking` |
| `PLIMAP_SPRING_AOT_ENABLED` | `false` |
| `PLIMAP_APP_CDS_ENABLED` | `false` |
| `SPRING_PROFILES_ACTIVE` | `dev` 또는 `prod` |
| `DB_URL` | 해당 환경 JDBC URL, 운영과 동일한 TLS/네트워크 정책 |
| `DB_USERNAME`, `DB_PASSWORD` | Secret Manager에서 주입하는 DB runtime 계정 |

JWT, OAuth, Redis, Storage, Flyway 관리자 자격 증명은 필요 없다.
DB 계정은 집계 원본 `pin`, `place_track`, `place`, `member`, `track` 조회와 랭킹 스냅샷/항목 조회·삽입·수정·삭제 및 identity sequence 사용 권한이 필요하다.
Dev의 Supabase transaction pooler 연결은 기존 `prepareThreshold=0`을 유지한다.

## 기준일과 중복 실행

기본 기준일은 **실제 배치 프로세스가 시작한 시점의 KST 전날**이다. HM-03은 최근 7일의 최신 랭킹을 제공하며, 모든 날짜의 스냅샷 생성을 보장하지 않는다.
특정 날짜의 실행이 실패하면 가장 최근에 성공한 스냅샷을 홈 API에서 계속 제공한다.
재시도가 다음 자정을 넘기면 새 기준일을 집계하는 것이 정상 동작이며 이전 날짜의 누락을 허용한다.
과거 날짜가 필요할 때만 `--ranking.base-date`로 수동 실행한다. Execution API 조회, 추가 IAM 권한, 자동 실행 시간대 제한은 사용하지 않는다.

- 인자 없음: `IF_ABSENT`. 잠금 획득 후 기존 스냅샷이 있으면 정상 skip한다. 0건 스냅샷도 성공이다.
- `--ranking.base-date=2026-11-30`: 해당 날짜 누락 복구. 기존 성공 결과를 덮어쓰지 않는다.
- `--ranking.base-date=2026-11-30 --ranking.rebuild=true`: 명시적 `REBUILD`로 기존 항목을 교체한다.
- 날짜는 KST 오늘 이전이어야 하며, 재집계에는 날짜가 필수다. 잘못된/중복/알 수 없는 인자는 거부한다.
- 잠금과 완료 확인, 집계, 저장은 같은 REQUIRES_NEW/REPEATABLE_READ 트랜잭션이다.
- 잠금 실패는 실패로 종료한다. 다음 시도에서 다른 실행의 커밋 결과를 확인한다.
- 기존 집계는 현재 삭제/신고/좋아요 상태를 사용한다. 과거 날짜 재집계가 당시 자정 상태의 재현은 아니다.

## 종료와 로그

커밋 성공 또는 완료 스냅샷 skip은 0, 집계/DB/시작 실패는 1, 잘못된 인자는 2로 종료한다.
Cloud Run은 모든 non-zero 종료를 실패로 취급하며 2만 재시도 제외하지 않는다.
성공 로그는 트랜잭션 프록시 호출 반환 후 남기고 Context/Connection Pool을 닫는다.
`event=WEEKLY_RANKING`, `baseDate`, `policy`, `status`, `itemCount`, `elapsedMs`를 기록한다.
실패 시 예외 메시지에 JDBC 인증정보가 포함될 수 있어 예외 타입만 기록한다. 시작 단계 라이브러리 로그도 배치 설정에서 제한한다. 로컬 Docker 이미지에서 잘못된 DB URL·인증 실패·필수 변수 누락·연결 실패·스키마 실패의 stdout/stderr 전체에 테스트용 URL·사용자명·비밀번호가 노출되지 않음을 확인한다. 현재 실패 로그는 앞의 네 사례를 공통 `HibernateException`으로 표시하므로 상세 원인 구분은 Cloud Run Job 및 Cloud SQL 연결 상태를 함께 확인해야 한다.
0건 성공과 미실행은 스냅샷 존재 여부로 구분한다.

## 클라우드 구성 (클라우드 담당자 수행)

- 기존 백엔드 빌드의 검증된 **immutable image digest** 사용. 이 문서의 로컬 검증 태그를 운영에 사용하지 않는다.
- Job 초기 권장값: 1 vCPU, 1 GiB, tasks=1, parallelism=1, task timeout=600초, max retries=3.
- 실제 시작·집계 시간 측정 후 조정한다. tasks/parallelism=1은 별도 Execution의 중첩을 막지 않는다.
- Scheduler: `0 0 * * *`, timezone=`Asia/Seoul`, OAuth로 Cloud Run `jobs.run` POST 호출.
- Scheduler와 Job 재시도는 운영 비용과 실패 복구 시간을 고려해 설정한다. 자정을 넘긴 재시도는 새 기준일을 사용하고 특정 날짜의 누락은 허용한다.
- Scheduler 호출 계정은 대상 Job 실행 권한, 런타임 계정은 필요한 Secret 접근만 부여한다. Execution 조회 권한은 불필요하다.
- 수동 날짜 override 담당자에게 Job 실행 override 권한을 부여한다.
- Prod는 API와 동일한 Direct VPC/subnet/private-ranges-only 경로로 Cloud SQL에 연결한다.
- Scheduler 수락 성공과 Job task 최종 성공을 구분해 모니터링한다. Job 실패 및 최신 스냅샷의 허용 지연 범위 초과를 알린다. 특정 날짜 스냅샷의 존재 자체는 성공 조건이 아니다.
- 과도한 지연/재시도 소진 시 날짜를 지정하여 복구한다. 자동 전체 과거 backfill은 제공하지 않는다.

```powershell
# 현재 날짜 기본 실행
 gcloud run jobs execute JOB_NAME --region=asia-northeast3 --wait
# Execution에만 인자를 덮어쓴다. Job 기본 설정에 과거 날짜를 저장하지 않는다.
 gcloud run jobs execute JOB_NAME --region=asia-northeast3 --args="--ranking.base-date=2026-11-30" --wait
# 기존 성공 결과 교체
 gcloud run jobs execute JOB_NAME --region=asia-northeast3 --args="--ranking.base-date=2026-11-30","--ranking.rebuild=true" --wait
```

## 신규 기능 출시와 CI/CD

1. 백엔드 전체 테스트, Docker 이미지의 API/AOT/AppCDS 및 배치 검증을 완료한다.
2. 기존 배포 절차로 API를 배포하고 신규 랭킹 테이블의 스키마 적용을 확인한다. Dev/Prod HM-03 스케줄러는 등록되지 않는다.
3. 클라우드 담당자가 같은 이미지 digest로 Cloud Run Job과 비활성 Cloud Scheduler를 구성한다.
4. 날짜를 명시해 Job을 수동 실행하고 종료 코드 0 및 예상 기준일의 스냅샷 생성을 확인한다. 0건 결과도 스냅샷이 있으면 성공이다.
5. 홈 API에서 해당 기준일과 항목 목록이 응답되는지 확인한 뒤 Scheduler를 활성화한다.
6. 첫 정기 실행의 Job 최종 성공과 홈 API의 최신 스냅샷 갱신을 확인한다.

HM-03은 신규 기능이므로 위 확인을 출시 게이트로 사용한다. 배치 실패 시 최신 성공 스냅샷을 유지한다. 이전 API revision으로 rollback하면 내부 스케줄러가 복원될 수 있으므로 Job과의 중복 실행 여부를 확인한다.

기존 Dev/Prod 배포 워크플로는 이번 변경에서 수정하지 않는다.
후속 CI/CD 제안: API 배포 성공 후 동일 검증 digest로 Job 이미지 갱신 단계를 추가하고, IAM/네트워크/기본 인자는 보존한다.
초기에는 클라우드 담당자가 릴리스마다 수동 갱신한다. API와 Job 이미지 및 rollback 상태를 함께 기록한다.

## 로컬 검증

```powershell
.\gradlew.bat build --no-parallel
docker build -t plimap-weekly-ranking:validation .
.\scripts\batch\test-weekly-ranking.ps1 -Image plimap-weekly-ranking:validation
```

이미지 테스트는 고유 이름의 격리 Docker 네트워크/일회용 PostGIS만 생성하고 종료 시 제거한다.
기존 migration SQL로 테스트 DB를 준비한 뒤 batch의 정상 종료, 빈 결과 skip, 재집계, 인자 오류, 잘못된 실행 모드와 DB 실패 5종의 종료 코드·전체 로그를 검사한다.
GCP IAM/VPC/Scheduler의 실제 동작은 이 로컬 테스트로 검증되지 않으며 리소스 구성 후 별도로 검증해야 한다.

기존 통합 테스트는 두 번째 항목 저장 실패의 최초 실행·재집계 롤백, 이전 성공 결과 보존, 동일 날짜 잠금 충돌, 빈 스냅샷 skip을 검증한다. 이미지 테스트는 실제 PIN 항목을 저장한 뒤 중도 실패시키는 사례까지 다루지 않는다.
