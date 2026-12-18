# `spring4aws` 0.4.1 조치 보고서

| 항목 | 내용 |
| --- | --- |
| 대상 버전 | `0.4.1` (리뷰 조치 패치) — [0.4.0 리뷰](./review-0.4.0.md) 지적사항과, 이번에 실제 구동으로 새로 찾은 결함에 대한 조치 결과 |
| 조치 일자 | 2026-12-18 |
| 검증 방법 | `./gradlew cleanTest test smokeTest regressionTest bootJar` → **BUILD SUCCESSFUL, 112개 테스트 실패 0** (기준선 73개) / `local` 프로파일 실구동 + 실제 브라우저 시나리오 / **`prod` 프로파일 2노드 실구동**(MySQL 8.0 + Valkey 호환 Redis 7 컨테이너) |

> 이번 패치에서 가장 중요한 결과는 **`prod` 프로파일이 지금까지 한 번도 기동·동작할 수 없는 상태였다**는 점입니다(§1). [0.2.2 조치 보고서](./review-0.2.2.md)가 "미검증 범위"로 남겨 둔 항목을 실제 컨테이너로 확인하면서 드러났습니다.

---

## 1. 운영(`prod`) 프로파일 차단 결함 (신규 발견)

기존 테스트는 전부 `local` 프로파일이라 아래 결함은 어떤 테스트에도 잡히지 않았습니다. 세 건 모두 서로 독립적이며, 앞의 것이 뒤의 것을 가리고 있었습니다.

| 결함 | 원인 | 조치 |
| --- | --- | --- |
| **기동 불가** — `Logback configuration error detected`로 시작 단계에서 종료 | `logback-spring.xml`의 prod 패턴이 `%wEx`를 쓰지만, 이 변환어를 등록하는 Spring Boot `defaults.xml`을 include하지 않음 | `defaults.xml` include 추가. 프로파일별 로그 설정 초기화를 검증하는 `LogbackConfigurationTest` 추가(원본 설정에서는 `prod` 케이스가 실패함을 확인) |
| **프로필 조회 전부 500** — `/api/members/me`, `/lounge`, `/profile` | Redis 캐시 기본값인 JDK 직렬화가 `Serializable`이 아닌 `MemberProfileView` 레코드를 쓰지 못함 | `ValkeyCacheConfig` 신설: 캐시별 값 타입을 선언하고 JSON(`JacksonJsonRedisSerializer`)으로 저장. TTL은 기존 `spring.cache.redis.time-to-live`를 그대로 적용. `ValkeyCacheConfigTest` 추가 |
| **실시간 전달·세션 퇴출 미동작** — Pub/Sub 수신마다 `NullPointerException` | `MessageListenerAdapter`를 빈이 아닌 `new`로 만들어 `afterPropertiesSet()`이 호출되지 않음(`invoker == null`) | 두 리스너가 `MessageListener`를 직접 구현하도록 변경하고 리플렉션 어댑터 제거. 테스트를 컨테이너가 호출하는 `onMessage` 진입점 기준으로 변경 |
| Valkey 장애 시 요청이 60초 대기 | Lettuce 기본 명령 타임아웃(60초). 인증된 모든 요청이 활성 세션을 Valkey에서 읽음 | `application-prod.yaml`에 `connect-timeout`/`timeout` 2초(`VALKEY_CONNECT_TIMEOUT`, `VALKEY_TIMEOUT`) 추가 |

## 2. 실시간 스트림 (SSE)

| 항목 | 조치 |
| --- | --- |
| **스트림이 끝날 때마다 ERROR 스택트레이스** (신규 발견) | SSE 종료·타임아웃·끊김 시의 `ASYNC` 재디스패치가 Security에서 거부되고 있었습니다(JWT 필터는 `OncePerRequestFilter`라 재디스패치에서 실행되지 않음). `SecurityConfig`에 `dispatcherTypeMatchers(ASYNC).permitAll()` 추가. 스모크 테스트가 `asyncDispatch`까지 검증하며, 규칙을 빼면 `AuthorizationDeniedException`으로 실패함을 확인 |
| 클라이언트가 먼저 끊으면 "Unhandled API exception" (위 수정으로 드러남) | `ApiExceptionHandler`에 `AsyncRequestNotUsableException` 전용 핸들러 추가(본문 없이 DEBUG 로그) |
| **P1-2 토큰 만료 후 스트림 미복구** | 쿠키 모드: `EventSource`가 `CLOSED`가 되면 세션 엔드포인트(`/api/members/me`)로 원인을 확인해 세션 종료면 로그인으로, 일시 장애면 백오프+지터(1초~30초)로 재연결. Bearer 모드: 401 본문의 `code`로 사유 구분. 전송·더 보기 경로의 401도 같은 흐름으로 통일 |
| 리플레이 공백 (`max-page-size` 초과분 유실) | `ChatUseCase.getMessagesAfter`가 한 페이지를 넘으면 일부만 보내지 않고 overflow를 반환, 서버는 `resync` 이벤트를 보내고 클라이언트는 최신 페이지로 다시 그립니다 |
| 초기 로드~스트림 연결 사이 메시지 유실 (신규 발견) | 새 `EventSource`는 `Last-Event-ID` 헤더를 보낼 수 없으므로 `?lastEventId=` 쿼리로 재개 지점을 전달(헤더가 있으면 헤더 우선) |
| 리플레이·실시간 메시지 순서 뒤섞임 | 클라이언트 삽입을 단일 함수로 모아 항상 ID 순서로 배치하고 중복 제거 |
| afterCommit 발행 실패 시 저장됐는데 500 | `TransactionCallbacks`(신규, `app/support`)로 커밋 후 작업을 best-effort 처리: 실패는 WARN 로그만 남기고 응답은 201 |
| 로그아웃해도 다른 탭의 스트림이 열려 있음 (신규 발견) | 로그아웃 시에도 세션 종료 이벤트를 발행해 같은 세션의 스트림을 즉시 닫습니다(`reason: logout`). 퇴출 알림 발행 실패는 로그인·로그아웃을 실패시키지 않습니다 |
| 하트비트 설정 이중화 | `@Scheduled` 플레이스홀더의 중복 기본값 제거, 미사용 `ChatPolicyConfig.sseTimeoutMillis/heartbeatIntervalMillis` 삭제 |

## 3. 인증 · 세션

| 항목 | 조치 |
| --- | --- |
| **로그인 페이지에 중복 로그인 경고가 항상 표시** (신규 발견) | `th:if`와 `th:replace`를 같은 태그에 두면 `th:replace`가 먼저 실행되어 조건이 사라집니다. 조건을 감싸는 `th:block`으로 이동. 스모크 테스트에 사유 없는 `/login` 단언 추가 |
| 로그아웃·만료도 "중복 로그인"으로 안내 (신규 발견) | `ActiveSessionPort.isActive` → `findActiveSessionId`로 바꿔 "다른 세션이 활성(중복 로그인)"과 "활성 세션 없음(로그아웃·만료)"을 구분. 사유는 `SessionEndReason`(`duplicate_login`/`logout`/`session_expired`) 한 곳에서 정의하며 리다이렉트 쿼리·SSE 페이로드·로그인 안내가 공유. 만료 안내 문구(`ui.auth.session-expired`) 추가, 만료 시에는 입력 초안을 보존 |
| Bearer 폴백을 꺼도 `Authorization` 헤더 인증이 동작 (신규 발견) | `JwtCookieAuthenticationFilter`가 `allow-bearer-fallback=false`면 헤더를 읽지 않도록 변경. `JwtCookieAuthenticationFilterTest` 추가 |
| `X-Auth-Transport`/`bearer` 상수 중복 | `AuthTransportPolicy`로 단일화(`SecurityConfig`, `AuthApiController` 공유) |

## 4. 0.3.0 이월 P1

| 항목 | 조치 |
| --- | --- |
| 아바타 이전 객체를 트랜잭션 안에서 삭제 | 이전 객체는 **커밋 후에만** 삭제하고, 롤백(커밋 실패 포함) 시에는 새로 올린 객체를 보상 삭제합니다 |
| `LocalStorageController`가 `infra`에 있고 경로 하드코딩 | `ui/web`으로 이동하고 `app/storage/LocalObjectReadPort`를 통해 조회. 라우트·Security 허용 경로·공개 URL이 모두 `app.storage.local-serve-path` 하나에서 나오며, 형식(`/`로 시작, 끝 슬래시 없음)을 설정 검증으로 강제 |
| 캐시가 트랜잭션을 인지하지 못함 | `CacheConfig`가 `TransactionAwareCacheManagerProxy`를 반환: 트랜잭션 안의 무효화·저장은 커밋 후 반영, 롤백 시 미반영. `CacheTransactionAwarenessTest` 추가 |

## 5. 설정 · 스키마 · 정리 (P2)

| 항목 | 조치 |
| --- | --- |
| 메시지 길이 상한과 컬럼 길이 미연동 | `ChatMessage.CONTENT_MAX_LENGTH`(1000)를 단일 기준으로 `@Column`과 `AppChatProperties`의 `@Max`가 공유 |
| 미사용 인덱스 | `V2__drop_unused_chat_created_at_index.sql`로 `idx_chat_messages_created_at` 제거(MySQL 8.0과 H2 양쪽에서 적용 확인) |
| SSR `Asia/Seoul` vs JS 로컬 시간 불일치 | `<time datetime>`을 출력하고 클라이언트가 문서 언어·사용자 시간대로 다시 표시(SSR 문구는 스크립트 미동작 시 대체값) |
| IndexedDB 유령 메시지 | 서버 렌더 목록이 비어 있으면 캐시를 불러오지 않고 비웁니다(남은 캐시의 ID가 새 메시지와 충돌하던 문제) |
| `SchedulingAndAsyncConfig` 명칭·죽은 코드 | `SchedulingConfig`로 이름을 바꾸고 사용되지 않던 `mdcTaskDecorator` 제거 |
| `/profile`이 `LoungePageController`에 혼재 | `ProfilePageController`로 분리, 미사용 `currentUser` 모델 속성 제거 |
| 더 보기 실패가 조용히 무시됨 | 오류 배너 표시 |

## 6. 확인 후 유지 결정 / 결정이 필요한 항목

| 항목 | 상태 |
| --- | --- |
| 온라인 접속자 수 집계 | **결정 필요.** 현재 노드별 집계라 2대 운영 시 노드마다 다른 값을 보여 줍니다 |
| 전송 스로틀링 · 회원당 연결 수 상한 | **결정 필요.** 기준값(분당 메시지 수, 동시 스트림 수)이 정해져야 구현할 수 있습니다 |
| IndexedDB 메시지 캐시 | **결정 필요.** §5 수정 후에는 쓰기만 하고 읽지 않습니다. ADR-0015의 "재방문 즉시 렌더링"을 구현할지, 캐시를 제거할지 선택이 필요합니다 |
| 세션 저장소(Valkey) 장애 시 응답 형식 | **결정 필요.** 필터 단계 예외라 `problem+json`이 아닌 기본 500 JSON으로 응답합니다(fail-closed는 의도대로 동작) |
| `prod` 프로파일 자동 테스트 | **결정 필요.** §1의 재발을 막으려면 Testcontainers 기반 prod 스모크 테스트가 필요하지만 의존성과 CI Docker 요건이 추가됩니다. 이번에는 수동 컨테이너 검증으로 대체했습니다 |
| 브로드캐스트 직렬 루프 · Pub/Sub 수신 순서 | 유지. 클라이언트가 ID 순서로 정렬하므로 표시 순서는 보장됩니다 |
| `ChatMessageEvent.senderAvatarUrl`의 도메인 위치 | 유지(0.4.0 리뷰 메모 그대로) |
| 아바타 용량 제한 이중 설정, `h2-console` 허용 경로, CSP 범위, 로그인 시도 제한 | 이번 범위에서 제외. 1.0.0 운영 하드닝에서 다룹니다 |
| 리플레이 도중 연결이 끊기는 경우 | 유지. 재개 지점이 "받은 것 중 최대 ID"라, 리플레이 도중 실시간 메시지가 먼저 도착한 뒤 끊기면 그 사이 메시지를 놓칠 수 있습니다(재진입 시 복구) |

## 7. 검증 결과

- `./gradlew cleanTest test smokeTest regressionTest bootJar` → **BUILD SUCCESSFUL, 112개 테스트 전부 통과** (유닛 39 · 스모크 16 · 회귀 57, 기준선 73개) / `spring4aws-0.4.1.jar` 생성
- `local` 프로파일 실구동: 스트림 종료(서버 타임아웃·클라이언트 선종료·퇴출) 시 **ERROR 0건, 스택트레이스 0줄**(기준선은 스트림이 끝날 때마다 ERROR 스택트레이스가 2~3건씩 남았고, 한 차례 점검에서 ERROR 8건)
- 실제 브라우저 시나리오(가입 → 라운지): 실시간 수신, 본인 메시지 중복 제거, 재연결 공백 중 메시지 리플레이, 더 보기 정렬, 한 페이지 초과 시 `resync`, 중복 로그인·로그아웃·세션 만료 각각의 화면 전환과 안내 문구, 만료 시 초안 보존
- `prod` 프로파일 2노드 실구동(MySQL 8.0 + Redis 7): Flyway V1·V2 적용 및 `ddl-auto=validate` 통과, 노드 간 메시지 전달, Redis JSON 캐시 저장·TTL 600초·무효화, 노드 간 로그아웃/중복 로그인 스트림 종료, **ERROR 0건**, 스택트레이스 한 줄 출력 확인
- 미검증 범위: `S3CloudFrontStorageAdapter`의 실제 S3 호출(외부 호출이라 실행하지 않음), ElastiCache TLS 연결(`VALKEY_SSL_ENABLED=true`), ALB/CloudFront 경유 SSE

## 8. 후속 작업

- §6의 "결정 필요" 다섯 항목 확정
- 1.0.0: 실제 AWS 환경에서 S3 업로드·ElastiCache TLS·ALB Idle Timeout과 SSE 하트비트 조합 검증
