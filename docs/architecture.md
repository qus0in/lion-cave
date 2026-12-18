# 시스템 아키텍처 설계서 (`spring4aws`)

## 1. 서비스 개요

`spring4aws`는 사용자가 별도 외부 인증 없이 `username`과 `password`만으로 간편하게 가입하고, **본인의 아바타 사진을 직접 업로드**한 뒤 **단일 공용 채팅방(라운지)**에서 실시간으로 대화할 수 있는 웹 서비스입니다.

- **핵심 기능**
  - `username` / `password` 기반 즉시 회원가입 및 로그인·로그아웃 (HttpOnly Cookie JWT + 계정당 단일 활성 세션 다중 로그인 제한)
  - 프로필 아바타 이미지 업로드·교체·조회 (로컬: 메모리 스토리지 / 운영: S3 + CloudFront)
  - 단일 공용 라운지 실시간 채팅 (SSE 수신 + REST 전송 + 메시지 히스토리 조회)
- **기본 스택**
  - Backend: Amazon Corretto 21, Spring Boot `4.2.0`, Gradle, Spring Security + OAuth2 Resource Server(JWT), Spring Data JPA + OpenFeign QueryDSL, Flyway, Spring Data Redis(Valkey), Spring Cloud AWS S3 `4.2.2`
  - Frontend: Thymeleaf + 0build (`0build.dev`) 제로 빌드 SSR + 모듈화 컴포넌트

---

## 2. 로컬 vs 운영 토폴로지

### 2.1 로컬 개발 환경 (`local` 프로파일)

외부 Docker 컨테이너나 AWS 계정 없이 단일 JVM 프로세스만으로 전체 기능을 실행·검증할 수 있습니다.

```mermaid
flowchart LR
    Browser["Browser (Thymeleaf + 0build + EventSource)"]
    App["Spring Boot App (local)"]
    H2["H2 Database (In-Memory / File)"]
    MemCache["In-Memory Cache (ConcurrentMap)"]
    MemStore["In-Memory Object Storage (Avatar Bytes)"]
    MemBroker["In-Memory Chat Broker (SseEmitter Fan-out)"]
    MemJwt["In-Memory JWT Key & Revocation Store"]

    Browser -->|"HTTP / SSR / REST / SSE"| App
    Browser -->|"GET /local-storage/avatars/..."| App
    App --> H2
    App --> MemCache
    App --> MemStore
    App --> MemBroker
    App --> MemJwt
```

### 2.2 AWS 운영 환경 (`prod` 프로파일)

```mermaid
flowchart LR
    Browser["브라우저"]

    subgraph AWS["AWS"]
        ALB["내부 Application Load Balancer"]
        subgraph ASG["EC2 Auto Scaling 그룹 · t4g.small 인스턴스 2대"]
            App["Docker · Spring Boot"]
        end
        RDS["Amazon RDS for MySQL<br/>회원 정보 · 채팅 메시지"]
        Valkey["ElastiCache for Valkey<br/>캐시 · 활성 세션 · Pub/Sub"]
        CF["CloudFront<br/>HTTPS · HTTP/2"]
        S3["Amazon S3<br/>아바타 저장용 비공개 버킷"]
        CW["CloudWatch Logs"]
    end

    Browser <-->|"HTTPS"| CF
    CF <-->|"VPC 오리진 · SSR · REST · SSE"| ALB
    ALB <-->|"요청 · 응답 · SSE 스트림"| App
    App <-->|"JPA · QueryDSL"| RDS
    App <-->|"캐시 · 세션 관리 · Pub/Sub"| Valkey
    App -->|"아바타 업로드 · 삭제"| S3
    CF -->|"아바타 조회 · OAC 서명"| S3
    App -.->|"stdout · awslogs"| CW
```

---

## 3. 프로파일별 어댑터 매핑 (`local` vs `prod`)

포트 인터페이스는 `domain`(또는 `app`)에 두고, `infra` 계층에서 프로파일별 구현체를 주입합니다.

| 영역 | 포트 / 추상화 | `local` 구현체 | `prod` 구현체 |
| --- | --- | --- | --- |
| 영속성 DB | JPA + QueryDSL + Flyway | H2 (`MySQL` 호환 모드 권장) | MySQL |
| 캐시 | Spring Cache (`CacheManager`) | `ConcurrentMapCacheManager` (메모리) | `RedisCacheManager` (ElastiCache Valkey) |
| 객체 스토리지 | `ObjectStoragePort` | `InMemoryObjectStorageAdapter` (`ui/web/LocalStorageController`가 `LocalObjectReadPort`로 조회해 `app.storage.local-serve-path` 아래로 서빙) | `S3CloudFrontStorageAdapter` (`spring-cloud-aws-starter-s3:4.2.2` + CloudFront URL) |
| 실시간 브로커 | `ChatEventBrokerPort` | `InMemoryChatEventBroker` | `ValkeyChatEventBroker` 발행 + `ValkeyChatMessageListener` 구독 (`RedisMessageListenerContainer`) |
| JWT 키 / 다중 로그인 제한 | `TokenProviderPort`, `ActiveSessionPort` | 메모리 키 + `InMemoryActiveSessionAdapter` (`sid` 단일 세션 추적) | `.env` 주입 키 + `ValkeyActiveSessionAdapter` (`auth:active-session:{memberId}` + `auth:session-evicted` Pub/Sub) |
| 쿠키 보안 속성 | `AuthCookieProperties` | `secure=false`, `httpOnly=true`, `sameSite=Lax` | `secure=true`, `httpOnly=true`, `sameSite=Lax` |

---

## 4. `ui.app.domain.infra` 레이어 및 패키지 구조

```text
net.likelion.spring4aws
├── ui                              # Presentation Layer (SSR, REST, SSE, DTO)
│   ├── web                         # Thymeleaf 페이지 컨트롤러 (Auth, Lounge, Profile)
│   ├── api                         # REST / SSE 컨트롤러 (/api/auth, /api/avatars, /api/chat)
│   ├── dto                         # 요청·응답 DTO, ViewModel
│   └── advice                      # ApiExceptionHandler (ProblemDetail) / WebExceptionHandler (SSR)
├── app                             # Application Layer (Use Cases, Transaction Boundaries)
│   ├── auth                        # 가입, 로그인, 로그아웃 유스케이스
│   ├── member                      # 프로필 조회, 아바타 업로드/교체 유스케이스 (Dirty Checking)
│   └── chat                        # 메시지 저장·발행, 최근 메시지 조회, SSE 구독 관리
├── domain                          # Domain Layer (Entities, Value Objects, Rules, Ports)
│   ├── member                      # Member 엔티티, Username/Avatar 정책, MemberRepository 포트
│   ├── chat                        # ChatMessage 엔티티, 메시지 정책, ChatMessageRepository 포트
│   └── port                        # ObjectStoragePort, ChatEventBrokerPort, ActiveSessionPort, TokenProviderPort 등
└── infra                           # Infrastructure Layer (Framework & External Adapters)
    ├── config                      # Security, JWT, QueryDSL, Cache, Valkey, S3, Async, @ConfigurationProperties
    ├── persistence                 # Spring Data JPA + OpenFeign QueryDSL 구현체
    ├── security                    # Cookie BearerTokenResolver, JWT Encoder/Decoder, EntryPoint/AccessDeniedHandler
    ├── storage                     # local(InMemory) / prod(S3 + CloudFront) 어댑터
    └── messaging                   # local(InMemory) / prod(Valkey Pub/Sub) 브로커 & SseEmitter 레지스트리
```

### 의존성 규칙

- `ui` → `app`, `domain` (읽기용 모델/예외 한정). `ui`에서 `infra` 구현체 직접 참조를 금지합니다(단, 웹 표현 공통 유틸인 `infra.web.ProblemDetailConverter`·`HttpRequestClassifier`는 `ui.advice`와의 중복 제거를 위해 예외적으로 공유합니다).
- `app` → `domain` (엔티티, 포트 인터페이스). `app`에서 AWS SDK / RedisTemplate / Servlet API 직접 참조 금지.
- `domain` → 외부 프레임워크/인프라 구현체 의존 금지 (단, 실용적 균형을 위해 `jakarta.persistence` 엔티티 매핑과 Spring Data JPA Auditing 어노테이션은 허용).
- `infra` → `domain` 및 `app`의 포트를 구현하고 스프링 빈으로 조립 (`infra`에서 `ui` 참조 금지).

---

## 5. 주요 요청·데이터 흐름

### 5.1 실시간 채팅 송수신 (멀티 EC2 + Valkey Pub/Sub)

```mermaid
sequenceDiagram
    participant UserA as User A (EC2 #1)
    participant EC2A as EC2 #1
    participant DB as MySQL
    participant Valkey as ElastiCache Valkey
    participant EC2B as EC2 #2
    participant UserB as User B (EC2 #2)

    UserB->>EC2B: GET /api/chat/stream (HttpOnly JWT Cookie)
    EC2B-->>UserB: 200 text/event-stream (SseEmitter 등록 + Heartbeat)

    UserA->>EC2A: POST /api/chat/messages (JWT Cookie + CSRF Token)
    EC2A->>DB: INSERT chat_messages
    EC2A->>Valkey: PUBLISH chat:lounge (ChatMessageEvent JSON)
    EC2A-->>UserA: 201 Created

    Valkey-->>EC2A: Message (chat:lounge)
    Valkey-->>EC2B: Message (chat:lounge)
    EC2A-->>UserA: SSE event: message
    EC2B-->>UserB: SSE event: message
```

### 5.2 아바타 업로드 및 조회 흐름

1. 사용자가 프로필 화면에서 이미지 파일(`image/jpeg`, `image/png`, `image/webp`, 최대 용량 제한 예: 2~5MB)을 업로드(`POST /api/members/me/avatar`).
2. `domain` 정책에서 MIME 타입, 확장자, 파일 크기 및 매직 바이트(시그니처)를 검증.
3. 고유 키(`avatars/{memberId}/{uuid}.{ext}`) 생성 후 `ObjectStoragePort.upload(...)` 호출.
   - `local`: 인메모리 맵에 바이트 배열 + Content-Type 저장 후 `/local-storage/avatars/...` URL 반환.
   - `prod`: S3 비공개 버킷에 업로드 후 `https://{CLOUDFRONT_DOMAIN}/avatars/...` URL 반환.
4. `Member.updateAvatar(newAvatarKey)` 도메인 메서드를 `@Transactional` 범위에서 호출해 **JPA 더티 체킹(Dirty Checking)**으로 DB를 갱신하고, 회원 프로필 캐시를 무효화한 뒤 이전 아바타 객체를 정리합니다.

### 5.3 다중 로그인 제한 (단일 활성 세션 + SSE 즉시 종료)

1. 로그인 성공 시 UUID 기반 `sid`(JWT `jti`)를 발급하고 `ActiveSessionPort.register(memberId, sid, ttl)`로 계정당 단일 활성 세션을 덮어씁니다.
2. 이전 활성 `sid`가 존재하면 `SessionEvictedEvent(memberId, previousSid, reason)`를 브로커(`local`: 인메모리, `prod`: Valkey Pub/Sub `auth:session-evicted`)로 발행합니다. 로그아웃도 같은 이벤트를 `reason=LOGOUT`으로 발행해 같은 세션의 다른 탭 스트림을 닫습니다.
3. 모든 EC2 인스턴스의 SSE 레지스트리가 해당 `(memberId, sid)`의 열린 `SseEmitter`에 `event: session-expired`(`{"reason": "duplicate_login" | "logout"}`)를 전송하고 연결을 종료합니다.
4. 이후 요청은 JWT의 `sid`를 `ActiveSessionPort.findActiveSessionId(memberId)`와 비교해 거부합니다. 다른 `sid`가 활성이면 중복 로그인(`401 DUPLICATE_LOGIN` 또는 `/login?reason=duplicate_login`), 활성 세션이 없으면 로그아웃·만료(`401 UNAUTHORIZED` 또는 `/login?reason=session_expired`)입니다. 사유 값은 `domain.port.SessionEndReason` 한 곳에서 정의합니다. 로그아웃은 `clearIfMatches(memberId, currentSid)`로 경합 조건을 방지합니다. (상세: [ADR-0009](./adr/0009-single-active-session-multi-login-restriction.md))
5. **쿠키 허용 여부에 따른 유동적 JWT 전송**: 기본은 `HttpOnly` 쿠키를 사용하되, 클라이언트가 쿠키 차단을 감지해 `X-Auth-Transport: bearer`로 요청하고 `app.jwt.allow-bearer-fallback=true`인 경우에만 `sessionStorage` + `Authorization: Bearer`(+ SSE `fetch` ReadableStream) 폴백을 지원합니다. (상세: [ADR-0016](./adr/0016-adaptive-jwt-transport-cookie-and-bearer-fallback.md))

---

## 6. 데이터 모델 및 Flyway 마이그레이션 초안

`src/main/resources/db/migration/` 하위에 Flyway 스크립트를 버전 관리하며, 로컬 H2와 운영 MySQL 모두에서 동작하는 표준 SQL 중심으로 작성합니다.

### 주요 테이블 (`V1__init.sql` 초안)

- **`members`**
  - `id` `BIGINT` PK (Auto Increment)
  - `username` `VARCHAR(30)` NOT NULL UNIQUE
  - `password_hash` `VARCHAR(255)` NOT NULL
  - `avatar_key` `VARCHAR(255)` NULL (미설정 시 기본 아바타 렌더링)
  - `created_at` `TIMESTAMP` NOT NULL
  - `updated_at` `TIMESTAMP` NOT NULL
- **`chat_messages`**
  - `id` `BIGINT` PK (Auto Increment)
  - `sender_id` `BIGINT` NOT NULL FK → `members(id)`
  - `content` `VARCHAR(1000)` NOT NULL
  - `created_at` `TIMESTAMP` NOT NULL
  - 인덱스: PK(`id`)만 사용합니다. 과거 조회는 `id < :beforeId`, 재연결 리플레이는 `id > :afterId` 커서라 별도 인덱스가 필요 없으며, 초기 스키마의 `idx_chat_messages_created_at`은 `V2` 마이그레이션에서 제거했습니다.

---

## 7. 주요 엔드포인트 설계 초안

### SSR 페이지 (`ui.web`)
| 메서드 | 경로 | 설명 | 인증 필요 |
| --- | --- | --- | --- |
| `GET` | `/` | 진입 화면 (인증 시 공용 채팅 라운지로 이동, 미인증 시 로그인/랜딩) | 선택 |
| `GET` | `/login` | 로그인 화면 | 아니오 |
| `GET` | `/signup` | 회원가입 화면 (`username`, `password`) | 아니오 |
| `GET` | `/lounge` | 단일 공용 채팅방 화면 (메시지 목록 + 입력 + 온라인/프로필 바) | 예 |
| `GET` | `/profile` | 내 아바타 업로드·미리보기 및 계정 설정 화면 | 예 |

### API / SSE (`ui.api`)
| 메서드 | 경로 | 설명 | 인증 필요 |
| --- | --- | --- | --- |
| `POST` | `/api/auth/signup` | 회원가입 (성공 시 즉시 JWT 쿠키 발급 또는 로그인 이동) | 아니오 |
| `POST` | `/api/auth/login` | 로그인 및 `ACCESS_TOKEN` HttpOnly 쿠키 발급 | 아니오 |
| `POST` | `/api/auth/logout` | 쿠키 만료 처리 (+ 필요 시 토큰 무효화) | 예 |
| `GET` | `/api/members/me` | 내 정보 및 아바타 URL 조회 | 예 |
| `POST` | `/api/members/me/avatar` | 아바타 이미지 업로드/교체 (`multipart/form-data`) | 예 |
| `DELETE` | `/api/members/me/avatar` | 기본 아바타로 초기화 | 예 |
| `GET` | `/api/chat/messages` | 커서(`beforeId`, `size`) 기반 과거 채팅 내역 조회 (QueryDSL) | 예 |
| `POST` | `/api/chat/messages` | 공용 라운지 메시지 전송 | 예 |
| `GET` | `/api/chat/stream` | SSE 실시간 채팅 스트림 구독 (`text/event-stream`). 재개 지점은 `Last-Event-ID` 헤더 또는 `lastEventId` 쿼리(헤더 우선)이며, 한 페이지를 넘게 뒤처지면 `resync` 이벤트로 최신 페이지 재조회를 요구 | 예 |
| `GET` | `/local-storage/**` | (`local` 프로파일 전용) 인메모리 아바타 이미지 서빙. 경로는 `app.storage.local-serve-path` 설정값 | 아니오 |
| `GET` | `/actuator/health` | ALB Health Check 및 스모크 테스트용 상태 확인 | 아니오 |

---

## 8. 테스트 구조 (TDD / BDD)

상세 정책은 [ADR-0008](./adr/0008-testing-strategy-tdd-bdd-unit-regression-smoke.md)을 따르며, `src/test/java/net/likelion/spring4aws/` 하위도 동일 레이어 구조로 배치합니다.

- **Unit (`domain`, `app`)**: 순수 JUnit 5 + AssertJ + Mockito(또는 Fake)로 도메인 불변식 및 유스케이스 검증.
- **Regression (`@Tag("regression")`)**: 결함 재현 케이스, 보안/입력 경계값, 커서 페이징 경계, 아바타 교체/삭제 및 다중 로그인 경합 엣지 케이스.
- **Smoke (`@Tag("smoke")`)**: `local` 프로파일 컨텍스트 기동, `/actuator/health`, 핵심 SSR/API 라우트, `ProblemDetail` 및 커스텀 에러 페이지 기본 응답 확인.

---

## 9. 설정 외부화 · 예외 처리(`ProblemDetail`) · JPA 영속성 원칙

- **설정 외부화 ([ADR-0010](./adr/0010-externalized-configuration-and-thymeleaf-i18n.md))**:
  - `application.yaml`, `application-local.yaml`, `application-prod.yaml`과 `.env`/환경변수를 조합하고, 도메인·인프라 정책값은 `@ConfigurationProperties` + `@Validated`로 바인딩해 하드코딩을 배제합니다.
  - UI 문구·검증 오류·에러 상세는 `messages.properties` (`messages_ko.properties`)와 `MessageSource`로 외부화합니다.
- **예외 처리 및 커스텀 에러 페이지 ([ADR-0011](./adr/0011-problem-details-error-handling-and-jpa-dirty-checking.md))**:
  - `spring.mvc.problemdetails.enabled=true`로 API 오류를 RFC 9457 `ProblemDetail` (`application/problem+json`)로 표준화합니다.
  - `ApiExceptionHandler`(`@RestControllerAdvice`), `WebExceptionHandler`(`@ControllerAdvice`), Security `AuthenticationEntryPoint`/`AccessDeniedHandler`로 경로·미디어 타입별 응답을 분리합니다.
  - `server.error.whitelabel.enabled=false`로 기본 Whitelabel 페이지를 끄고 `templates/error/{403,404,500,error}.html` 커스텀 페이지를 제공합니다.
- **JPA 더티 체킹 및 트랜잭션 경계 ([ADR-0011](./adr/0011-problem-details-error-handling-and-jpa-dirty-checking.md))**:
  - 영속 엔티티 수정은 `@Transactional` 유스케이스 내 도메인 메서드 + JPA Dirty Checking으로 반영하고, 조회 전용은 `@Transactional(readOnly = true)`를 기본 적용합니다.
  - `spring.jpa.open-in-view=false`를 적용해 SSE 장기 연결과 뷰 렌더링 시 DB 커넥션 점유를 방지합니다.
- **관측성 및 DI 컨벤션 ([ADR-0012](./adr/0012-observability-actuator-logback-and-di-convention.md))**:
  - Actuator는 `health`(Liveness/Readiness 프로브 포함)만 웹 노출하며, `prod`에서는 `show-details=never`로 내부 구성을 마스킹합니다.
  - 모든 로깅은 SLF4J(`@Slf4j`) + 프로파일별 `logback-spring.xml`로 관리하고, 민감 정보(비밀번호·JWT 원문·시크릿)는 로깅을 금지합니다.
  - 모든 스프링 빈 의존성 주입은 `@RequiredArgsConstructor` + `private final` 생성자 주입을 표준으로 합니다.
