# ADR-0012: Actuator 헬스체크, SLF4J/Logback 로깅 및 `@RequiredArgsConstructor` 생성자 주입 컨벤션

- **상태**: Accepted
- **작성일**: 2026-12-17
- **대상 영역**: 관측성(헬스체크·로깅), 코드/DI 컨벤션
- **관련 의존성**: `spring-boot-starter-actuator`, `logback-classic` (Spring Boot 기본 SLF4J 구현체), `lombok`

## 배경 (Context)

`spring4aws`는 운영 환경에서 ALB + EC2 Auto Scaling Group(2대) + Docker 컨테이너로 운영되므로, 로드밸런서와 컨테이너 런타임이 애플리케이션 상태를 정확히 판별할 수 있는 헬스체크와 장애 원인 분석을 위한 일관된 로깅 체계가 필수입니다.

또한 `ui.app.domain.infra` 4-레이어 아키텍처와 TDD/BDD 단위 테스트 전략([ADR-0004](./0004-layered-architecture-ui-app-domain-infra.md), [ADR-0008](./0008-testing-strategy-tdd-bdd-unit-regression-smoke.md))을 유지하려면, 모든 스프링 빈의 의존성 주입 방식이 불변이고 테스트 친화적이어야 합니다.

## 결정 (Decision)

### 1. Spring Boot Actuator 헬스체크 정책
- 웹으로 노출하는 Actuator 엔드포인트는 최소 권한 원칙에 따라 **`health`만 노출**합니다(`management.endpoints.web.exposure.include=health`). `env`, `beans`, `mappings`, `heapdump` 등 내부 정보 엔드포인트는 노출하지 않습니다.
- 컨테이너/오케스트레이션 및 ALB 대응을 위해 프로브를 활성화합니다(`management.endpoint.health.probes.enabled=true`):
  - ALB Target Group Health Check: `GET /actuator/health` (또는 `/actuator/health/readiness`)
  - Docker `HEALTHCHECK`: `/actuator/health/liveness`
- 프로파일별 상세 노출 정책:
  - `local`: `management.endpoint.health.show-details=always` (H2 등 구성 요소 상태 즉시 확인)
  - `prod`: `management.endpoint.health.show-details=never` (외부 노출 시 DB/Valkey 세부 정보 마스킹, HTTP 200/503 상태 코드로만 정상 여부 제공)

### 2. SLF4J + Logback (`logback-spring.xml`) 로깅 정책
- 모든 로깅은 **SLF4J API + Lombok `@Slf4j`**를 통해 수행하며, `System.out.println`, `System.err`, `e.printStackTrace()` 사용을 금지합니다.
- `src/main/resources/logback-spring.xml`에서 Spring 프로파일(`<springProfile>`)별로 Appender와 로그 레벨을 분리합니다:
  - **`local`**: 개발 가독성을 위한 컬러 콘솔 패턴, `net.likelion.spring4aws` `DEBUG` 레벨.
  - **`prod`**: Docker 표준 출력(`stdout`) 단일 라인 구조화 포맷, 애플리케이션 `INFO` / 프레임워크 `WARN~INFO` 레벨. Docker 내장 **`awslogs` 로깅 드라이버**(`mode=non-blocking`, `max-buffer-size=4m`)를 사용해 별도 에이전트 메모리 부담 없이 CloudWatch Logs로 직접 전송합니다(EC2 IAM Instance Profile에 `logs:CreateLogGroup`/`CreateLogStream`/`PutLogEvents` 최소 권한 부여, Log Group 보존 기간 7~14일 설정).
- `logback-spring.xml`은 Spring Boot의 `org/springframework/boot/logging/logback/defaults.xml`을 include합니다. `prod` 패턴이 쓰는 `%wEx`(스택트레이스 한 줄 출력)가 여기서 등록되며, 빠지면 Logback 설정 오류로 애플리케이션이 기동하지 않습니다(0.4.1, `LogbackConfigurationTest`로 프로파일별 초기화 검증).
- **적절한 로그 레벨 및 기록 기준**:
  - `ERROR`: 처리되지 않은 500 예외, 외부 인프라(S3/Valkey/DB) 통신 실패 등 즉시 대응이 필요한 장애(스택 트레이스 포함).
  - `WARN`: 예상된 비즈니스/보안 이상 징후(중복 로그인 강제 만료, 잘못된 파일 시그니처 업로드 시도, 비정상 토큰 접근 등).
  - `INFO`: 핵심 라이프사이클 및 주요 비즈니스 이벤트(회원가입 완료, 로그인/로그아웃, 아바타 변경, SSE 스트림 연결/종료 등).
  - `DEBUG`: 개발/트러블슈팅용 상세 흐름(로컬 한정).
- **민감 정보 마스킹 원칙**: 비밀번호(`password`), JWT 원문(`ACCESS_TOKEN`), 서명 시크릿, DB 비밀번호 등 민감 데이터는 어떤 로그 레벨에서도 절대 기록하지 않습니다.
- 선택적으로 HTTP 요청 필터에서 **MDC(`requestId`)**를 부여해 동일 요청의 로그를 쉽게 추적할 수 있게 합니다.

### 3. 의존성 주입(DI): `@RequiredArgsConstructor` + `private final`
- 모든 Spring 빈(`ui`, `app`, `infra`의 컨트롤러, 유스케이스, 어댑터, 설정, 필터, 핸들러)은 **Lombok `@RequiredArgsConstructor` + `private final` 필드 기반 생성자 주입**을 표준으로 사용합니다.
- 필드 주입(`@Autowired` on field) 및 Setter 주입을 금지합니다.
- `@Qualifier`나 특수 바인딩이 필요한 예외적인 경우에만 명시적 생성자를 작성합니다.

## 고려한 대안 (Alternatives Considered)

1. **커스텀 `/health` 컨트롤러 직접 구현**
   - DB, Valkey, 디스크 상태 등 `HealthIndicator` 생태계와 Liveness/Readiness 프로브 표준을 직접 재구현해야 하므로 Actuator 사용이 압도적으로 유리.
2. **운영 환경 파일 롤링(`RollingFileAppender`) 또는 별도 CloudWatch Agent 필수 설치**
   - Docker 컨테이너 및 Auto Scaling EC2 환경에서는 로컬 파일 로그가 유실되므로 `stdout` 기반 콘솔 출력이 표준이며, `t4g.small`(2 GiB RAM) 메모리 절약을 위해 별도 에이전트 대신 Docker 내장 `awslogs` 드라이버를 기본 채택합니다(OS/부팅 로그 수집이 별도로 필요할 때만 CloudWatch Agent 추가 검토).
3. **명시적 생성자 수동 작성 또는 `@Autowired` 필드 주입**
   - 필드 주입은 불변성 보장 불가 및 순수 단위 테스트(TDD) 방해로 배제. 수동 생성자는 보일러플레이트가 크므로 `@RequiredArgsConstructor`로 간결함과 불변성을 동시에 확보.

## 결과 및 트레이드오프 (Consequences)

### 장점
- ALB와 Docker가 표준 Actuator 헬스체크로 무중단 배포 및 자동 복구(ASG)를 안정적으로 수행할 수 있습니다.
- 프로파일별 `logback-spring.xml` 분리로 로컬 디버깅 편의성과 운영 로그 수집 효율·보안을 모두 만족합니다.
- `@RequiredArgsConstructor` + `private final` 표준으로 순환 의존성을 기동 시 즉시 발견하고, `new UseCase(mockPort...)` 형태의 빠른 순수 단위 테스트 작성이 쉬워집니다.

### 단점 / 주의사항
- `prod`에서 Actuator가 DB/Valkey HealthIndicator를 함께 체크하므로, Valkey 일시 장애 시 인스턴스 전체가 `DOWN`으로 판단되어 ALB에서 제외될 수 있습니다. 운영 구성 시 readiness/liveness 경계와 `management.health.redis.enabled` 정책을 의도에 맞게 검토해야 합니다.
- `@RequiredArgsConstructor` 사용 시 생성자 파라미터가 과도하게 많아진다면(예: 5~6개 이상) 해당 클래스의 책임이 비대해진 신호로 보고 리팩터링을 검토합니다.

## 참고 자료 (References)

- [시스템 아키텍처 설계서](../architecture.md)
- [AWS 배포 및 운영 가이드](../deployment-aws.md)
- [ADR-0008: TDD/BDD 테스트 전략](./0008-testing-strategy-tdd-bdd-unit-regression-smoke.md)
