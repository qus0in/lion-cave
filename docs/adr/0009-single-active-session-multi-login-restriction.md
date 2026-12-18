# ADR-0009: 다중 로그인 제한(단일 활성 세션) 및 SSE 즉시 만료 전략

- **상태**: Accepted
- **작성일**: 2026-12-17
- **대상 영역**: 인증·보안 (JWT 세션 제어, Valkey/인메모리 상태 관리, SSE 연결 정리)
- **관련 ADR**: [ADR-0005](./0005-stateless-jwt-httponly-cookie-auth.md), [ADR-0006](./0006-realtime-chat-sse-and-valkey-pubsub.md)

## 배경 (Context)

본 서비스는 `HttpOnly` 쿠키에 JWT Access Token을 담아 무상태(Stateless) 인증을 수행하며([ADR-0005](./0005-stateless-jwt-httponly-cookie-auth.md)), 운영 환경에서는 ALB 뒤에 2대 이상의 EC2 인스턴스가 동작하고 SSE를 통해 실시간 채팅 스트림을 유지합니다([ADR-0006](./0006-realtime-chat-sse-and-valkey-pubsub.md)).

순수 무상태 JWT만 사용할 경우 동일 계정으로 여러 브라우저/기기에서 동시에 로그인하여 채팅에 참여할 수 있습니다. 요구사항에 따라 **계정당 하나의 활성 로그인만 허용하는 다중 로그인 제한**을 구현해야 하며, 이 제약은 로컬(`local`, 인메모리)과 운영(`prod`, ElastiCache for Valkey + 멀티 EC2) 모두에서 일관되게 동작해야 합니다.

## 결정 (Decision)

계정당 **단일 활성 세션(Single Active Session)** 정책을 도입하며, 중복 로그인 시 **선행 로그인 만료 / 후행 로그인 우선(Last-Login-Wins)** 방식을 채택합니다.

### 1. 토큰 클레임 및 활성 세션 저장소 (`ActiveSessionPort`)
- 로그인 성공 시 고유한 세션 식별자 `sid`(UUID, JWT `jti` 클레임에 저장)를 생성하여 JWT에 포함합니다.
- `domain.port.ActiveSessionPort`를 통해 회원당 최신 활성 `sid` 1건만 유지합니다.
  - **`local` 프로파일**: `InMemoryActiveSessionAdapter` (`ConcurrentHashMap<Long, ActiveSession>` + 만료 시각 검증)
  - **`prod` 프로파일**: `ValkeyActiveSessionAdapter` (ElastiCache for Valkey 키 `auth:active-session:{memberId}` → `sid`, TTL = Access Token 만료 시간)
- 새로운 기기에서 로그인하면 `ActiveSessionPort.register(memberId, newSid, ttl)`로 기존 `sid`를 **원자적으로 덮어씁니다**.

### 2. 요청 시 활성 세션 검증
- 인증 필터는 JWT 서명·만료 검증 직후 `ActiveSessionPort.findActiveSessionId(memberId)`로 현재 활성 `sid`를 조회해 토큰의 `sid`와 비교합니다.
- 일치하지 않으면 만료 쿠키를 정리하고, 원인을 구분해 응답합니다(0.4.1, 사유 값은 `domain.port.SessionEndReason`):
  - **다른 `sid`가 활성(다른 기기에서 새로 로그인)**: API `401` `code: DUPLICATE_LOGIN` / SSR `/login?reason=duplicate_login`
  - **활성 세션 없음(로그아웃·TTL 만료)**: API `401` `code: UNAUTHORIZED` / SSR `/login?reason=session_expired`

### 3. 기존 기기의 열린 SSE 스트림 즉시 종료
- HTTP 요청 검증만으로는 이미 열려 있는 기존 기기의 `GET /api/chat/stream` SSE 연결이 즉시 끊어지지 않습니다.
- 따라서 새 로그인 발생 시 **이전 `sid`가 존재하면 세션 만료 이벤트(`SessionEvictedEvent(memberId, previousSid)`)를 브로커(`local`: 인메모리, `prod`: Valkey Pub/Sub `auth:session-evicted` 채널)로 발행**합니다.
- 각 EC2 인스턴스의 SSE 레지스트리는 자신이 보유한 `(memberId, previousSid)`의 `SseEmitter`에 `event: session-expired`를 전송한 뒤 즉시 `complete()` 처리합니다.
- 클라이언트는 `session-expired` 이벤트를 수신하면 자동 재연결(`EventSource.close()`)을 중단하고 로그인 페이지로 안내합니다.
- 로그아웃도 같은 채널로 `reason=LOGOUT` 이벤트를 발행해, 같은 세션으로 열어 둔 다른 탭의 스트림을 즉시 닫습니다(0.4.1). 알림 발행 실패는 로그인·로그아웃 자체를 실패시키지 않습니다.

### 4. 안전한 로그아웃 (Race Condition 방지)
- 로그아웃 시 무조건 키를 삭제하면, 이미 새 기기에서 로그인된 세션을 구 기기의 뒤늦은 로그아웃 요청이 지워버릴 수 있습니다.
- 따라서 **`clearIfMatches(memberId, currentSid)`** 연산(운영 Valkey에서는 Lua 스크립트 기반 Compare-and-Delete, 로컬에서는 `ConcurrentHashMap.remove(memberId, expected)`)으로 **자신의 `sid`와 일치할 때만** 활성 세션을 제거합니다.

## 고려한 대안 (Alternatives Considered)

1. **후행 로그인 차단 (First-Login-Wins: 이미 로그인 중이면 새 로그인 거부)**
   - 사용자가 로그아웃 없이 브라우저를 닫거나 기기를 분실/쿠키를 삭제한 경우, Access Token 만료 시간까지 본인이 재로그인할 수 없는 잠김(Lockout) 문제가 발생해 제외.
2. **DB(`members.active_session_id`)에 저장하여 매 요청 조회**
   - 모든 인증 요청마다 RDBMS 읽기 트래픽이 집중되어 DB 부하가 급증하므로, 이미 도입된 메모리/Valkey 계층을 사용하는 편이 훨씬 빠르고 확장성에 유리함.
3. **Spring Security `SessionRegistry` (HttpSession 기반 동시 세션 제어)**
   - 서버 인메모리 세션에 종속되어 ALB 다중 EC2 환경에서 별도 Spring Session 인프라가 필요하며, 기존 HttpOnly JWT 설계([ADR-0005](./0005-stateless-jwt-httponly-cookie-auth.md))와 충돌해 제외.

## 결과 및 트레이드오프 (Consequences)

### 장점
- 로컬 인메모리 환경과 운영 다중 EC2(ALB + Valkey) 환경 모두에서 동일한 포트 인터페이스로 단일 로그인 제약을 보장합니다.
- 중복 로그인 시 기존 기기의 열린 SSE 채팅 스트림까지 즉시 차단되어 중복 수신/유령 접속을 방지합니다.
- `clearIfMatches` 원자 연산으로 구 기기 로그아웃이 신규 세션을 덮어쓰는 경합 결함을 원천 차단합니다.
- 별도 로그아웃 블랙리스트 테이블을 따로 둘 필요 없이, `ActiveSessionPort`에서 `sid`를 제거하는 것만으로 즉시 로그아웃 무효화가 완성됩니다.

### 단점 / 주의사항
- 완전 무상태 JWT 대비 매 인증 요청마다 1회의 메모리 또는 Valkey 조회(`GET`)가 추가됩니다(Valkey 단일 키 조회는 서브-밀리초 수준으로 부하가 매우 낮음).
- Valkey 장애 시 Fail-Closed(인증 거부) vs Fail-Open 정책을 명확히 정해야 하며, 본 서비스는 보안 일관성을 위해 기본 Fail-Closed로 처리하고 ElastiCache 가용성을 확보합니다.
- TDD/BDD 회귀 테스트(`@Tag("regression")`)에 다음 시나리오를 필수로 포함합니다:
  - 동일 계정 재로그인 시 기존 `sid` 거부 및 신규 `sid` 통과
  - 구 기기의 뒤늦은 로그아웃이 신규 기기의 활성 세션을 삭제하지 않음
  - 중복 로그인 시 이전 `sid` 대상 `SessionEvictedEvent` 발행 검증

## 참고 자료 (References)

- [ADR-0005: HttpOnly Cookie 기반 무상태 JWT 인증](./0005-stateless-jwt-httponly-cookie-auth.md)
- [ADR-0006: SSE + Valkey Pub/Sub 실시간 채팅](./0006-realtime-chat-sse-and-valkey-pubsub.md)
- [시스템 아키텍처 설계서](../architecture.md)
