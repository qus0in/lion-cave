# `spring4aws` 0.1.0 리뷰

| 항목 | 내용 |
| --- | --- |
| 대상 버전 | `0.1.0` (`gradle.properties`의 `version=0.1.0`) — 기반 설정 · 관측성 · 예외 처리 · 공통 UI |
| 리뷰 일자 | 2026-12-17 |
| 검증 방법 | 전 소스·설정·템플릿·테스트(6파일 / 14개) 점검 + 아래 명령 실행 |
| 빌드 검증 | `./gradlew cleanTest test smokeTest regressionTest` → **BUILD SUCCESSFUL** |
| 런타임 검증 | `./gradlew bootJar` 산출물(88MB) 기동 후 실측: `GET /` 200, `/api/unknown` 401 ProblemDetail, `/lounge` 302 → `/login` 확인 |

**총평:** 로드맵(`docs/roadmap.md:7`)의 "완료" 표기는 대체로 타당합니다. 기반 설정·예외·UI 뼈대는 갖췄고 테스트도 통과합니다. 다만 **0.2 착수 전 고쳐야 할 결함 4건**이 있고, 그중 2건은 보안/운영 리스크입니다.

---

## 잘된 점

- **ProblemDetail 체계:** RFC 9457 확장 필드(`code`/`timestamp`/`fieldErrors`), `application/problem+json`, 한국어 i18n 연동, 500번 내부 메시지 마스킹까지 일관되게 구현됨 (`ui/advice/ProblemDetailFactory.java:17`, `ui/advice/ApiExceptionHandler.java:27`). 회귀 테스트로 CRLF 로그 인젝션 방어(`infra/config/RequestLoggingMdcFilter.java:25`)와 민감정보 마스킹을 검증한 점이 좋음.
- **설정 외부화:** `@ConfigurationProperties` record + `@Validated` 6종 분리, 프로파일별 `local`/`prod` 분리, `.env.example` 명세화.
- **보안 분기:** API는 401 ProblemDetail, SSR은 `/login` 리다이렉트로 나눈 `isApiRequest` 판정과 스모크 테스트가 실측과 일치.
- **레이어·관측성:** `ui/app/domain/infra` 패키지 의도, Actuator `health`만 노출+프로브, 프로파일별 logback, `open-in-view=false`, `@RequiredArgsConstructor` 컨벤션 준수.

---

## 🔴 P0 — 0.2 전에 반드시 수정

### 1. 운영 JWT 시크릿이 공개 기본값으로 폴백

`src/main/resources/application.yaml:47`에 `${JWT_SECRET:local-dev-only-...}` 기본값이 있고 `application-prod.yaml`에 재정의가 없어, prod에서 `JWT_SECRET` 누락 시 전 세계 누구나 아는 키로 서명된 JWT를 위조할 수 있습니다. `size(min=32)` 검증도 문자 수 기준이라 바이트 길이·엔트로피를 보장하지 못합니다.

→ 기본값 제거하고 `prod`에서는 `${JWT_SECRET}`(기본값 없음)로 fail-fast, 로컬용 기본값은 `application-local.yaml`로 이동. `.env.example:27` 플레이스홀더도 "복사 시 그대로 쓰면 위험" 경고 명시.

### 2. 웹 커스텀 에러 페이지가 실제로는 동작하지 않음

실측 결과 `GET /login`·`/h2-console/`은 `templates/error/*.html`이 아닌 Boot 기본 `application/problem+json`(`"No static resource login."`)을 반환했습니다. `spring.mvc.problemdetails.enabled=true`가 `NoResourceFoundException`을 가로채고, `ui/advice/WebExceptionHandler.java:16`의 `basePackages=ui.web` 제한 때문에 정적 리소스 오류는 핸들러 밖으로 나갑니다. 미인증 `GET /unknown`도 404가 아닌 302 → `/login`이라 404 페이지에 도달 불가.

→ 웹 경로용 `NoResourceFoundException` 핸들러를 추가해 `error/404` 뷰로 보내고, 스모크 테스트에 "HTML Accept 시 커스텀 404 렌더링" 케이스 추가. 부수적으로 홈/내비게이션의 `/login`·`/signup` 링크(`templates/components/navbar.html`, `templates/pages/home/index.html`)가 현재 데드링크(JSON 404)입니다. 0.2 전까지는 링크를 숨기거나 임시 플레이스홀더 페이지라도 두는 게 맞습니다.

### 3. `.env`가 `.gitignore`에 없음

`.env.example`은 "Never commit .env"라 적었지만 `.gitignore`에 `.env` 항목이 없습니다. 한 번의 `git add .`로 시크릿이 커밋됩니다.

→ `.env` 추가 (`.env.*` + `!.env.example` 예외 패턴 권장).

### 4. 레이어 의존성 역방향 (ADR 위반)

`infra/security/ProblemDetailAuthenticationEntryPoint.java:10`, `infra/security/ProblemDetailAccessDeniedHandler.java:10`이 `infra.security`에서 `ui.advice.ProblemDetailFactory`를 import합니다. `docs/architecture.md:112`의 "ui에서 infra 직접 참조 금지"와 정합하려면 팩토리를 `domain` 공유부나 `infra`로 옮겨야 합니다(예: `domain.error` 패키지). 현재 구조는 0.4 SSE/Session 도메인이 커질수록 순환 의존성 위험.

---

## 🟠 P1 — 0.2와 함께 개선

- **`RequestLoggingMdcFilter`에 실제 요청 로그가 없음.** 클래스명과 달리 MDC 설정+헤더만 하고 method/URI/status/소요시간을 남기지 않습니다. 액세스 로그 필터(또는 인터셉터) 추가하고, 생성 ID는 12자리 hex(48bit)라 충돌 여지 → 전체 UUID 권장. 0.4 SSE 도입 시 비동기 MDC 전파(`TaskDecorator`)도 함께 계획 필요.
- **예외 핸들러 범위 공백:** `ui/advice/ApiExceptionHandler.java:27`의 `basePackages=ui.api` 패키지가 아직 없어 핸들러가 실서비스에서 닿지 않습니다(단위 테스트로만 검증됨). 또 `Exception.class` 캐치가 `HttpRequestMethodNotSupportedException`(405)까지 500으로 바꿉니다. 405/409(`DataIntegrityViolation`) 등 상태코드별 분리 또는 `ResponseStatusException` 위임 권장. `WebExceptionHandler`는 검증 오류(`MethodArgumentNotValid`)를 500 페이지로 흘리므로 0.2 폼 도입 시 전용 핸들러 필요.
- **의존성 선행 과잉:** Redis·Flyway·S3·OAuth2 Resource Server·Cache가 0.1 시점에 전부 들어와 부트 JAR이 88MB이고, 로컬은 `application-local.yaml`의 autoconfigure exclude 7종 땜질로 막고 있습니다(버전 올릴 때 깨지기 쉬움). 스코프는 로드맵 의도대로 두되, prod JAR에 H2 runtime이 포함되는 문제는 1.0 Docker 단계에서 분리. `local`의 H2 콘솔·`show-details: always`가 기본 프로파일(`spring.profiles.default: local`)이라 프로파일 누락 배포 시 노출되므로, 최소 콘솔은 `local` 명시 활성화 시에만.
- **설정 검증 강화:** `AppStorageProperties.type`이 자유 문자열(→enum), `bucket`/`cloudFrontBaseUrl` 조건부 필수(prod+s3일 때), `AppCookieProperties.sameSite` enum + `secure=true` 강제 조합, `AppChatProperties`의 `defaultPageSize ≤ maxPageSize` 교차검증 권장. 현재는 잘못된 조합이 런타임까지 조용히 통과합니다.
- **보안 헤더·CDN:** `infra/security/SecurityConfig.java:25`는 `frameOptions`만 명시. CSP는 0build·폰트 CDN(`cdn.jsdelivr.net`)을 쓰면 필수인데 SRI(`integrity`) 없이 원격 스크립트를 로드 중입니다. 버전 핀(`0.8.14`)은 있으나 태그 변조·CDN 장애 시 통째로 깨집니다. CSP + SRI 해시(또는 셀프호스팅) 검토.
- **테스트:** `./gradlew test`가 smoke/regression을 포함하는데 별도 태스크로 같은 테스트를 또 돌립니다. 태그 분리 시 중복 실행 정리 필요. 커버리지 공백: `WebExceptionHandler`, `UiViewModelInterceptor`(에러 디스패치 시 `zeroBuildDistBaseUrl` 누락 여부), 403 AccessDenied 분기, `/error` HTML 렌더링, prod 프로파일 기동. `/actuator/env` 테스트의 `not(200)` 단언은 302든 401이든 통과하는 느슨한 검증입니다.
- **i18n:** `fallback-to-system-locale: false` + `use-code-as-default-message: false` 조합은 키 누락 시 그대로 예외가 됩니다. `messages_ko.properties`는 `app.locale=ko` 한 줄뿐이라 사실상 무의미 — 기본 번들이 한국어이므로 제거하거나 실제 ko 번들로 만들 것. `Accept-Language` 기반 로캘 결정 테스트도 없습니다.

---

## 🟡 P2 — 정리

- 루트 `README.md` 부재(실행법·프로파일·환경변수 안내가 `docs/`에 흩어져 있음), ADR 12종 전부 "Accepted (도입 예정)" 상태라 0.1 완료분은 "Accepted (적용 완료)"로 구분하면 추적성 향상.
- `ui/advice/ProblemDetailFactory.java`의 `URI.create(requestUri)`는 잘못된 문자 포함 시 핸들러 안에서 예외 → 500 재유발 가능. 방어 처리 권장. `type` URN은 `duplicate_login`(언더스코어)이라 메시지 키(`duplicate-login`)와 표기 불일치.
- `logback-spring.xml` prod 패턴은 `%msg`를 이중인용으로 감싸 인용문·따옴표 포함 로그가 깨지고 스택트레이스가 한 줄로 뭉개집니다. CloudWatch Insights용이면 JSON 인코더(liblogstash) 전환 검토.
- `forward-headers-strategy: framework`는 모든 환경에서 `X-Forwarded-*`를 신뢰하므로, ALB가 아닌 곳에 직접 노출 시 IP 스푸핑 가능 — 배포 토폴로지 전제조건을 주석/문서에 명시.

---

## 권장 순서

1. **0.1.1 패치:** JWT 기본값 제거 + `.env` gitignore + 웹 404 수정
2. **0.2 착수 전제:** `ProblemDetailFactory` 이동 + 요청 로그·예외 분리
3. **0.2 진행:** 테스트 공백을 메우며 간편 가입·JWT 구현
