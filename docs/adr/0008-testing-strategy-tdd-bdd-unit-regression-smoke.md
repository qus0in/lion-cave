# ADR-0008: TDD/BDD 기반 유닛·회귀(재귀)·스모크 테스트 전략

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 품질 보증, 테스트 피라미드, 개발 워크플로
- **관련 도구**: JUnit 5, AssertJ, Mockito, Spring Boot Test (`@WebMvcTest` 등)

## 배경 (Context)

`spring4aws`는 로컬 인메모리 환경과 AWS 운영 환경을 병행하는 프로젝트로, 빠른 기능 개발 속도와 회귀 결함 방지를 동시에 달성해야 합니다.
다만 실제 AWS 인프라(EC2, ALB, S3, CloudFront, Valkey)나 브라우저 기반 전체 E2E 환경을 매번 띄우는 **풀 통합 테스트 및 E2E 테스트는 환경·시간 비용 제약으로 수행하기 어렵습니다**.

따라서 제한된 리소스 안에서 가장 높은 결함 탐지 효율을 낼 수 있는 테스트 범위와 작성 원칙을 명확히 정의할 필요가 있습니다.

## 결정 (Decision)

개발 프로세스로 **TDD(Red-Green-Refactor)**와 **BDD(`Given / When / Then`, `@DisplayName` + `@Nested`)** 스타일을 적용하며, 테스트 범위를 **유닛(Unit) · 회귀/재귀(Regression) · 스모크(Smoke)** 3개 계층으로 집중합니다. (풀 통합 테스트 및 브라우저 E2E 테스트는 현 단계 범위에서 제외합니다.)

### 1. 유닛 테스트 (Unit Tests) — 핵심 비중
- **대상**: `domain` 모델/규칙(닉네임·비밀번호 검증, 아바타 파일 확장자/용량 정책, 메시지 길이 검증 등) 및 `app` 유스케이스 서비스(Mock 포트 주입).
- **원칙**: Spring 컨텍스트를 띄우지 않는 순수 JUnit 5 테스트로 밀리초 단위로 실행합니다.
- **TDD/BDD 형식**:
  - `@Nested` + `@DisplayName("상황 / 행위 / 기대 결과")` 구조와 `given / when / then` 주석(또는 `BDDMockito.given(...)`)을 표준으로 사용합니다.

### 2. 회귀(재귀) 테스트 (Regression Tests)
- **대상**: 과거에 발견된 버그, 경계 조건(Edge Case), 보안/권한 우회 케이스, QueryDSL 조건 조합 변화 시 깨지기 쉬운 쿼리·파싱 로직, 아바타 업로드 교체·삭제 시나리오.
- **원칙**:
  - 버그를 발견하면 수정 전에 **해당 버그를 재현하는 실패 테스트를 먼저 작성(Red)**한 뒤 수정(Green)하여 동일 결함이 재발하지 않도록 영구 보존합니다.
  - `@Tag("regression")`으로 분류해 PR/릴리스 전 단독 또는 전체 스위트에서 반복 실행합니다.
  - 중첩/반복 입력(예: 연속 공백, 특수문자/HTML 이스케이프, 연속 메시지 전송, 재연결 이벤트 처리 등)과 같은 경계 케이스를 명시적으로 검증합니다.

### 3. 스모크 테스트 (Smoke Tests)
- **대상**: 애플리케이션 핵심 경로가 정상 부팅되고 기본 응답을 반환하는지 빠르게 확인하는 최소 검증 세트.
  - `local` 프로파일 컨텍스트 로딩 (`Spring4awsApplicationTests`)
  - `/actuator/health` 200 OK 응답 확인
  - 주요 SSR 페이지(`/`, `/login`, `/signup`) 렌더링 및 미인증 보호 경로 리다이렉트/401 확인 (`@WebMvcTest` 또는 `MockMvc`)
  - 주요 포트 빈(`ObjectStoragePort`, `ChatEventBrokerPort`)이 `local` 프로파일에서 정상 주입되는지 확인
- **원칙**: `@Tag("smoke")`로 태깅하여 Docker 빌드 또는 배포 전후 빠른 건전성 검사(Sanity Check)에 활용합니다.

### 4. 제외 범위 및 보완 전략
- **제외**: 실제 AWS 리소스(S3, Valkey, RDS) 연동 풀 통합 테스트 및 Playwright/Selenium 기반 브라우저 E2E 테스트.
- **보완**:
  - 도메인/애플리케이션 경계는 포트 인터페이스 기반 유닛·회귀 테스트로 커버합니다.
  - 배포 직후에는 ALB `/actuator/health` 헬스체크와 핵심 사용자 시나리오(가입 → 아바타 업로드 → 채팅 송수신) 수동 체크리스트로 스모크 검증을 보완합니다.

## 고려한 대안 (Alternatives Considered)

1. **Testcontainers(MySQL + LocalStack + Valkey) 기반 풀 통합 테스트**
   - 실제 환경과 유사하지만 Docker 데몬 의존성, 긴 실행 시간, 소형 개발/CI 환경 리소스 부담이 커 현 단계에서는 제외(향후 CI 여유가 생기면 선택적으로 추가 검토).
2. **Playwright 등 E2E 테스트 자동화**
   - UI 변경 빈도가 높은 초기 개발 단계에서 유지보수 비용이 과도하여 제외.

## 결과 및 트레이드오프 (Consequences)

### 장점
- 테스트 실행 속도가 매우 빨라 TDD 사이클(Red-Green-Refactor)을 끊김 없이 유지할 수 있습니다.
- BDD 스타일 명세로 테스트 코드 자체가 도메인 요구사항 문서 역할을 합니다.
- 회귀 테스트 축적으로 리팩터링과 의존성 업그레이드 시 안정성이 높아집니다.

### 단점 / 주의사항
- 실제 AWS S3 권한(IAM), CloudFront 캐시 헤더, Valkey 네트워크 연결, 브라우저 0build 렌더링 등은 자동 테스트로 잡히지 않으므로 배포 체크리스트 및 `local` ↔ `prod` 설정 검증이 중요합니다.
- Mockito 과용으로 구현 세부에 결합된 깨지기 쉬운 테스트가 되지 않도록, 포트 경계 외 내부 협력 객체는 가급적 실제 객체(또는 Fake 인메모리 구현체)를 사용합니다.

## 참고 자료 (References)

- [ADR-0004: `ui.app.domain.infra` 4-레이어 아키텍처](./0004-layered-architecture-ui-app-domain-infra.md)
- [시스템 아키텍처 설계서](../architecture.md)
