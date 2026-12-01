# 우리는 어떻게 콜드 스타트를 줄였는가?

PLIMAP은 장소에 음악을 남기고, 지도에서 다른 사람이 남긴 음악을 발견하는 서비스다. 그런데 웹에 처음 들어온 사람 앞에 가장 먼저 나타나는 건 지도도 음악도 아니었다. 한동안 아무 요청이 없었던 때에 접속하면, 첫 튜토리얼이 뜨기까지 **24.59초**가 걸렸다. 같은 API 인스턴스가 살아 있을 때는 **2.07초**였다. 운영 환경에서 각각 세 번 측정한 중앙값이다.

처음에는 Spring Boot를 빨리 띄우면 화면도 빨리 뜰 거라고 생각했다. 실제로 AppCDS를 켜자 Spring은 3.58초 빨리 준비됐다. 그런데 화면은 빨라지지 않았다. 그때부터 우리가 봐야 할 곳이 달라졌다. API 프로세스가 준비된 뒤 Cloud Run이 언제 그 인스턴스로 요청을 보낼 수 있는지, 브라우저가 그 응답을 받은 다음 언제 실제 화면을 보여주는지까지 따라가 보기로 했다.

최종 실험에서는 같은 이미지에서 AppCDS와 Spring AOT를 켜고 startup probe를 3초 주기로 설정했다. 첫 화면 중앙값은 **18.95초에서 12.92초로, 31.8% 줄었다.** 첫 문단의 24.59초는 문제를 처음 발견한 시점의 기준선이고, 18.95초는 이 조합의 효과를 비교하기 위해 최종 이미지에서 다시 측정한 기준선이다.

## 첫 요청이 어디에서 기다리는지부터 봤다

실험 당시 Spring Boot 4.1 API는 Java 21 JVM으로 Cloud Run Gen2에서 실행됐다. API는 1 vCPU와 1 GiB, 최소 인스턴스 0으로 운영했고 Startup CPU Boost는 이미 켜져 있었다. 웹과 API는 별도 서비스였다. 웹 문서를 받더라도 비로그인 사용자의 첫 화면을 그리는 흐름에는 프로필 API 응답이 필요했다. API 인스턴스가 0까지 내려간 뒤라면 이 요청이 새 인스턴스의 시작을 기다렸다.

최소 인스턴스는 0으로 두고, 요청이 없는 동안 인스턴스가 자연스럽게 내려가길 기다렸다. Cloud Monitoring의 인스턴스 지표와 Cloud Logging의 신규 시작 로그를 Grafana Cloud에서 함께 봤다. 비교할 때는 요청 직후 `AUTOSCALING`으로 시작한 API 인스턴스와 Spring의 `APPLICATION_READY`를 연결했다. 이어서 보낸 warm 요청이 같은 API 인스턴스에서 처리됐는지도 확인했다. 배포가 만들어낸 시작은 자연 발생 cold 표본에서 제외했다.

브라우저는 비로그인 상태와 빈 캐시·저장소에서 시작했다. 첫 튜토리얼의 제목, 이미지, 버튼이 보이기까지를 첫 화면 시간으로 잡았다. API 응답이 끝난 시각만 재면, 사용자가 실제로 화면을 기다린 시간은 놓칠 수 있기 때문이다.

![브라우저, Cloud Run, Spring Boot에서 확인한 콜드 스타트 측정 지점](https://cdn.hashnode.com/uploads/covers/696cf6564e62b7dad6ccfeb3/03d3eec3-ab30-4071-9580-c9c290651c3a.png)

| 우리가 잰 것 | 어디를 봤나 |
| --- | --- |
| 첫 튜토리얼 표시 | 브라우저 탐색 시작부터 화면의 필수 요소가 보이기까지 |
| 최초 프로필 API | 브라우저에서 보낸 요청이 응답을 받기까지. Cold 표본에는 API 시작을 기다리는 시간도 포함 |
| Cloud Run 컨테이너 시작 | Cloud Monitoring이 기록한 플랫폼 시작 지표 |
| `main → APPLICATION_READY` | Java `main()` 진입부터 Spring이 `ApplicationReadyEvent`를 발행할 때까지 |
| `READY → startup probe 성공` | 같은 인스턴스에서 관측한 두 로그 이벤트의 시각 차이 |

이 값들은 같은 흐름을 서로 다른 위치에서 본 것이다. 예를 들어 Spring 초기화는 브라우저가 API 응답을 기다리는 시간에 포함될 수 있으므로, 표의 행을 더해서 전체 지연을 계산하면 구간이 중복된다.

Spring 쪽은 `main()`에서 시간을 기록하고 시작 이벤트를 듣는 리스너를 붙였다. 계측을 켜면 `BufferingApplicationStartup`으로 초기화 단계를 수집하고, 준비 완료 시점에 `APPLICATION_READY`와 가장 오래 걸린 단계 10개를 구조화 로그로 남겼다.

```java
public static void main(String[] args) {
    long startedAtNanos = System.nanoTime();
    SpringApplication application = new SpringApplication(PlimapApplication.class);
    application.addListeners(new StartupMonitoringListener(startedAtNanos));
    application.run(args);
}
```

코드는 계측 부분을 발췌한 것이다. [PLIMAP 시작 계측 리스너](https://github.com/UMC10th-PLIMAP/plimap-be/blob/3dab4564/src/main/java/com/example/plimap/global/monitoring/StartupMonitoringListener.java)

초기 측정에서 최초 프로필 API의 cold 중앙값은 22.16초, `main → READY`는 17.43초였다. Spring 로그에서는 컨텍스트 갱신, 설정 클래스 분석, 일부 Bean과 그 의존성 생성이 반복해서 오래 걸렸다. 컨텍스트 갱신 시간 안에 여러 Bean의 초기화가 포함되므로, 목록에서 오래 걸린 항목 하나를 집어 원인으로 삼기는 어려웠다. 대신 시작할 때 반복하는 작업을 빌드 시점으로 옮길 수 있는지 보기로 했다.

## 첫 번째 실험 — AppCDS를 켰더니 Spring만 빨라졌다

AppCDS는 JVM이 애플리케이션과 라이브러리 클래스의 메타데이터를 미리 만든 아카이브에서 읽도록 해준다. PLIMAP은 먼저 Spring Boot 실행 JAR에서 애플리케이션과 `lib/` 의존성을 추출했다. 그리고 컨테이너를 빌드할 때 런타임과 같은 JRE, 경로, 클래스패스에서 앱을 한 번 실행해 `application.jsa`를 만들었다. [Java 21 CDS 문서](https://docs.oracle.com/en/java/javase/21/vm/class-data-sharing.html) · [Spring Boot 실행 JAR 추출](https://docs.spring.io/spring-boot/reference/packaging/efficient.html)

아카이브 학습은 네트워크가 끊긴 빌드 단계에서 더미 설정으로 돌렸다. 이 단계에서만 Flyway와 스키마 검증, JDBC 메타데이터 접속을 생략하고 컨텍스트 갱신 후 종료했다. 학습용 설정과 더미 자격 증명은 최종 이미지에 들어가지 않는다. 실제 기동에서는 Flyway와 스키마 검증을 수행한다.

```bash
# Docker 빌드 단계에서 사용하는 명령의 핵심 부분
java -Djarmode=tools -jar /tmp/application.jar extract \
  --destination /app --application-filename app.jar

java -XX:ArchiveClassesAtExit=/app/application.jsa \
  -Dspring.context.exit=onRefresh \
  -jar /app/app.jar --spring.profiles.active=prod \
  --spring.config.additional-location=file:/tmp/appcds-training.properties
```

아카이브 파일이 생겼다는 것만으로는 충분하지 않았다. 빌드와 CI에서는 `PlimapApplication`이 실제로 `shared objects file (top)`에서 로드되는지 확인했다. 실험 인스턴스에서는 JVM 로그의 아카이브 열기와 매핑을 확인했다. AppCDS 단독 실행은 `-Xshare:auto`로, 호환되지 않으면 일반 클래스 로딩으로 기동할 수 있어서 로그 확인이 특히 중요했다. [PLIMAP AppCDS 구현과 검증](https://github.com/UMC10th-PLIMAP/plimap-be/blob/3dab4564/scripts/gcp/APPCDS.md)

처음 새 이미지를 올렸을 때는 화면이 눈에 띄게 빨라 보였다. 하지만 그 사이 JAR 패키징과 아카이브가 함께 바뀌었다. AppCDS에 몇 초를 돌릴 수 있는지 알려면 **같은 추출 이미지에서 앱 아카이브 플래그만** 바꿔야 했다. 두 조건 모두 JDK 기본 CDS와 5초 startup probe는 유지했다.

| 같은 이미지에서 조건별 3회 중앙값 | AppCDS OFF | AppCDS ON |
| --- | ---: | ---: |
| `main → READY` | 13.655초 | **10.074초** |
| Cloud Run 컨테이너 시작 | 15.925초 | 15.912초 |
| 첫 튜토리얼 표시 | 18.524초 | 19.042초 |

Spring은 3.581초 먼저 준비됐다. 화면의 추가 단축은 확인하지 못했다. Cloud Run 로그를 나란히 놓고 보니 두 조건 모두 **5초 주기의 네 번째 startup probe**에서 처음 성공했다. 먼저 끝난 Spring 초기화가 그보다 앞선 검사 차례에 걸리지 못했다는 뜻이다. 다음 실험은 여기서 나왔다. **검사를 더 자주 하면 먼저 준비된 서버에 요청을 더 일찍 보낼 수 있을까?**

## 두 번째 실험 — startup probe를 5초에서 4초로

Cloud Run은 startup probe가 성공한 컨테이너를 요청을 받을 수 있는 상태로 본다. 일반 readiness 검사와 다른 단계다. 우리 실험에서는 `/actuator/health`에 보낸 startup probe의 간격을 바꿨다. 같은 엔드포인트와 요청별 타임아웃을 유지했고, `periodSeconds × failureThreshold`도 120초로 맞췄다. [Cloud Run 컨테이너 상태 검사](https://docs.cloud.google.com/run/docs/configuring/healthchecks)

| 정책 | 검사 주기 | 요청별 타임아웃 | 실패 허용 횟수 |
| --- | ---: | ---: | ---: |
| 기준 | 5초 | 3초 | 24회 |
| 첫 주기 실험 | 4초 | 3초 | 30회 |
| 후속 주기 실험 | 3초 | 3초 | 40회 |

AppCDS와 AOT를 모두 끄고 같은 이미지에서 5초와 4초를 비교했다. 기대와 달리 첫 튜토리얼 중앙값은 **19.41초 → 19.68초**였다. Spring `main → READY`도 14.12초와 14.31초로 비슷했다. 4초 설정에서 화면 단축을 확인하지 못했다.

주기를 1초 앞당기면 화면도 1초 빨리 뜰 거라는 계산에는 한 가지가 빠져 있었다. 앱이 검사를 통과할 수 있게 되는 시점과 실제 검사 시점이 맞아야 한다. 4초 조건에서 답을 얻지 못한 뒤에는, Spring이 준비를 마치는 시점 자체를 더 앞으로 옮겨 보기로 했다.

## 세 번째 실험 — Spring이 런타임에 하던 일을 빌드로 옮겼다

Spring AOT는 Bean 정의와 애플리케이션 컨텍스트 초기화에 필요한 코드 일부를 빌드할 때 생성한다. AppCDS가 JVM이 클래스 정보를 읽는 일을 줄인다면, Spring AOT는 Spring이 설정을 분석하고 초기화 코드를 준비하는 일을 앞당긴다. PLIMAP은 Java 21 JVM을 유지하고, 생성물이 들어 있는 같은 JAR에서 `spring.aot.enabled`로 실행 경로를 바꿨다. [Spring Boot JVM AOT 문서](https://docs.spring.io/spring-boot/4.1/reference/packaging/aot.html)

빌드에서 특히 신경 쓴 부분은 프로필이었다. `prod`와 개발 프로필은 스토리지 등 Bean 구성이 달랐다. 그래서 `prod` 프로필로 AOT 생성물을 만들었고, 런타임에도 해당 프로필인지 확인했다. AppCDS 학습과 AOT 생성은 별도 설정으로 분리했다. AOT 생성 단계도 운영 연결 없이 동작하게 하고, JAR에 생성 initializer가 들어 있는지 검사했다.

```bash
# Docker 빌드에서 의존성을 확보한 다음, 네트워크를 끊고 AOT 생성물을 검증
./gradlew -PplimapAot=true resolveAotDependencies --no-daemon
./gradlew -PplimapAot=true verifyAotArtifact --offline --no-daemon

# 같은 추출 이미지에서 Spring AOT 실행을 선택하는 JVM 옵션
java -Dspring.aot.enabled=true -jar /app/app.jar
```

별도 검증에서는 TLS를 사용하는 격리 PostGIS와 Redis에 `prod` 프로필로 붙여 health, 공개 지도 조회, 비로그인 응답, 로그인 입력 검증 등을 확인했다. 운영 실험에서는 `Starting AOT-processed PlimapApplication` 로그로 생성 코드가 사용됐는지 확인했다. [PLIMAP AOT 및 startup probe 실험 절차](https://github.com/UMC10th-PLIMAP/plimap-be/blob/3dab4564/scripts/gcp/STARTUP_EXPERIMENTS.md)

같은 이미지에서 AppCDS OFF와 5초 주기를 유지한 채 AOT만 켰을 때, Spring은 **14.115초 → 11.221초**로 약 2.9초 빨리 준비됐다. 첫 화면은 **19.41초 → 18.72초**로 약 0.70초 단축됐다. 그다음 같은 이미지에서 AOT를 켜 둔 채 주기를 **5초 → 3초**로 바꾸니 첫 화면은 **18.72초 → 15.56초**였다. 이 비교에서는 앞선 4초 실험과 달리 화면이 빨리 떴다. 다만 `main → READY` 중앙값도 함께 달라졌으므로, 화면 차이 전체를 프로브 간격 변화에 배정할 수는 없다.

## 마지막 실험 — 세 가지를 같은 이미지에서 같이 켰다

최종 이미지에는 Spring AOT 생성물과 AppCDS 아카이브가 모두 들어 있었다. 기준군은 둘 다 끄고 5초 주기를 썼다. 비교군은 둘 다 켜고 3초 주기를 썼다. 조합 실험에서만 JVM에 `-Xshare:on`을 줘 아카이브를 사용할 수 없으면 시작에 실패하도록 했다. 그래야 AppCDS 없이 뜬 인스턴스가 조합의 결과에 섞이지 않았다.

실험 모드를 전환할 때는 이미지 digest와 현재 트래픽을 받는 revision이 기대한 값인지 먼저 확인했다. 새 revision은 트래픽 0%로 만들고, 이미지와 나머지 실행 설정, 준비 상태를 확인한 뒤 트래픽을 넘겼다. 전환 실패 시 이전 트래픽을 복구하고, 다른 배포가 사이에 들어온 경우 그 변경을 덮어쓰지 않도록 했다.

이 확인 절차에는 앞서 겪은 배포 문제도 반영돼 있다. 빌드 도구가 돌려준 OCI 이미지 인덱스 digest와 Cloud Run이 실제로 실행한 플랫폼별 이미지 manifest digest는 다를 수 있다. 배포 도구에서 인덱스의 `linux/amd64` 실행 manifest를 찾아, 승인한 이미지와 실제 revision의 실행 이미지가 일치하는지 확인하도록 수정했다. 같은 이미지라고 믿고 재는 것과 실제로 같은 실행 이미지를 확인하는 건 다른 일이었다. [배포 이미지 검증 수정](https://github.com/UMC10th-PLIMAP/plimap-be/pull/355) · [조합 실험과 원복 자동화](https://github.com/UMC10th-PLIMAP/plimap-be/pull/368)

![같은 최종 이미지에서 기준군과 조합군의 콜드 스타트 중앙값 비교](https://cdn.hashnode.com/uploads/covers/696cf6564e62b7dad6ccfeb3/8fc976bb-7a86-486a-b978-29445ab5a604.png)

| 같은 최종 이미지에서 조건별 3회 중앙값 | 기준군 · 둘 다 OFF, 5초 | 조합군 · 둘 다 ON, 3초 | 단축률 |
| --- | ---: | ---: | ---: |
| 첫 튜토리얼 표시 | 18.95초 | **12.92초** | **31.8%** |
| 최초 프로필 API | 16.52초 | 10.54초 | 36.2% |
| Cloud Run 컨테이너 시작 | 16.06초 | 10.09초 | 37.2% |
| `main → READY` | 14.504초 | 7.233초 | 50.1% |

첫 화면까지 기준군은 **18.94~19.15초**, 조합군은 **12.74~13.32초**가 걸렸다. 같은 최종 이미지에서 기준군과 조합군을 각각 세 번 측정한 범위다. 이 결과만으로는 세 변경의 개별 기여도, 최적의 검사 주기, 일반 트래픽에서의 지연 분포까지 알 수 없다.

기억에 남는 표본이 하나 있다. 화면이 **2.44초**에 떠서 얼핏 가장 좋은 결과처럼 보였다. 로그를 거슬러 올라가 보니 측정 브라우저가 요청하기 전에 다른 브라우저의 요청이 API 인스턴스를 이미 시작해 놓은 상태였다. 그 표본은 cold 통계에서 빼고, 측정 직전의 요청·신규 시작·READY 로그까지 확인한 다음 다시 수집했다.

덜 좋아진 수치도 있었다. 같은 인스턴스를 재사용한 warm 튜토리얼은 **2.39초 → 2.36초**로 비슷했지만, warm 프로필 API 중앙값은 **23.9ms → 67.0ms**로 길었다. Spring READY에서 startup probe 성공 로그까지의 간격도 **1.11초 → 2.35초**로 늘었다. 유효 표본에서 핵심 앱 요청 실패와 페이지 오류는 0건이었지만, 표본이 적고 운영 트래픽과 공유 자원 상태가 달라질 수 있어 warm 성능이나 비용에 대한 결론은 보류했다. 실험 종료 시점에는 운영을 AppCDS OFF, AOT OFF, 5초 검사로 되돌리고 설정과 정상 응답을 확인했다.

## 다시 한다면, 첫 화면과 같은 인스턴스부터 확인할 것이다

처음에는 Spring 시작 로그에서 몇 초를 줄이는 게 목표처럼 보였다. 실제로 방향을 바꿔 준 건 Spring이 3초 넘게 빨라졌는데도 화면이 제자리였던 실험이었다. 그 두 값을 같이 재지 않았다면 AppCDS에서 멈췄을 수도 있다. 반대로 첫 화면만 봤다면, Spring은 이미 빨라졌고 다음 질문은 Cloud Run의 startup 검사 쪽에 있다는 걸 놓쳤을 것이다.

이 작업에서 가장 시간이 많이 든 건 플래그를 켜는 일이 아니라 **같은 조건에서 같은 것을 재고 있는지 확인하는 일**이었다. 이미지가 같은지, 먼저 들어온 요청이 없었는지, warm 요청이 같은 인스턴스에 갔는지, Spring이 생성 코드를 썼는지까지 확인해야 숫자를 믿을 수 있었다. 다음에 같은 문제를 만난다면 처음부터 첫 화면과 API 요청, 플랫폼 시작 이벤트, Spring READY를 한 표본으로 엮겠다. 그래야 한 구간에서 아낀 시간이 사용자가 기다리는 시간까지 줄였는지 답할 수 있다.
