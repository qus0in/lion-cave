# SemVer 마일스톤 로드맵 (`spring4aws`)

프로젝트 버전은 Gradle(`gradle.properties`의 `version`)에서 [Semantic Versioning](https://semver.org/) 기준으로 관리하며, 마일스톤 단위로 TDD/BDD 테스트(유닛·회귀·스모크)를 통과한 뒤 보고합니다.

| 버전 | 마일스톤명 | 핵심 구현 범위 | 상태 |
| --- | --- | --- | --- |
| **`0.1.0`** | 기반 설정 · 관측성 · 예외 처리 · 공통 UI | Gradle SemVer·의존성(OpenFeign QueryDSL, Spring Cloud AWS S3 4.2.2), `application.yaml`+프로파일(`local`/`prod`)+`.env.example`, `@ConfigurationProperties`, `logback-spring.xml`+MDC, `messages.properties`(i18n), Actuator 헬스체크, `ProblemDetail`+예외 핸들러+커스텀 에러 페이지, 0build+`WindowsKorean`+Coolors 토큰+`favicon.svg` 공통 레이아웃 | 완료 |
| **`0.1.1`** | 0.1.0 리뷰 반영 패치 | 운영 JWT 시크릿 fail-fast(기본값 제거+바이트 길이 검증), 웹 커스텀 404 복구 및 `/login`·`/signup` 플레이스홀더, `.env` gitignore, `ErrorDescriptorResolver`로 `infra`→`ui` 역방향 의존 해소, `@ConfigurationProperties` enum·교차검증, CSP/Referrer 헤더, 요청 액세스 로그+전체 UUID, 테스트 중복 제거 및 커버리지 보강 | 완료 |
| **`0.2.0`** | 간편 가입 · HttpOnly JWT · 다중 로그인 제한 | Flyway `V1__init.sql`, `Member` 도메인·JPA/QueryDSL 리포지토리, BCrypt+Nimbus JWT(`jti`/`sid`)+HttpOnly 쿠키 인증, `ActiveSessionPort`(`local` 인메모리 / `prod` Valkey) 단일 활성 세션 + `clearIfMatches` 로그아웃, `/login`·`/signup` 모듈화 화면 | 완료 |
| **`0.2.1`** | 무중단 BCrypt↔Argon2 비밀번호 해싱 & 타이틀/OG | `DelegatingPasswordEncoder` + `bcprov-jdk18on:1.87`, `AppPasswordProperties`(`APP_PASSWORD_ALGORITHM`), 로그인 시 JPA 더티 체킹 투명 해시 업그레이드, `password_hash VARCHAR(255)`, ADR-0014, 사자굴 타이틀/OG 태그 | 완료 |
| **`0.2.2`** | 리뷰 조치 패치 (DRY·Boot 관용·YAGNI) | `ProblemDetail` 변환/`isApiRequest`/만료 쿠키/회원 DTO 단일화, `Member` Auditing 통일, Security default-deny + 필터 빈 등록 정리, 파생 쿼리 전환, 세션 퇴출 구독자 추가, 미사용 cache/S3/Avatar 선행 선언 제거, Argon2 메모리 기본값 19456 KiB | 완료 |
| **`0.3.0`** | 아바타 업로드 · 스토리지 · 라이트/다크 테마 · 유동 JWT | 아바타 검증 정책(MIME·확장자·용량·매직 바이트), `ObjectStoragePort`(`local` 인메모리 + `/local-storage/**` / `prod` S3 `4.2.2` + CloudFront), **JPA 더티 체킹** + 캐시 무효화, `/profile` 화면 및 `avatar-uploader.js`, **라이트/다크 모드(`theme-init.js` + `localStorage` 설정)**, **쿠키 허용 탐지 + `sessionStorage` Bearer JWT 폴백** | 완료 |
| **`0.4.0`** | 단일 공용 라운지 실시간 채팅 (SSE + Valkey Pub/Sub) | `ChatMessage` 도메인·OpenFeign QueryDSL 커서 조회, `SseEmitterRegistry`(Heartbeat + 중복 로그인 `session-expired` 즉시 종료), `ChatEventBrokerPort`(`local` 인메모리 / `prod` Valkey Pub/Sub), `/lounge` 반응형 `100dvh` 화면, **`sessionStorage` 입력 초안 · `IndexedDB` 최근 메시지 캐시/Outbox · 쿠키 비허용 시 `fetch` SSE 스트림 폴백** | 완료 |
| **`0.4.1`** | 리뷰 조치 패치 (`prod` 기동 결함 · SSE 안정화 · 세션 종료 사유) | **`prod` 차단 결함 3건 수정**(Logback `%wEx` 설정 오류, Redis 캐시 JSON 직렬화, Pub/Sub 리스너 초기화) + Valkey 타임아웃, Security `ASYNC` 디스패치 허용, 스트림 복구(백오프 재연결·`resync`·`lastEventId` 쿼리·ID 순 정렬), `SessionEndReason`(중복 로그인/로그아웃/만료 구분 + 로그아웃 시 스트림 종료), 트랜잭션 연동(아바타 객체 정리·캐시 무효화·발행 실패 격리), `LocalStorageController`의 `ui` 이동, Flyway `V2`(미사용 인덱스 제거) — [조치 보고서](./review-0.4.1.md) | 완료 |
| **`1.0.0`** | 멀티플랫폼 Docker · 운영 하드닝 · 릴리스 마감 | 멀티스테이지 멀티플랫폼 `Dockerfile`(`amd64`/`arm64`), `.dockerignore`, 운영 프로파일·`awslogs` 실행 스크립트/템플릿 검증, ADR 상태 `Accepted` 전환 및 전체 테스트·`bootJar` 최종 검증 | 구현 완료 · AWS 실배포 미검증 |
