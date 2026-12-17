# Architecture Decision Records (ADR)

이 디렉터리는 `spring4aws` 프로젝트의 주요 아키텍처 및 기술 스택 도입 결정을 ADR(Architecture Decision Record) 형식으로 기록합니다.

## ADR 목록

| 번호 | 제목 | 상태 | 작성일 |
| --- | --- | --- | --- |
| [ADR-0001](./0001-use-openfeign-querydsl.md) | 동적 JPA 쿼리 처리를 위해 OpenFeign QueryDSL 도입 예정 | Accepted | 2026-12-17 |
| [ADR-0002](./0002-use-spring-cloud-aws-starter-s3.md) | AWS S3 연동을 위해 `spring-cloud-aws-starter-s3` 4.2.2 도입 예정 | Accepted | 2026-12-17 |
| [ADR-0003](./0003-use-0build-dev.md) | 서버 사이드 렌더링 UI 구성을 위해 0build (`0build.dev`) 도입 예정 | Accepted (적용 중) | 2026-12-17 |
| [ADR-0004](./0004-layered-architecture-ui-app-domain-infra.md) | `ui.app.domain.infra` 4-레이어 아키텍처 및 로컬/운영 어댑터 분리 | Accepted | 2026-12-17 |
| [ADR-0005](./0005-stateless-jwt-httponly-cookie-auth.md) | 간편 가입(`username`/`password`) 및 HttpOnly Cookie 기반 무상태 JWT 인증 | Accepted | 2026-12-17 |
| [ADR-0006](./0006-realtime-chat-sse-and-valkey-pubsub.md) | 단일 공용 채팅방 실시간 통신으로 SSE + REST + Valkey Pub/Sub 도입 예정 | Accepted (도입 예정) | 2026-12-17 |
| [ADR-0007](./0007-aws-infrastructure-and-docker-deployment.md) | Docker 멀티플랫폼 빌드 및 AWS 인프라(`t4g.small` ASG + ALB + CloudFront/S3 + Valkey) | Accepted (도입 예정) | 2026-12-17 |
| [ADR-0008](./0008-testing-strategy-tdd-bdd-unit-regression-smoke.md) | TDD/BDD 기반 유닛·회귀(재귀)·스모크 테스트 전략 | Accepted | 2026-12-17 |
| [ADR-0009](./0009-single-active-session-multi-login-restriction.md) | 다중 로그인 제한(단일 활성 세션) 및 SSE 즉시 만료 전략 | Accepted (SSE 종료는 0.4.0 연계) | 2026-12-17 |
| [ADR-0010](./0010-externalized-configuration-and-thymeleaf-i18n.md) | 외부 설정(`application.yaml`·프로파일·`.env`·`@ConfigurationProperties`) 및 Thymeleaf 메시지 외부화 | Accepted | 2026-12-17 |
| [ADR-0011](./0011-problem-details-error-handling-and-jpa-dirty-checking.md) | `ProblemDetail` 기반 예외 처리, 커스텀 에러 페이지 및 JPA 더티 체킹 원칙 | Accepted | 2026-12-17 |
| [ADR-0012](./0012-observability-actuator-logback-and-di-convention.md) | Actuator 헬스체크, SLF4J/Logback 로깅 및 `@RequiredArgsConstructor` 생성자 주입 컨벤션 | Accepted | 2026-12-17 |
| [ADR-0013](./0013-use-amazon-corretto-21-on-graviton2.md) | AWS 환경 정렬을 위한 Amazon Corretto 21 및 Graviton2(ARM64) 런타임 통일 | Accepted | 2026-12-17 |
| [ADR-0014](./0014-password-hashing-delegating-bcrypt-argon2.md) | `DelegatingPasswordEncoder` + `bcprov-jdk18on` 기반 BCrypt ↔ Argon2id 무중단 비밀번호 해싱 전략 | Accepted | 2026-12-17 |
| [ADR-0015](./0015-theme-and-browser-storage-strategy.md) | 라이트/다크 모드 및 브라우저 저장소(`localStorage`·`sessionStorage`·`IndexedDB`) 역할 분담 | Accepted (IndexedDB 채팅 캐시는 0.4.0 연계) | 2026-12-17 |
| [ADR-0016](./0016-adaptive-jwt-transport-cookie-and-bearer-fallback.md) | 쿠키 허용 여부에 따른 유동적 JWT 전송 전략 (HttpOnly Cookie 우선 + Bearer 폴백) | Accepted (fetch SSE 폴백은 0.4.0 연계) | 2026-12-17 |
| [ADR-0013](./0013-use-amazon-corretto-21-on-graviton2.md) | AWS 환경 정렬을 위한 Amazon Corretto 21 및 Graviton2(ARM64) 런타임 통일 | Accepted | 2026-12-17 |
| [ADR-0014](./0014-password-hashing-delegating-bcrypt-argon2.md) | `DelegatingPasswordEncoder` + `bcprov-jdk18on` 기반 BCrypt ↔ Argon2id 무중단 비밀번호 해싱 전략 | Accepted | 2026-12-17 |
| [ADR-0015](./0015-theme-and-browser-storage-strategy.md) | 라이트/다크 모드 및 브라우저 저장소(`localStorage`·`sessionStorage`·`IndexedDB`) 역할 분담 | Accepted (IndexedDB 채팅 캐시는 0.4.0 연계) | 2026-12-17 |
| [ADR-0016](./0016-adaptive-jwt-transport-cookie-and-bearer-fallback.md) | 쿠키 허용 여부에 따른 유동적 JWT 전송 전략 (HttpOnly Cookie 우선 + Bearer 폴백) | Accepted (fetch SSE 폴백은 0.4.0 연계) | 2026-12-17 |

## 상태 정의

- **Proposed**: 검토 및 논의 중인 제안
- **Accepted (도입 예정)**: 사용이 결정되었으나 아직 빌드/소스 코드에 미반영된 상태
- **Accepted**: 실제 프로젝트에 반영되어 사용 중
- **Deprecated**: 더 이상 신규 사용을 권장하지 않음
- **Superseded**: 후속 ADR에 의해 대체됨
