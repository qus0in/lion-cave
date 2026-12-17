# `spring4aws` 문서 허브

아바타 업로드 및 실시간 공용 채팅 서비스를 위한 아키텍처 설계, UI 디자인 시스템, AWS 배포 가이드 및 ADR(Architecture Decision Records) 모음입니다.

## 설계 문서

- [SemVer 마일스톤 로드맵](./roadmap.md) — `0.1.0` ~ `1.0.0` Gradle SemVer 기준 단계별 구현 계획
- [시스템 아키텍처 설계서](./architecture.md) — 로컬(`local`) vs AWS 운영(`prod`) 토폴로지, `ui.app.domain.infra` 레이어 구조, 프로파일별 어댑터 매핑, DB/Flyway 초안 및 API/SSE 흐름
- [UI · 디자인 시스템 및 프론트엔드 모듈화 가이드](./design-system.md) — Thymeleaf + 0build 컴포넌트 모듈화, `WindowsKorean` 웹폰트, 무채색 주조 + Coolors 5색 시맨틱 토큰, 추상적 Favicon SVG 명세
- [Docker 멀티플랫폼 및 AWS 배포 · 운영 가이드](./deployment-aws.md) — 멀티플랫폼 Docker 빌드, `.env` 명세, EC2 `t4g.small` 2대 ASG + ALB + CloudFront/S3 OAC + ElastiCache for Valkey 운영 청사진
- [0.1.0 리뷰](./review-0.1.0.md) — 기반 설정·관측성·예외 처리·공통 UI 마일스톤 점검 결과와 P0/P1/P2 개선점 (2026-12-17)
- [0.2.2 조치 보고서](./review-0.2.2.md) — 0.2.1 리뷰 지적사항 조치 결과와 유지 결정 기록 (2026-12-17)
- [0.3.0 리뷰](./review-0.3.0.md) — 아바타 업로드·스토리지·테마·유동 JWT 점검 결과와 P1/P2 개선점 (2026-12-17)

## 로컬 실행 방법

사전 준비: Amazon Corretto 21(toolchain 자동 다운로드), 외부 서비스 불필요(`local` 프로파일은 인메모리 H2 + 인메모리 어댑터 가정을 전제로 하며, 현재 0.1.0은 별도 컨테이너 없이 단일 JVM으로 기동).

```bash
# 1) 환경 변수 템플릿 복사 (운영용 .env는 Git에 커밋하지 않음)
cp .env.example .env

# 2) 로컬 실행 (기본 프로파일 local, http://localhost:8080)
./gradlew bootRun

# 3) 테스트 (유닛 + 스모크 + 회귀)
./gradlew test smokeTest regressionTest

# 4) 실행 JAR 빌드
./gradlew bootJar
```

- 기동 확인: `GET /` 화면 렌더링, `GET /actuator/health` → `UP`, 미인증 `GET /api/**` → 401 `application/problem+json`.
- 운영(`prod`) 실행·환경 변수·Docker/AWS 배포 절차는 [배포 가이드](./deployment-aws.md)를 따릅니다. `prod` 프로파일은 `DB_URL`/`DB_USERNAME`/`DB_PASSWORD`, `VALKEY_HOST`, `AWS_S3_BUCKET`, `CLOUDFRONT_BASE_URL`, `JWT_SECRET`(32바이트 이상) 주입이 필수입니다.

## Architecture Decision Records (ADR)

전체 목록은 [docs/adr/README.md](./adr/README.md)에서 확인할 수 있습니다.

- [ADR-0001](./adr/0001-use-openfeign-querydsl.md): OpenFeign QueryDSL 도입 예정
- [ADR-0002](./adr/0002-use-spring-cloud-aws-starter-s3.md): Spring Cloud AWS S3 Starter `4.2.2` 도입 예정
- [ADR-0003](./adr/0003-use-0build-dev.md): 0build (`0build.dev`) 도입 예정
- [ADR-0004](./adr/0004-layered-architecture-ui-app-domain-infra.md): `ui.app.domain.infra` 4-레이어 아키텍처 및 로컬/운영 어댑터 분리
- [ADR-0005](./adr/0005-stateless-jwt-httponly-cookie-auth.md): 간편 가입(`username`/`password`) 및 HttpOnly Cookie 기반 무상태 JWT 인증
- [ADR-0006](./adr/0006-realtime-chat-sse-and-valkey-pubsub.md): 단일 공용 채팅방 실시간 통신(SSE + REST + Valkey Pub/Sub)
- [ADR-0007](./adr/0007-aws-infrastructure-and-docker-deployment.md): Docker 멀티플랫폼 빌드 및 AWS 인프라(`t4g.small` ASG + ALB + CloudFront/S3 + Valkey)
- [ADR-0008](./adr/0008-testing-strategy-tdd-bdd-unit-regression-smoke.md): TDD/BDD 기반 유닛·회귀(재귀)·스모크 테스트 전략
- [ADR-0009](./adr/0009-single-active-session-multi-login-restriction.md): 다중 로그인 제한(단일 활성 세션) 및 SSE 즉시 만료 전략
- [ADR-0010](./adr/0010-externalized-configuration-and-thymeleaf-i18n.md): 외부 설정(`application.yaml`·프로파일·`.env`·`@ConfigurationProperties`) 및 Thymeleaf 메시지 외부화
- [ADR-0011](./adr/0011-problem-details-error-handling-and-jpa-dirty-checking.md): `ProblemDetail` 기반 예외 처리, 커스텀 에러 페이지 및 JPA 더티 체킹 원칙
- [ADR-0012](./adr/0012-observability-actuator-logback-and-di-convention.md): Actuator 헬스체크, SLF4J/Logback 로깅 및 `@RequiredArgsConstructor` 생성자 주입 컨벤션
- [ADR-0013](./adr/0013-use-amazon-corretto-21-on-graviton2.md): AWS 환경 정렬을 위한 Amazon Corretto 21 및 Graviton2(ARM64) 런타임 통일
- [ADR-0014](./adr/0014-password-hashing-delegating-bcrypt-argon2.md): `DelegatingPasswordEncoder` + `bcprov-jdk18on` 기반 BCrypt ↔ Argon2id 무중단 비밀번호 해싱 전략
- [ADR-0015](./adr/0015-theme-and-browser-storage-strategy.md): 라이트/다크 모드 및 브라우저 저장소(`localStorage`·`sessionStorage`·`IndexedDB`) 역할 분담
- [ADR-0016](./adr/0016-adaptive-jwt-transport-cookie-and-bearer-fallback.md): 쿠키 허용 여부에 따른 유동적 JWT 전송 전략 (HttpOnly Cookie 우선 + Bearer 폴백)
- [ADR-0013](./adr/0013-use-amazon-corretto-21-on-graviton2.md): AWS 환경 정렬을 위한 Amazon Corretto 21 및 Graviton2(ARM64) 런타임 통일
- [ADR-0014](./adr/0014-password-hashing-delegating-bcrypt-argon2.md): `DelegatingPasswordEncoder` + `bcprov-jdk18on` 기반 BCrypt ↔ Argon2id 무중단 비밀번호 해싱 전략
- [ADR-0015](./adr/0015-theme-and-browser-storage-strategy.md): 라이트/다크 모드 및 브라우저 저장소(`localStorage`·`sessionStorage`·`IndexedDB`) 역할 분담
- [ADR-0016](./adr/0016-adaptive-jwt-transport-cookie-and-bearer-fallback.md): 쿠키 허용 여부에 따른 유동적 JWT 전송 전략 (HttpOnly Cookie 우선 + Bearer 폴백)
