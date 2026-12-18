# ADR-0006: 단일 공용 채팅방 실시간 통신으로 SSE + REST + Valkey Pub/Sub 도입

- **상태**: Accepted
- **작성일**: 2026-12-17
- **대상 영역**: 실시간 채팅 (단일 공용 라운지, 멀티 인스턴스 팬아웃)
- **관련 의존성**: `spring-boot-starter-webmvc`, `spring-boot-starter-data-redis`

## 배경 (Context)

본 서비스는 가입 후 누구나 바로 참여할 수 있는 **단일 전체 채팅방(공용 라운지)**을 제공합니다.
운영 환경에서는 ALB 뒤에 2대 이상의 EC2 인스턴스가 오토스케일링으로 운영되므로, **인스턴스 A에 연결된 사용자가 보낸 메시지가 인스턴스 B에 연결된 사용자에게도 실시간으로 전달**되어야 합니다.

또한 현재 `build.gradle`에는 `spring-boot-starter-webmvc`와 `spring-boot-starter-data-redis`가 포함되어 있으며, 프론트엔드는 제로 빌드(Thymeleaf + 0build) 기반이므로 클라이언트 측 실시간 통신 코드도 최대한 단순하고 표준 브라우저 API에 가까운 형태가 바람직합니다.

## 결정 (Decision)

실시간 채팅 통신 아키텍처로 **SSE(Server-Sent Events) + REST POST + Redis/Valkey Pub/Sub** 조합을 채택합니다.

1. **메시지 수신 (Server → Client)**:
   - 클라이언트는 브라우저 내장 `EventSource`로 `GET /api/chat/stream`에 연결합니다(HttpOnly JWT 쿠키 자동 전송).
   - 서버는 `SseEmitter`를 관리하며, 연결 직후 최근 메시지 히스토리(또는 별도 초기 조회 API)와 주기적 Heartbeat 이벤트를 전송합니다.
2. **메시지 전송 (Client → Server)**:
   - 클라이언트는 `POST /api/chat/messages`로 메시지를 전송합니다.
   - 서버는 DB(H2/MySQL)에 메시지를 영속화한 뒤, 채팅 이벤트 브로커 포트(`ChatEventBrokerPort`)로 이벤트를 발행합니다.
3. **멀티 인스턴스 브로드캐스트 (Pub/Sub 추상화)**:
   - `local` 프로파일: **인메모리 브로커(`InMemoryChatEventBroker`)**가 동일 JVM 내 연결된 모든 `SseEmitter`로 즉시 팬아웃합니다.
   - `prod` 프로파일: **ElastiCache for Valkey Pub/Sub**(`RedisMessageListenerContainer` + `StringRedisTemplate`) 채널(예: `chat:lounge`)에 메시지를 발행하고, 모든 EC2 인스턴스가 이를 구독해 각자 보유한 `SseEmitter` 목록으로 브로드캐스트합니다.

## 고려한 대안 (Alternatives Considered)

1. **WebSocket (STOMP) + Redis/Valkey Pub/Sub**
   - 양방향 표준이지만 `spring-boot-starter-websocket` 추가, STOMP 클라이언트 번들링/CDN 로드, WebSocket 핸드셰이크 인증 커스터마이징 등 구성 복잡도가 SSE 대비 높아 단일 공용 채팅방 요구사항에는 과도함.
2. **짧은 폴링 (Short Polling)**
   - 구현은 가장 단순하지만 메시지 지연이 발생하고 접속자 증가 시 불필요한 HTTP/DB 부하가 커져 제외.
3. **외부 관리형 실시간 서비스 (Pusher, AWS AppSync 등)**
   - 추가 외부 벤더 의존성과 비용이 발생하며, 이미 ElastiCache(Valkey)를 도입할 예정이므로 자체 Pub/Sub로 통합하는 편이 단순함.

## 결과 및 트레이드오프 (Consequences)

### 장점
- 추가 스타터나 클라이언트 라이브러리 없이 Spring MVC `SseEmitter`와 브라우저 표준 `EventSource`만으로 구현 가능합니다.
- 표준 HTTP/HTTPS 기반이므로 ALB, CloudFront, 프록시, 방화벽 환경에서 WebSocket보다 호환성이 높습니다.
- `EventSource`가 네트워크 단절 시 자동 재연결(`Last-Event-ID` 지원)을 기본 제공합니다. 단, 브라우저는 401·5xx 응답을 받으면 재연결을 포기하고 새 `EventSource`는 이 헤더를 보낼 수 없으므로, 클라이언트가 세션 상태를 확인한 뒤 `lastEventId` 쿼리로 재개 지점을 넘겨 다시 연결합니다. 공백이 한 페이지(`app.chat.max-page-size`)를 넘으면 서버는 부분 리플레이 대신 `resync` 이벤트를 보냅니다(0.4.1).
- 로컬 인메모리 브로커와 운영 Valkey Pub/Sub가 동일한 포트 인터페이스를 구현하므로 환경 전환이 깔끔합니다.

### 단점 / 주의사항
- HTTP/1.1 환경에서는 브라우저당 동일 도메인 동시 연결 수 제한(보통 6개)이 있으므로, 운영 환경은 **ALB HTTPS(HTTP/2)** 사용을 권장합니다.
- ALB의 기본 Idle Timeout(60초)으로 SSE 연결이 끊어지지 않도록 **25~30초 주기의 Heartbeat 이벤트** 전송과 적절한 ALB Idle Timeout 설정(예: 120~300초)이 필요합니다.
- SSE 응답이 끝날 때 컨테이너는 같은 요청을 `DispatcherType.ASYNC`로 다시 디스패치합니다. 인증 필터는 이 디스패치에서 실행되지 않으므로 Security 설정에서 `ASYNC` 디스패치를 허용해야 합니다(0.4.1).
- 동시 접속자가 크게 증가할 경우 Servlet 스레드 점유가 아닌 비동기 `SseEmitter` 수명 관리(완료/타임아웃/에러 시 콜백 정리)와 `open-in-view=false` 설정(DB 커넥션 고갈 방지)이 필수입니다.

## 참고 자료 (References)

- [시스템 아키텍처 설계서](../architecture.md)
- [ADR-0005: HttpOnly Cookie 기반 무상태 JWT 인증](./0005-stateless-jwt-httponly-cookie-auth.md)
- [ADR-0007: AWS 인프라 및 Docker 배포 전략](./0007-aws-infrastructure-and-docker-deployment.md)
