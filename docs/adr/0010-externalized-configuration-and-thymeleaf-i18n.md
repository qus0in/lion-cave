# ADR-0010: 외부 설정(`application.yaml`·프로파일·`.env`·`@ConfigurationProperties`) 및 Thymeleaf 메시지 외부화

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 애플리케이션 설정 관리, 환경변수 바인딩, UI 문구 외부화(유사 i18n)

## 배경 (Context)

`spring4aws`는 로컬(`local`)과 AWS Docker 운영(`prod`) 환경을 오가며 동작하고, 아바타 업로드 제한·JWT 만료·쿠키 속성·채팅 정책(메시지 최대 길이, 페이지 크기, SSE Heartbeat 주기) 등 변경 가능성이 높은 설정값이 다수 존재합니다.

이 값들을 Java 코드나 HTML 템플릿에 매직 넘버·문자열로 하드코딩하면 환경 전환, 정책 변경, 다국어 확장, 그리고 단위 테스트 시 변경 비용과 휴먼 에러가 커집니다.

## 결정 (Decision)

### 1. 계층적 설정 파일 및 `@ConfigurationProperties` 바인딩 (하드코딩 배제)
- 기존 단일 `application.properties` 대신 계층 구조 가독성이 높은 **YAML 설정 체계**로 전환합니다.
  - `application.yaml`: 전 환경 공통 기본값 및 환경변수 플레이스홀더(`${...}`)
  - `application-local.yaml`: H2, 인메모리 캐시·스토리지·브로커, 개발용 쿠키(`secure=false`) 등 로컬 전용 설정
  - `application-prod.yaml`: MySQL, ElastiCache(Valkey), S3/CloudFront, 운영 보안 설정(`secure=true`, 에러 상세 비노출 등)
- 민감 정보 및 인프라 엔드포인트(DB, Valkey, S3, CloudFront, JWT 시크릿 등)는 **`.env`(로컬/EC2 Docker) 또는 클라우드 환경변수**로 주입하며, 코드/YAML에 평문 시크릿을 하드코딩하지 않습니다.
- 도메인/애플리케이션 정책 설정값은 `@Value` 남발 대신 **`@ConfigurationProperties` + `@Validated`** 레코드/클래스로 타입 안전하게 바인딩합니다.
  - 예: `AppJwtProperties`, `AppCookieProperties`, `AppStorageProperties`, `AppAvatarProperties`(최대 용량, 허용 MIME/확장자), `AppChatProperties`(메시지 최대 길이, 기본 페이지 크기, SSE 타임아웃/Heartbeat 주기)

### 2. Thymeleaf 메시지 외부화 (유사 i18n)
- UI 화면에 노출되는 모든 고정 문구(내비게이션, 버튼, 폼 라벨, 플레이스홀더, 유효성 검증 안내, 에러 페이지 문구, 토스트 알림)를 HTML/JS에 직접 쓰지 않고 Spring `MessageSource` 리소스 번들로 분리합니다.
  - `src/main/resources/messages.properties` (기본 한국어)
  - `src/main/resources/messages_ko.properties` (명시적 한국어, 추후 `messages_en.properties` 추가만으로 다국어 확장 가능)
- Thymeleaf 템플릿에서는 `th:text="#{...}"`, `th:placeholder="#{...}"`, `th:title="#{...}"` 표현식을 기본으로 사용합니다.
- 클라이언트 JavaScript(`chat-stream.js`, `avatar-uploader.js`)에서 사용하는 동적 알림 문구도 JS 파일에 하드코딩하지 않고, Thymeleaf가 렌더링하는 루트 요소의 `data-msg-*` 속성에 `#{...}` 값을 바인딩해 전달합니다.
- Bean Validation(`@NotBlank`, `@Size` 등)과 도메인 예외 메시지 역시 메시지 키(예: `error.auth.duplicate-username`)로 관리해 `MessageSource`를 통해 해석합니다.

## 고려한 대안 (Alternatives Considered)

1. **`application.properties` 단일 파일 + `@Value` 산재**
   - 프로파일 분리가 어렵고 오타·타입 불일치를 부팅 시 검증하기 어려워 제외.
2. **HTML 템플릿 및 JS에 한국어 문구 직접 작성**
   - 초기 작성은 빠르지만 동일 문구(예: 오류 안내, 버튼명) 수정 시 여러 템플릿을 전수 탐색해야 하고 향후 다국어 대응이 어려워 제외.
3. **DB 기반 동적 다국어/설정 테이블**
   - 현재 프로젝트 규모 대비 과도한 복잡도이며 배포 단위 버전 관리 이점이 줄어 리소스 번들 + 환경변수 조합을 채택.

## 결과 및 트레이드오프 (Consequences)

### 장점
- 로컬·도커·AWS 환경 간 설정 차이가 명확히 분리되고, 애플리케이션 기동 시 `@ConfigurationProperties` 검증(`@Validated`)으로 누락된 환경변수를 즉시 탐지(Fail-Fast)할 수 있습니다.
- 코드 및 템플릿 내 매직 넘버·하드코딩 문구가 제거되어 유지보수성과 테스트 용이성(Properties 객체 직접 생성 주입)이 높아집니다.
- `messages_en.properties`만 추가하면 코드 변경 없이 즉시 다국어(i18n)로 확장할 수 있습니다.

### 단점 / 주의사항
- 메시지 키 네이밍 컨벤션(예: `ui.nav.*`, `ui.lounge.*`, `ui.profile.*`, `validation.*`, `error.*`)을 일관되게 유지하지 않으면 키가 난립할 수 있으므로 접두사 규칙을 준수합니다.
- `spring.messages.encoding=UTF-8` 및 `spring.messages.fallback-to-system-locale=false`를 명시해 운영 OS 로캘과 무관하게 일관된 기본 언어가 출력되도록 설정합니다.

## 참고 자료 (References)

- [시스템 아키텍처 설계서](../architecture.md)
- [UI · 디자인 시스템 가이드](../design-system.md)
- [AWS 배포 및 `.env` 가이드](../deployment-aws.md)
