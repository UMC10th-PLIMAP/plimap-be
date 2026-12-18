# Code Conventions

---

## Git Conventions

## Issue

### 제목 형식

```text
[Type] 변경 내용
```

### Issue 유형

| Type | 설명 | 제목 예시 |
|------|------|-----------|
| `Bug` | 오류 또는 예상과 다르게 동작하는 문제 | `[Bug] 로그인 실패 오류` |
| `Feature` | 새로운 기능 추가 | `[Feature] 회원가입 API 구현` |
| `Task` | 설정, 유지보수 등 일반 작업 | `[Task] 개발 환경 설정` |
| `Document` | 문서 작성 및 수정 | `[Document] API 명세 추가` |
| `Refactor` | 기능 변경 없는 코드 구조 개선 | `[Refactor] 토큰 검증 로직 분리` |

### 규칙

1. 작업을 시작하기 전에 이슈를 먼저 생성합니다.
2. 이슈 템플릿의 필수 항목과 완료 조건을 작성합니다.
3. 하나의 이슈에는 하나의 작업 목적만 포함합니다.
4. 작업 성격에 맞는 라벨을 지정합니다.

---

## Branch Naming

### 브랜치 구조

```text
main                        # 운영 브랜치
develop                     # 개발 브랜치
<type>/#<issue>-<설명>      # 작업 브랜치
```

### 형식

```text
<type>/#<issue_number>-<간단한_설명>
```

| 구성요소 | 설명 | 예시 |
|----------|------|------|
| `type` | 작업 유형 | `feat`, `fix`, `chore`, `docs`, `refactor` |
| `설명` | 간단한 작업 설명 (영문, 케밥케이스) | `signup-api`, `image-upload` |
| `issue_number` | GitHub 이슈 번호 **(필수)** | `#14`, `#23`, `#108` |

### 브랜치 유형

| Type | 설명 |
|------|------|
| `feat` | 새로운 기능 추가 |
| `fix` | 버그 수정 |
| `chore` | 설정, 유지보수 등 일반 작업 |
| `docs` | 문서 작성 및 수정 |
| `refactor` | 코드 리팩터링 |
| `test` | 테스트 코드 추가 및 수정 |
| `hotfix` | 운영 환경의 긴급 수정 |

### 예시

```bash
feat/#14-signup-api          # 회원가입 API 기능 추가
fix/#23-image-upload         # 이미지 업로드 버그 수정
chore/#5-docker-setup        # Docker 환경 설정
docs/#12-api-guide           # API 문서 작성
refactor/#8-token-logic      # 토큰 검증 로직 리팩터링
```

### 규칙

1. 작업 브랜치는 `develop`에서 생성합니다.
2. 브랜치명에는 이슈 번호를 반드시 포함합니다.
3. 설명은 영문 소문자와 하이픈(`-`)을 사용합니다.
4. 하나의 브랜치는 하나의 이슈를 기준으로 작업합니다.

`develop`에서 `main`으로 병합하는 정기 릴리스 PR은 작업 브랜치 규칙의 예외입니다. `develop`에서 직접 생성하고 제목을 `[Release] v2.0.0`처럼 작성합니다. 버전 뒤에 공백을 두고 설명을 붙일 수 있습니다.

- 허용 예시 `[Release] v2.0.0 - 2026-12-18 정기 배포`
- `PR Template Check`에서 소문자 `v`와 점으로 구분한 세 숫자를 검사하고 이미 사용한 태그를 거부합니다. 각 숫자의 불필요한 앞자리 0과 사전 출시 접미사는 허용하지 않습니다.
- 운영 배포에 성공하면 제목의 버전으로 [GitHub Release를 자동 발행](DEPLOYMENT.md#github-release)합니다.

---

## Commit Message

### 형식

```text
<type>: <subject>
```

### 커밋 유형

| Type | 설명 |
|------|------|
| `feat` | 새로운 기능 추가 |
| `fix` | 버그 수정 |
| `docs` | 문서 작성 및 수정 |
| `refactor` | 코드 리팩터링 |
| `test` | 테스트 코드 추가 및 수정 |
| `chore` | 빌드 설정, 의존성, 코드 포맷팅 등 기타 작업 |
| `rename` | 파일 또는 폴더 이름 변경 및 이동 |
| `remove` | 파일 삭제 |

### 규칙

1. **type**: 소문자 영문으로 작성합니다.
2. **subject**: 한글 또는 영문으로 50자 이내로 작성하고 마침표를 붙이지 않습니다.
3. 하나의 커밋에는 하나의 논리적인 변경만 포함합니다.

### 예시

```bash
# 간단한 커밋
git commit -m "feat: 회원가입 API 구현"

# 버그 수정
git commit -m "fix: 이미지 업로드 시 NPE 발생 수정"

# 문서 수정
git commit -m "docs: API 사용 방법 추가"
```

---

## Pull Request

### 제목 형식

```text
[Type] 변경 내용
```

- PR 타입 예시: Feature, Fix, Document, Refactor, Test, Chore, CI, Build, Perf...

### 규칙

1. 작업 브랜치에서 `develop` 브랜치로 PR을 생성합니다.
2. PR 본문에 변경 내용과 테스트 결과를 작성합니다.
3. 관련 이슈는 `Closes #14` 로 연결합니다.
4. PR에는 하나의 이슈에 해당하는 변경만 포함합니다.
5. 리뷰 반영 후 해결된 리뷰 스레드를 정리합니다.
6. 네이밍 [타입] 첫글자는 대문자를 사용합니다.

`develop -> main`의 `[Release]` PR은 여러 선행 작업을 묶는 배포 PR이므로 관련 이슈 연결을 생략할 수 있습니다. 그 외 PR은 브랜치명과 `Closes #이슈번호` 규칙을 그대로 적용합니다.

---

## Issue & PR 연동

- 브랜치 생성 전에 이슈를 먼저 생성합니다.
- 브랜치명에 이슈 번호를 반드시 포함합니다.
- PR 머지 시 이슈가 자동 종료되도록 `Closes #14` 를 작성합니다.
- `develop -> main`의 `[Release]` PR에는 위 이슈 연결 규칙을 적용하지 않습니다.
