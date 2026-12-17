# ADR-0016: 쿠키 허용 여부에 따른 유동적 JWT 전송 전략 (HttpOnly Cookie 우선 + Bearer 폴백)

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 인증 전송 계층 (HttpOnly Cookie / Bearer Fallback / SSE 스트림 인증)
- **관련 ADR**: [ADR-0005](./0005-stateless-jwt-httponly-cookie-auth.md), [ADR-0006](./0006-realtime-chat-sse-and-valkey-pubsub.md), [ADR-0009](./0009-single-active-session-multi-login-restriction.md), [ADR-0015](./0015-theme-and-browser-storage-strategy.md)

## 배경 (Context)

본 서비스는 기본적으로 **`HttpOnly` + `SameSite=Lax` + (운영)`Secure` 쿠키**에 JWT Access Token을 담아 무상태 인증을 수행합니다([ADR-0005](./0005-stateless-jwt-httponly-cookie-auth.md)).

그러나 일부 브라우저 보안 정책, 사생활 보호 설정, 인앱 웹뷰 또는 사용자가 쿠키 저장을 차단한 환경에서는 `Set-Cookie`가 저장되지 않아 로그인 이후 요청이 계속 401로 실패할 수 있습니다.
반면 쿠키가 정상 허용되는 대다수 환경에서 무조건 응답 본문에 JWT를 내려주고 `localStorage`에 저장하면 XSS 토큰 탈취 표면이 불필요하게 넓어집니다.

## 결정 (Decision)

**HttpOnly 쿠키를 1순위 기본 전송 수단으로 유지**하되, 쿠키가 차단된 클라이언트 환경에 한해 **`sessionStorage` + `Authorization: Bearer` 폴백 모드**로 유동 전환할 수 있도록 설계합니다.

### 1. 전송 모드 결정 및 프로토콜
1. **클라이언트 쿠키 허용 여부 탐지 (`auth-transport.js`)**:
   - 페이지 진입 시 임시 테스트 쿠키(`sajagul_cookie_probe=1; SameSite=Lax`) 쓰기·읽기 후 즉시 삭제하여 쿠키 허용 여부를 판별합니다.
   - 쿠키 허용 → **`cookie` 모드** (기본값, 최고 보안)
   - 쿠키 차단 → **`bearer` 폴백 모드**
2. **백엔드 조건부 토큰 응답 (`AuthApiController`, `AppJwtProperties`)**:
   - 설정 토글: `app.jwt.allow-bearer-fallback: ${APP_JWT_ALLOW_BEARER_FALLBACK:true}`로 운영 정책에 따라 폴백 허용 여부를 제어할 수 있습니다.
   - 클라이언트가 쿠키 차단 상태임을 명시하는 헤더(`X-Auth-Transport: bearer`)로 `POST /api/auth/login` 또는 `/signup`을 요청하고 `allow-bearer-fallback=true`인 경우에만 응답 JSON에 `accessToken` 필드를 포함합니다(기본 `cookie` 모드에서는 응답 JSON에 토큰을 **절대 포함하지 않음**).
   - `JwtCookieAuthenticationFilter`는 이미 `Authorization: Bearer <token>` 헤더와 `ACCESS_TOKEN` 쿠키를 모두 파싱하고 동일한 `ActiveSessionPort` 단일 세션 검증([ADR-0009](./0009-single-active-session-multi-login-restriction.md))을 거칩니다.
3. **폴백 모드에서의 클라이언트 토큰 보관 및 CSRF 처리**:
   - `bearer` 폴백 모드에서 발급받은 토큰은 영속 `localStorage`가 아닌 **탭 종료 시 자동 소멸되는 `sessionStorage`**(`sajagul.auth.bearerToken`)에 보관합니다.
   - `csrf.js`(`window.appHttp.requestJson`)는 `bearer` 모드일 때 `Authorization: Bearer <token>` 헤더를 자동 첨부합니다.
   - **CSRF 정합성**: 쿠키가 차단되면 `XSRF-TOKEN` 쿠키도 저장되지 않으므로, `SecurityConfig`에서 `Authorization: Bearer ...` 헤더가 유효하게 인증된 API 요청(쿠키 기반 자동 전송이 발생하지 않아 CSRF 공격 불가)에 한해 CSRF 검증을 면제하는 `RequestMatcher`를 신중히 적용합니다(쿠키 기반 요청은 기존대로 엄격한 CSRF 유지).
4. **SSE 실시간 스트림(`GET /api/chat/stream`) 인증 폴백**:
   - `cookie` 모드: 표준 `EventSource('/api/chat/stream')` 사용(브라우저가 HttpOnly 쿠키 자동 전송).
   - `bearer` 폴백 모드: 표준 `EventSource`는 커스텀 헤더를 붙일 수 없으므로, **`fetch('/api/chat/stream', { headers: { Authorization: 'Bearer ...' } })` + `ReadableStream` SSE 파서**로 연결합니다.
   - **금지 사항**: 액세스 로그·프록시·브라우저 히스토리에 노출될 위험이 있는 **URL 쿼리 파라미터(`?token=...`) 방식은 절대 사용하지 않습니다.**
5. **SSR 페이지 이동(`/lounge`, `/profile`)의 한계 명시 및 안내**:
   - 브라우저 주소창 직접 이동(`GET /lounge`)에는 커스텀 `Authorization` 헤더를 실을 수 없으므로, 쿠키가 완전히 차단된 환경에서는 로그인 화면에 쿠키 허용 권장 안내 배너를 표시하고 API 기반 SPA/부분 갱신 또는 쿠키 허용 유도로 UX 공백을 최소화합니다.

## 고려한 대안 (Alternatives Considered)

1. **모든 환경에서 응답 JSON에 JWT를 내려주고 `localStorage`에 저장**
   - 쿠키 허용 환경에서도 불필요하게 XSS 토큰 탈취 위험을 키우므로 제외.
2. **쿠키 차단 시 `EventSource('/api/chat/stream?token=...')` 쿼리 파라미터 전달**
   - ALB·CloudWatch 액세스 로그와 브라우저 히스토리에 JWT 원문이 남는 치명적 보안 결함이 있어 제외.
3. **쿠키 필수 강제 (폴백 미지원)**
   - 구현은 가장 단순하나 쿠키 차단 환경/특수 웹뷰에서 API 기반 기능마저 동작하지 않으므로 조건부 `bearer` 폴백을 설계에 포함.

## 결과 및 트레이드오프 (Consequences)

### 장점
- 일반 브라우저(쿠키 허용)에서는 기존과 동일한 최고 수준의 `HttpOnly` 쿠키 보안을 100% 유지합니다.
- 쿠키 차단 환경에서도 `sessionStorage` + `Authorization: Bearer` + `fetch` SSE 스트림으로 API/채팅 기능을 유동적으로 유지할 수 있습니다.
- 단일 활성 세션 다중 로그인 제한(`ActiveSessionPort`)이 두 전송 모드 모두에서 동일하게 동작합니다.
- `APP_JWT_ALLOW_BEARER_FALLBACK=false` 한 줄로 보안 정책상 폴백을 즉시 차단할 수도 있습니다.

### 단점 / 주의사항
- `bearer` 폴백 모드에서는 JS가 토큰에 접근하므로, 엄격한 CSP(`script-src 'self' https://cdn.jsdelivr.net`, 인라인 스크립트 금지)와 채팅 메시지 HTML 이스케이프(XSS 원천 차단) 준수가 더욱 중요합니다.
- 쿠키 차단 환경의 SSR 직접 URL 네비게이션은 브라우저 스펙상 헤더 주입이 불가능하므로 안내 배너 및 API 기반 렌더링 전략을 함께 고려해야 합니다.

## 참고 자료 (References)

- [ADR-0005: HttpOnly Cookie 기반 무상태 JWT 인증](./0005-stateless-jwt-httponly-cookie-auth.md)
- [ADR-0009: 다중 로그인 제한(단일 활성 세션)](./0009-single-active-session-multi-login-restriction.md)
- [ADR-0015: 라이트/다크 모드 및 브라우저 저장소 전략](./0015-theme-and-browser-storage-strategy.md)
