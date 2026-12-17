# ADR-0004: `ui.app.domain.infra` 4-레이어 아키텍처 및 로컬/운영 어댑터 분리

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 애플리케이션 패키지 구조, 의존성 방향, 환경별 추상화
- **루트 패키지**: `net.likelion.spring4aws`

## 배경 (Context)

`spring4aws`는 아바타 업로드와 실시간 채팅 기능을 제공하며, **로컬 환경(`local`)에서는 H2와 메모리 기반 구현체(캐시, JWT 상태/키, 객체 스토리지, 채팅 이벤트 브로커)로 독립 실행**하고, **운영 환경(`prod`)에서는 MySQL + ElastiCache(Valkey) + AWS S3(CloudFront)로 전환**할 예정입니다.

만약 웹 컨트롤러나 비즈니스 서비스가 S3 SDK, RedisTemplate, JPA 구현 세부사항에 직접 결합되면 로컬 인메모리 대용 구현체로의 교체가 어려워지고, 도메인 단위 테스트(TDD/BDD) 작성 비용이 급격히 커집니다.

## 결정 (Decision)

애플리케이션 코드를 **`ui` / `app` / `domain` / `infra`** 4개 레이어로 분리하고, 인프라 기술 의존성을 포트(인터페이스) 뒤로 격리합니다.

### 레이어 책임 및 의존성 방향

```text
ui  ──▶  app  ──▶  domain
                     ▲
infra ───────────────┘ (도메인/앱 포트 인터페이스 구현)
```

1. **`ui`** (Presentation / Delivery Layer)
   - Thymeleaf SSR 페이지 컨트롤러, REST API 컨트롤러, SSE 스트림 컨트롤러, 요청/응답 DTO, 뷰 모델, 예외 핸들러(`@ControllerAdvice`)
   - `app` 레이어의 유스케이스(서비스/파사드)만 호출하며 `infra` 구현체를 직접 참조하지 않습니다.
2. **`app`** (Application / Use Case Layer)
   - 유스케이스 오케스트레이션, 트랜잭션 경계(`@Transactional`), 인증/인가 흐름 조합, 캐시·스토리지·채팅 발행 포트 호출
   - 도메인 모델과 포트 인터페이스에 의존합니다.
3. **`domain`** (Domain Layer)
   - 핵심 엔티티(`Member`, `ChatMessage` 등), 값 객체(예: `Username`, `AvatarKey`), 도메인 규칙/검증, 도메인 예외, 리포지토리/외부 연동 포트 인터페이스(`ObjectStoragePort`, `ChatEventBrokerPort`, `TokenProviderPort` 등)
   - 인프라 구현 기술(AWS SDK, Redis, HTTP/Servlet 등)에 의존하지 않습니다.
4. **`infra`** (Infrastructure Layer)
   - JPA + OpenFeign QueryDSL 리포지토리 구현체, Flyway 마이그레이션 설정
   - Spring Security / JWT 구현체
   - 환경별 어댑터:
     - `local` 프로파일: 인메모리 객체 스토리지, 인메모리 캐시(`ConcurrentMapCache`), 인메모리 채팅 이벤트 브로커, H2 데이터소스
     - `prod` 프로파일: AWS S3 + CloudFront URL 조합 어댑터, ElastiCache(Valkey) 캐시 및 Pub/Sub 어댑터, MySQL 데이터소스

## 고려한 대안 (Alternatives Considered)

1. **전통적 3-레이어 (`controller` / `service` / `repository`)**
   - 단순하지만, `service`가 S3/Redis/JPA 세부 구현에 직접 의존하기 쉬워 `local` ↔ `prod` 전환 시 조건 분기가 서비스 코드로 침투하는 문제가 있어 제외.
2. **엄격한 Hexagonal / Clean Architecture (멀티 모듈 분리)**
   - 경계 강제력은 높으나, 단일 서비스 규모에 비해 모듈·매퍼 보일러플레이트가 과도해 현재 프로젝트에서는 단일 Gradle 모듈 내 4-레이어 패키지(`ui`, `app`, `domain`, `infra`)로 균형을 맞춤.

## 결과 및 트레이드오프 (Consequences)

### 장점
- `@Profile("local")` / `@Profile("prod")` 빈 교체만으로 비즈니스 코드 수정 없이 로컬 인메모리 실행과 AWS 운영 배포를 오갈 수 있습니다.
- `domain`과 `app` 계층을 외부 인프라 없이 순수 단위 테스트(TDD/BDD)로 빠르게 검증할 수 있습니다.
- Thymeleaf SSR 뷰와 REST/SSE 엔드포인트가 `ui`에 모여 `app` 유스케이스를 깔끔하게 공유할 수 있습니다.

### 단점 / 주의사항
- 단순 CRUD라도 포트 인터페이스와 어댑터 클래스가 추가되어 초기 파일 수가 다소 늘어납니다.
- JPA 엔티티를 `domain`에 둘지 `infra`에 분리할지는 실용적 균형이 필요하며, 본 프로젝트에서는 과도한 매핑 비용을 피하기 위해 JPA 어노테이션이 붙은 도메인 엔티티를 `domain`에 두되 QueryDSL/Spring Data JPA 구현 세부사항은 `infra`에 격리합니다.

## 참고 자료 (References)

- [시스템 아키텍처 설계서](../architecture.md)
- [ADR-0001: OpenFeign QueryDSL 도입 예정](./0001-use-openfeign-querydsl.md)
- [ADR-0008: TDD/BDD 기반 테스트 전략](./0008-testing-strategy-tdd-bdd-unit-regression-smoke.md)
