# `spring4aws` 0.4.0 리뷰

| 항목 | 내용 |
| --- | --- |
| 대상 버전 | `0.4.0` — 단일 공용 라운지 실시간 채팅 (SSE + Valkey Pub/Sub) |
| 리뷰 일자 | 2026-12-18 |
| 검증 방법 | 전 소스 점검 + `./gradlew clean test smokeTest regressionTest` → **BUILD SUCCESSFUL, 73개 테스트 실패 0** |

**총평:** 0.4.0 범위(SSE 스트림·커서 조회·Pub/Sub·클라이언트 저장소·Bearer 폴백)는 구현됐고 테스트도 통과합니다. 다만 **0.3.0 리뷰 P1 3건이 패치 없이 이월**됐고, **토큰 만료 후 스트림 복구 결함 1건**을 우선 조치해야 합니다. 데이터 손상이나 보안상 치명 결함은 없습니다.

---

## 잘된 점

- **XSS 안전 렌더링:** SSR은 `th:text`를 쓰고(`templates/components/chat-message.html`), 클라이언트는 `createElement` + `textContent`만 사용해 신뢰할 수 없는 내용에 `innerHTML`을 쓰지 않습니다(`static/js/chat-stream.js`의 `buildMessageElement`). 스모크 테스트가 `<script>` 저장 후 이스케이프를 직접 확인합니다.
- **커밋 후 발행:** `ChatUseCase.sendMessage`는 `TransactionSynchronization.afterCommit`에서 발행하므로 롤백된 메시지가 브로드캐스트되지 않습니다(`app/chat/ChatUseCase.java`). 채팅에는 0.3.0에서 지적된 "커밋 전 외부 효과" 문제가 처음부터 없습니다.
- **커서 페이징:** ID 커서 기반 `findRecentBefore`/`findAfter`, `size + 1` 조회로 `hasMore`·`nextBeforeId` 계산, sender `fetchJoin`으로 N+1 방지(`infra/persistence/QuerydslChatMessageRepository.java`).
- **포트 추상화와 레이어:** `ChatEventBrokerPort`(`!prod` 인메모리 / `prod` Valkey)와 `ChatStreamPort`를 두어 `ChatApiController`는 구현체를 모릅니다. 컨트롤러가 `ui`에 있어 ADR-0004를 지켰습니다.
- **SSE 즉시 퇴출 (ADR-0009 완결):** `EmitterKey(memberId, sessionId, connectionId)`로 같은 세션의 멀티탭 연결을 전부 종료하고 `session-expired` 이벤트를 보냅니다(`infra/messaging/SseEmitterRegistry.java`). 클라이언트는 세션 캐시를 정리한 뒤 로그인 페이지로 이동합니다.
- **재연결과 Bearer 폴백 (ADR-0016 완결):** `Last-Event-ID`로 유실 구간을 보충하고, 쿠키 비허용 시 `fetch` 스트림 파서로 전환하되 토큰을 URL이 아닌 `Authorization` 헤더로 보냅니다.
- **입력 UX:** IME 조합 중 Enter 전송 방지(`event.isComposing`), 초안 `sessionStorage` 저장, 전송 중 버튼 비활성화.
- **설정 검증:** `AppChatProperties`가 `@Min`·`@NotBlank`·`@AssertTrue`(defaultPageSize ≤ maxPageSize)로 기동 중 설정 오류를 차단합니다.

---

## 🔴 P1 — 우선 조치

### 1. 0.3.0 리뷰 P1 3건이 미조치 상태로 이월됨

0.3.0 리뷰의 우선 조치 3건이 패치 버전 없이 0.4.0으로 넘어왔습니다(해당 파일은 0.3.0 커밋 이후 변경 없음).

- 아바타 이전 객체 삭제가 여전히 트랜잭션 안에서 실행됩니다(`app/member/MemberProfileUseCase.java`의 `deleteQuietly(previousAvatarKey)`). 커밋 실패 시 DB는 삭제된 객체를 참조합니다. 채팅의 `afterCommit` 방식을 그대로 적용하면 됩니다.
- `LocalStorageController`가 여전히 `infra/storage`에 있고, 경로 `/local-storage/{*key}`가 하드코딩이라 `local-serve-path` 설정과 어긋날 수 있습니다.
- `CacheConfig`에 트랜잭션 인식 캐시 매니저가 없어 `@CacheEvict`가 커밋 전에 실행됩니다.

→ 셋을 0.4.1 패치로 묶어 처리해야 합니다.

### 2. 토큰 만료 후 스트림이 복구되지 않음

- **쿠키 모드:** `connectEventSource`의 `onerror`가 `readyState`를 확인하지 않고 상태만 "재연결 중"으로 바꿉니다(`static/js/chat-stream.js`). SSE 스펙상 200이 아닌 응답은 연결을 실패로 종료하고 자동 재연결을 하지 않습니다. 서버 타임아웃(기본 30분)으로 인한 정상 종료는 브라우저가 재연결하지만, 액세스 쿠키 `Max-Age`(기본 3600초)가 지난 뒤의 재연결은 401으로 끝납니다. 이후 화면은 "재연결 중"으로 머물고 실시간 수신이 조용히 멈춥니다.
- **Bearer 모드:** 401을 무조건 `handleSessionExpired()`로 보내(`/login?reason=duplicate_login`, `connectBearerFetchStream`) 단순 만료도 "다른 기기에서 로그인" 경고로 표시됩니다.

→ 쿠키 모드는 `readyState === EventSource.CLOSED`면 재연결 대신 로그인으로 보내고, Bearer 모드는 응답 `code`가 `DUPLICATE_LOGIN`일 때만 중복 로그인 경로로 보내야 합니다.

---

## 🟠 P2 — 개선 권장

- **발행 실패 시 저장은 됐는데 500:** `afterCommit`에서 던진 예외는 호출자에게 전파되는데 `publishAfterCommit`과 `ValkeyChatEventBroker.publishMessage` 모두 예외를 처리하지 않습니다. Valkey 발행이 실패하면 메시지는 저장됐지만 클라이언트는 에러를 받고, 입력값이 남아 재전송 시 중복 메시지가 생깁니다. → `afterCommit` 안에서 잡고 로그만 남기세요(유실분은 재연결 replay로 보충).
- **브로드캐스트가 직렬 루프:** `broadcastMessage`와 `sendHeartbeats`가 전체 emitter에 동기적으로 순차 전송합니다. 한 클라이언트의 쓰기가 지연되면 같은 노드의 다른 구독자 전파도 밀립니다(prod에서는 Valkey 리스너 스레드 하나에서 실행). → emitter별 전송을 별도 실행기에 위임하거나 쓰기 타임아웃을 두세요.
- **유실 구간이 `max-page-size`를 넘으면 누락:** `findAfter`가 ID 오름차순으로 앞쪽 N건만 반환하므로(`infra/persistence/QuerydslChatMessageRepository.java`), 기본 100건을 넘는 유실 시 가장 오래된 구간만 보충되고 중간 구간은 채워지지 않습니다. 클라이언트에 구간 감지가 없습니다. 또한 `subscribe`가 emitter 등록 뒤에 replay하므로 그 사이 수신된 실시간 메시지가 더 오래된 메시지보다 먼저 그려질 수 있습니다. → replay 결과가 한 페이지에 꽉 차면 `beforeId`로 재동기화하고, 삽입 시 ID 순으로 정렬하세요.
- **온라인 접속자 수가 노드 로컬 집계:** `countUniqueMembers()`는 자기 노드의 emitter만 셉니다. prod 2대 구성에서는 접속 노드별로 다른 수가 표시됩니다. → Pub/Sub로 합산하거나 노드 로컬 값임이 드러나게 표기를 바꾸세요.
- **하트비트 설정 이중화:** `SseEmitterRegistry`가 `@Scheduled(fixedDelayString = "${app.chat.heartbeat-interval-millis:25000}")`를 쓰는 바람에 `AppChatProperties.heartbeatIntervalMillis`와 `ChatPolicyConfig.heartbeatIntervalMillis()`는 선언만 되고 쓰이지 않습니다. 기본값 `25000`도 주석과 `application.yaml`에 중복됩니다. 또한 같은 클래스가 `sseTimeoutMillis`는 `AppChatProperties`에서 직접 읽어 정책 인터페이스와 불일치합니다. → `SchedulingConfigurer`로 주입받거나 사용하지 않는 메서드를 제거하세요.
- **메시지 길이 상한과 컬럼 길이 미연동:** `APP_CHAT_MAX_MESSAGE_LENGTH`를 1000 넘게 올리면 정책 검증은 통과하지만 `content VARCHAR(1000)` 삽입에서 실패합니다. → `AppChatProperties`에 `@Max(1000)` 교차검증을 두세요.
- **미사용 인덱스:** `idx_chat_messages_created_at (created_at DESC, id DESC)`은 실제 쿼리가 ID 커서(PK)만 쓰므로 사용되지 않습니다.
- **전송 빈도·연결 수 상한 없음:** `POST /api/chat/messages`에 스로틀링이 없고 회원당 SSE 연결 수 제한도 없습니다. 인증된 사용자 전제라 실해는 제한적이나 1.0.0 하드닝 범위입니다.
- **시간 표기 불일치:** SSR은 `Asia/Seoul` 고정(`chat-message.html`), JS는 클라이언트 로컬 시간 + `ko-KR` 하드코딩(`formatTime`)이라 비한국 사용자에게 두 값이 어긋나고 메시지 키도 적용되지 않습니다.
- **IndexedDB 캐시 실효성:** SSR이 초기 이력을 그려주므로 로드 경로(`renderedIds.size === 0`)는 서버에 메시지가 없을 때만 실행됩니다. 반면 저장은 메시지마다 `openDb()` → `close()`로 수행됩니다. ADR-0015의 계획이지만 비용 대비 효과가 낮아 1.0.0 전 재검토가 필요합니다. `window.appStorage.openDb`도 외부에서 쓰이지 않습니다.
- **`SchedulingAndAsyncConfig` 명명:** `@EnableAsync`가 없는데 이름에 Async가 들어가고, `mdcTaskDecorator`는 요청 컨텍스트가 없는 `@Scheduled` 작업에서는 사실상 작동하지 않습니다.
- **테스트 공백:** `ChatUseCaseTest`는 트랜잭션 없이 실행되어 `afterCommit` 분기(실제 운영 경로)를 검증하지 않습니다. `Last-Event-ID` replay, 하트비트, Bearer fetch 스트림 파서, 실제 Valkey 구독(2노드 팬아웃)은 테스트가 없습니다. JS는 스모크의 문자열 포함 확인 수준입니다.

---

## Spring Boot 4.2 / 스타일 준수 점검

- ✅ `SseEmitter`, `@Scheduled(fixedDelayString)`, `StringRedisTemplate.convertAndSend`, `RedisMessageListenerContainer` + `MessageListenerAdapter` 등 Boot 4 관용 API를 사용합니다. Jackson 3(`tools.jackson.databind.ObjectMapper`) 사용이 기존 코드와 일치합니다.
- ✅ ADR-0004 레이어 규칙을 지킵니다. 컨트롤러는 `ui`, 포트는 `app`/`domain`, 어댑터는 `infra`에 있으며 채팅 컨트롤러는 처음부터 `ui`에 두었습니다.
- ✅ ADR-0006·0009·0015·0016이 이번 버전으로 실제 구현과 연결됐고 `docs/adr/README.md` 상태가 `Accepted`로 정리됐습니다.
- ✅ 이름 규칙: `evictSession`·`broadcastMessage`·`findRecentBefore` 등 관용 동사명을 유지했고, `AppChatPolicyConfig` pass-through 패턴도 기존 DIP 방식과 같습니다.
- ⚠️ `ChatMessageEvent`(`domain/port`)에 `ObjectStoragePort`로 조립한 `senderAvatarUrl`이 포함됩니다. 도메인 이벤트가 표현용 URL에 의존하고, 같은 값이 Valkey 페이로드와 IndexedDB 캐시에 그대로 남습니다.
- ⚠️ 0.3.0 리뷰 P1 미조치 3건이 여전히 레이어·트랜잭션 규칙과 어긋납니다 (위 P1-1).

## 권장 순서

1. **0.4.1 패치:** 0.3.0 P1 3건, 토큰 만료 후 스트림 복구, `afterCommit` 발행 예외 처리
2. **결정 사항:** 온라인 접속자 수 집계 방식, IndexedDB 캐시 유지 여부, 전송 스로틀링 기준
3. **1.0.0 검증:** 실제 Valkey 2노드 팬아웃·퇴출, ALB 유휴 타임아웃과 SSE 비버퍼링, 탭을 장시간 열어둔 채 토큰이 만료되는 시나리오
