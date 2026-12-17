# ADR-0011: `ProblemDetail` 기반 예외 처리, 커스텀 에러 페이지 및 JPA 더티 체킹 원칙

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 예외 처리(API / SSR / Security), 에러 페이지 UX, JPA 영속성 및 트랜잭션 정책

## 배경 (Context)

`spring4aws`는 Thymeleaf SSR 페이지(`/login`, `/lounge`, `/profile`)와 REST/SSE API(`/api/**`)를 함께 제공하므로, 예외 발생 시 클라이언트가 기대하는 응답 형식(HTML 에러 화면 vs 구조화된 JSON 오류 응답)이 다릅니다.

또한 Spring Boot 기본 Whitelabel Error Page가 노출되면 디자인 일관성(0build + `WindowsKorean` + 무채색/시맨틱 컬러)이 깨지고, 운영 환경에서 내부 정보가 노출될 위험이 있습니다.
데이터 접근 계층에서도 JPA 영속성 컨텍스트의 특성을 무시하고 무분별한 `save()` 호출이나 OSIV(`open-in-view=true`)에 의존하면 의도치 않은 쿼리 실행과 커넥션 점유 문제가 발생할 수 있습니다.

## 결정 (Decision)

### 1. RFC 9457 `ProblemDetail` 및 계층별·경로별 예외 핸들러
- `spring.mvc.problemdetails.enabled=true`를 활성화하고, 모든 REST API 오류 응답을 표준 **`application/problem+json` (`ProblemDetail`)** 형식으로 통일합니다.
  - 기본 필드(`type`, `title`, `status`, `detail`, `instance`)에 더해 `code`(애플리케이션 에러 코드), `timestamp`, (검증 실패 시) `fieldErrors` 확장 프로퍼티를 일관되게 제공합니다.
  - `detail` 문구는 `MessageSource`를 통해 메시지 키로부터 해석합니다([ADR-0010](./0010-externalized-configuration-and-thymeleaf-i18n.md)).
- 예외 핸들러를 역할별로 명확히 분리합니다:
  1. **`ApiExceptionHandler` (`@RestControllerAdvice(basePackages = "...ui.api")`)**:
     - 도메인 예외(`BusinessException` 계열: 중복 유저명, 잘못된 아바타 파일, 리소스 미존재 등)
     - 요청 검증 예외(`MethodArgumentNotValidException`, `ConstraintViolationException`, `MethodArgumentTypeMismatchException`)
     - 파일 업로드 예외(`MaxUploadSizeExceededException`)
     - 예기치 못한 서버 오류(`Exception` → 500, 운영 환경에서는 내부 메시지 마스킹)
  2. **`WebExceptionHandler` (`@ControllerAdvice(basePackages = "...ui.web")`)**:
     - SSR 페이지 요청 중 발생한 도메인/비즈니스 예외를 적절한 에러 뷰 렌더링 또는 리다이렉트(Flash 메시지 키 전달)로 처리합니다.
  3. **Spring Security 예외 핸들러 (`AuthenticationEntryPoint`, `AccessDeniedHandler`)**:
     - 요청 경로가 `/api/**`이거나 `Accept: application/json`인 경우 `ProblemDetail` JSON(401/403)을 직접 기록합니다.
     - 일반 SSR 브라우저 요청인 경우 401은 `/login` 리다이렉트(중복 로그인 만료 시 `?reason=duplicate_login`), 403은 커스텀 403 에러 페이지로 포워딩합니다.

### 2. Whitelabel Error Page 대체 커스텀 에러 페이지
- `server.error.whitelabel.enabled=false`로 기본 Whitelabel 페이지를 비활성화합니다.
- 운영 환경에서는 `server.error.include-stacktrace=never`, `server.error.include-message=never`, `server.error.include-binding-errors=never`로 내부 구현 노출을 차단합니다.
- `src/main/resources/templates/error/` 하위에 프로젝트 디자인 시스템(Thymeleaf `layouts/base.html` + 0build + `WindowsKorean` + Coolors 시맨틱 컬러 + `messages.properties`)을 적용한 커스텀 에러 페이지를 제공합니다.
  - `403.html` (접근 권한 없음)
  - `404.html` (페이지를 찾을 수 없음)
  - `500.html` (서버 내부 오류)
  - `error.html` (기타 상태 코드 공통 폴백)

### 3. JPA 더티 체킹(Dirty Checking) 및 트랜잭션 경계 원칙
- **더티 체킹 기반 상태 변경**:
  - 영속 상태 엔티티의 변경(예: `member.updateAvatar(newAvatarKey)`, `member.clearAvatar()`)은 `@Transactional` 경계 내에서 의도가 드러나는 도메인 메서드로 상태를 변경하고, JPA 영속성 컨텍스트의 **Dirty Checking**으로 `UPDATE`가 반영되도록 합니다(불필요한 `save()` 재호출 지양, `setter` 남발 금지).
  - 신규 엔티티 생성 시에만 명시적으로 `save()`를 호출합니다.
- **읽기 전용 트랜잭션 및 OSIV 비활성화**:
  - 조회 전용 유스케이스(프로필 조회, 커서 기반 채팅 내역 조회 등)에는 `@Transactional(readOnly = true)`를 기본 적용해 스냅샷 생성·더티 체킹 오버헤드를 제거합니다.
  - `spring.jpa.open-in-view=false`를 강제하여 SSE 장기 연결 및 Thymeleaf 뷰 렌더링 중 DB 커넥션이 점유되지 않도록 합니다([ADR-0006](./0006-realtime-chat-sse-and-valkey-pubsub.md)과 정합).

## 고려한 대안 (Alternatives Considered)

1. **커스텀 JSON 에러 래퍼(`ApiErrorResponse`) 자체 정의**
   - Spring Boot 4 / Spring Framework 7에 표준 `ProblemDetail`(RFC 9457)이 내장되어 있어 별도 비표준 스키마를 만들 이유가 적음.
2. **Whitelabel Error Page 유지**
   - 사용자 경험이 단절되고 프레임워크 정보가 노출되어 제외.
3. **변경 시마다 `repository.save()` 명시적 호출 + OSIV 기본값(`true`) 유지**
   - SSE 연결을 사용하는 서비스에서 `open-in-view=true`는 HikariCP 커넥션 풀 고갈의 직접적 원인이 되므로 반드시 비활성화하고 `app` 계층 트랜잭션과 더티 체킹을 일관되게 사용.

## 결과 및 트레이드오프 (Consequences)

### 장점
- API 클라이언트는 모든 오류를 표준 `ProblemDetail` 포맷으로 일관되게 파싱해 토스트/폼 오류로 표시할 수 있습니다.
- SSR 사용자는 404/403/500 상황에서도 깨지지 않는 일관된 디자인의 에러 페이지와 홈/라운지 복귀 동선을 제공받습니다.
- 더티 체킹 + `@Transactional(readOnly = true)` + `open-in-view=false` 조합으로 도메인 캡슐화와 DB 커넥션 안정성을 동시에 확보합니다.

### 단점 / 주의사항
- `open-in-view=false` 적용 시 `ui`(Thymeleaf) 레이어에서 지연 로딩(`LAZY`) 연관 엔티티에 접근하면 `LazyInitializationException`이 발생하므로, `app` 레이어에서 DTO/ViewModel로 변환하거나 QueryDSL 프로젝션/페치 조인으로 필요한 데이터를 모두 로딩해 반환해야 합니다.
- `@RestControllerAdvice`와 `@ControllerAdvice`의 적용 패키지/우선순위(`@Order`)를 명확히 분리해 API와 SSR 핸들러가 충돌하지 않도록 테스트(스모크/회귀)로 검증합니다.

## 참고 자료 (References)

- [RFC 9457 - Problem Details for HTTP APIs](https://www.rfc-editor.org/rfc/rfc9457)
- [ADR-0006: SSE + Valkey Pub/Sub 실시간 채팅](./0006-realtime-chat-sse-and-valkey-pubsub.md)
- [ADR-0010: 외부 설정 및 Thymeleaf 메시지 외부화](./0010-externalized-configuration-and-thymeleaf-i18n.md)
- [시스템 아키텍처 설계서](../architecture.md)
