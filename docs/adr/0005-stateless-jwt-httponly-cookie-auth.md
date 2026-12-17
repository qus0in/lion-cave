# ADR-0005: 간편 가입(`username`/`password`) 및 HttpOnly Cookie 기반 무상태 JWT 인증

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 인증·인가 (Spring Security, OAuth2 Resource Server, Thymeleaf SSR)
- **관련 의존성**: `spring-boot-starter-security`, `spring-boot-starter-security-oauth2-resource-server`, `thymeleaf-extras-springsecurity6`

## 배경 (Context)

본 서비스는 별도의 외부 인증(이메일 인증, SMS, 소셜 OAuth 로그인 등) 없이 **`username`과 `password`만으로 빠르게 가입하고 로그인**해 아바타를 설정하고 채팅에 참여할 수 있어야 합니다.

동시에 다음 조건을 만족해야 합니다.
1. **Thymeleaf SSR 페이지 이동**(GET `/`, `/profile`, `/chat`)과 **클라이언트 API/SSE 요청**(POST `/api/chat/messages`, GET `/api/chat/stream`) 모두 동일한 인증 상태로 동작해야 합니다.
2. 운영 환경에서는 **ALB 뒤에 2대 이상의 EC2 인스턴스**가 동작하므로, 서버 메모리에 세션을 묶지 않는 **무상태(Stateless)** 인증이 유리합니다.
3. 로컬 환경에서는 외부 인프라 없이 메모리에서 JWT 서명·검증(및 필요 시 로그아웃 무효화 상태)을 처리할 수 있어야 합니다.

## 결정 (Decision)

1. **가입/로그인 정책**:
   - `username`(유니크)과 `password`(BCrypt 등 단방향 해시 저장)만으로 즉시 계정을 생성하고 로그인할 수 있습니다.
   - 별도 이메일/휴대폰 본인 확인 절차는 두지 않습니다.
2. **토큰 발급 및 전달 (HttpOnly Cookie + Stateless JWT)**:
   - 로그인 성공 시 JWT Access Token을 발급하여 **`HttpOnly`, `SameSite=Lax`, (운영 HTTPS 환경) `Secure`** 속성의 쿠키(예: `ACCESS_TOKEN`)에 담아 응답합니다.
   - Spring Security는 `SessionCreationPolicy.STATELESS`로 동작하며, 커스텀 `BearerTokenResolver`(또는 JWT 인증 필터)를 통해 `Authorization: Bearer ...` 헤더뿐 아니라 `ACCESS_TOKEN` 쿠키에서도 JWT를 추출하여 검증합니다.
   - 이를 통해 Thymeleaf 페이지 요청, `fetch` API 요청, `EventSource`(SSE) 연결이 추가 헤더 조작 없이 자동으로 인증됩니다.
3. **로컬/운영 JWT 키 및 활성 세션 관리(다중 로그인 제한)**:
   - `local`: 애플리케이션 설정/메모리 기반 대칭키(HMAC-SHA256) 또는 런타임 생성 키를 사용하며, 계정당 단일 활성 세션(`sid`/`jti`) 추적도 인메모리 저장소로 대용합니다.
   - `prod`: `.env`로 주입된 강력한 시크릿 키(또는 RSA 키 쌍)를 모든 EC2 인스턴스가 공유하고, 계정당 단일 활성 세션(`auth:active-session:{memberId}`)을 ElastiCache(Valkey)에 TTL 기반으로 저장해 다중 로그인을 제한합니다(상세 내용은 [ADR-0009](./0009-single-active-session-multi-login-restriction.md) 참고).

## 고려한 대안 (Alternatives Considered)

1. **`localStorage`에 JWT 저장 + `Authorization: Bearer` 헤더 전송**
   - XSS 공격에 토큰이 노출되기 쉽고, 브라우저 기본 페이지 이동(Thymeleaf SSR) 및 표준 `EventSource`(SSE) 요청에 커스텀 `Authorization` 헤더를 실을 수 없어 제외.
2. **Spring Session + Redis 세션 쿠키**
   - SSR 친화적이지만, 이미 프로젝트에 `spring-boot-starter-security-oauth2-resource-server`와 JWT 기반 무상태 설계가 포함되어 있으며, 매 요청마다 Redis 조회를 줄일 수 있는 JWT 방식을 채택.
3. **API는 Bearer JWT + SSR은 별도 세션 병행**
   - 인증 경로가 이원화되어 로그아웃 동기화, 권한 처리, 테스트 복잡도가 높아져 제외.

## 결과 및 트레이드오프 (Consequences)

### 장점
- 브라우저 페이지 네비게이션(Thymeleaf), REST API, SSE 스트림이 모두 단일 JWT 쿠키로 일관되게 인증됩니다.
- `HttpOnly` 쿠키 사용으로 JavaScript에서의 토큰 탈취(XSS) 위험을 낮춥니다.
- 무상태 인증이므로 ALB 뒤에 EC2 인스턴스가 증설·교체되어도 Sticky Session 없이 인증이 유지됩니다.
- `EventSource` API가 동일 오리진 쿠키를 자동 전송하므로 SSE 인증 구현이 매우 단순해집니다.

### 단점 / 주의사항
- 쿠키 기반 인증이므로 **CSRF 방어**가 필수입니다: `SameSite=Lax` 설정과 함께 상태 변경 요청(POST/PUT/DELETE)에 대해 Spring Security CSRF 토큰(Thymeleaf form hidden input 및 `fetch` 헤더)을 적용합니다.
- JWT는 발급 후 즉시 폐기가 어려우므로 Access Token 만료 시간을 적절히 제한하고, 로그아웃 시 쿠키 즉시 삭제(`Max-Age=0`)와 필요 시 Valkey(로컬은 메모리) 블랙리스트를 병행합니다.
- 로컬 HTTP 개발 환경에서는 `Secure=false`, 운영 HTTPS(ALB) 환경에서는 `Secure=true`로 프로파일별 쿠키 속성을 분리해야 합니다.

## 참고 자료 (References)

- [시스템 아키텍처 설계서](../architecture.md)
- [ADR-0006: SSE + Valkey Pub/Sub 실시간 채팅](./0006-realtime-chat-sse-and-valkey-pubsub.md)
