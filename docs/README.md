# PLIMAP Documentation

> PLIMAP 백엔드 프로젝트의 문서 네비게이션.

## 문서 목록

| 문서                                      | 설명                                      |
|-----------------------------------------|-----------------------------------------|
| 📐 [ARCHITECTURE.md](ARCHITECTURE.md)   | 아키텍처, 패키지 구조 및 데이터베이스 설계 원칙             |
| 🗃️ [ERD.md](ERD.md)                    | ERD, DDL 정의                             |
| 🚀 [DEPLOYMENT.md](DEPLOYMENT.md)       | 환경별 구성, 배포 흐름 및 운영 검증 방법 |
| 🐘 [DATABASE.md](DATABASE.md)           | Flyway, PostGIS, QueryDSL 및 테스트 규칙        |
| 🤝 [CONVENTION.md](CONVENTION.md)       | Issue, 브랜치, 커밋, Pull Request 작성 및 협업 규칙 |
| ☕ [CODE_STYLE.md](CODE_STYLE.md)        | Java·Spring Boot  계층별 코드 작성 규칙          |
| 🎶 [TRACK_MAPPING.md](TRACK_MAPPING.md) | 음원 후보 검증, 장르 Fallback 및 캐시 호환 정책 |

## 정책 문서

[`policy/`](policy/)에는 알림 생명주기와 푸시 발송처럼 서비스 동작 기준을 설명하는 문서를 둡니다. API 연동, 아키텍처, 배포 및 배치 실행 문서는 `docs/`에서 관리합니다.

| 문서 | 설명 |
| --- | --- |
| [알림 생명주기](policy/NOTIFICATION_LIFECYCLE.md) | 인앱 알림 생성, 회수, 가시성 및 보관 정책 |
| [FCM 발송 정책](policy/FCM_WORKER.md) | 푸시 제한, 야간 보류 및 묶음 발송 정책 |
