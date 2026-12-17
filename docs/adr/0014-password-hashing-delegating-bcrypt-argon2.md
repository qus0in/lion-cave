# ADR-0014: `DelegatingPasswordEncoder` + `bcprov-jdk18on` 기반 BCrypt ↔ Argon2id 무중단 비밀번호 해싱 전략

- **상태**: Accepted
- **작성일**: 2026-12-17
- **대상 영역**: 비밀번호 보안, CPU 리소스 적응형 해싱, 무중단 알고리즘 마이그레이션
- **관련 의존성**: `spring-security-crypto`, `org.bouncycastle:bcprov-jdk18on:1.87` (`runtimeOnly`)

## 배경 (Context)

본 서비스는 `username`/`password` 기반 인증을 사용하며([ADR-0005](./0005-stateless-jwt-httponly-cookie-auth.md)), 운영 환경은 `t4g.small` (2 vCPU, 2 GiB RAM) 2대 오토스케일링 구성입니다([ADR-0007](./0007-aws-infrastructure-and-docker-deployment.md)).

초기에는 CPU·메모리 부담이 적은 **BCrypt**를 기본으로 사용하되, 운영 트래픽 및 CPU 여유 상황에 따라 최신 메모리-하드 알고리즘인 **Argon2id**로 다운타임이나 기존 회원 비밀번호 초기화 없이 전환할 수 있어야 합니다.

또한 Spring Security Crypto의 `Argon2PasswordEncoder`는 자체 구현이 아니라 런타임에 **Bouncy Castle(`bcprov-jdk18on`)**의 `Argon2BytesGenerator`를 호출하는 구조입니다.

## 결정 (Decision)

### 1. Spring Security `DelegatingPasswordEncoder` + `bcprov-jdk18on` (`runtimeOnly`)
- `org.bouncycastle:bcprov-jdk18on`을 `runtimeOnly` 의존성으로 추가하고, 애플리케이션 코드는 Spring Security Crypto 표준 API(`DelegatingPasswordEncoder`, `BCryptPasswordEncoder`, `Argon2PasswordEncoder`)만 사용합니다.
- 모든 신규 비밀번호 해시는 `{bcrypt}$2a$...` 또는 `{argon2}$argon2id$...`처럼 알고리즘 ID 프리픽스와 함께 저장합니다.
- 레거시 무프리픽스 BCrypt 해시(`$2a$...`)도 `setDefaultPasswordEncoderForMatches(bcryptEncoder)`로 100% 하위 호환 검증합니다.

### 2. `.env` / `application.yaml` 기반 무중단 전환 및 파라미터 외부화
- `AppPasswordProperties`(`app.password.*`)로 활성 알고리즘과 비용 파라미터를 외부화합니다:
  - `APP_PASSWORD_ALGORITHM`: `bcrypt` (기본값) 또는 `argon2`
  - `APP_PASSWORD_BCRYPT_STRENGTH`: 기본 `10`
  - `APP_PASSWORD_UPGRADE_ON_LOGIN`: 기본 `true`
  - `APP_PASSWORD_ARGON2_*`: `salt-length(16)`, `hash-length(32)`, `parallelism(1)`, `memory-kib(16384)`, `iterations(2)` (`t4g.small` 2 vCPU 여유에 맞게 조정 가능)
- `APP_PASSWORD_ALGORITHM=argon2`로 변경 후 배포하면:
  - 신규 가입자는 즉시 `{argon2}`로 저장됩니다.
  - 기존 `{bcrypt}` 회원은 로그인 시 정상 검증된 뒤 `upgradeEncoding()`이 `true`를 반환하면 `@Transactional` 내 **JPA 더티 체킹**(`member.updatePasswordHash(...)`)으로 `{argon2}` 해시로 투명하게 자동 업그레이드됩니다.

### 3. DB 스키마 확장 및 개인정보 암호화 경계
- `{argon2}$argon2id$...` 문자열 길이를 여유 있게 수용하기 위해 `V1__init.sql`의 `members.password_hash`를 `VARCHAR(255)`로 확보합니다(운영 `1.0.0` 배포 이후의 컬럼 변경은 Flyway 후속 마이그레이션으로 관리).
- 현재 수집 필드(`username`, `password_hash`, `avatar_key`, 공용 채팅 메시지) 중 복호화가 필요한 민감 PII가 없으므로 애플리케이션 레벨 AES-256은 도입하지 않고 AWS 저장소 암호화(RDS/S3/Valkey KMS·TLS)를 활용합니다. 향후 이메일/전화번호/1:1 비공개 메시지 등 민감 PII가 추가될 경우 별도 ADR로 AES-256-GCM(JPA `AttributeConverter` + AWS KMS) 도입을 검토합니다.

## 고려한 대안 (Alternatives Considered)

1. **Bouncy Castle 저수준 API 직접 호출**
   - 파라미터 파싱, 상수 시간 비교, PHC 문자열 포맷 처리 및 알고리즘 전환 로직을 직접 구현해야 해 보안 결함 위험과 유지보수 비용이 커 제외.
2. **Argon2id 단독 고정 (BCrypt 제거)**
   - `t4g.small`에서 로그인 트래픽 스파이크 발생 시 CPU/메모리 압박이 생겨도 즉시 BCrypt로 완화 전환할 수 없어 `DelegatingPasswordEncoder` 병행 채택.

## 결과 및 트레이드오프 (Consequences)

### 장점
- 코드 수정이나 DB 일괄 마이그레이션 없이 환경변수(`APP_PASSWORD_ALGORITHM`)만으로 `bcrypt` ↔ `argon2` 무중단 전환 및 점진적 자동 업그레이드가 가능합니다.
- `runtimeOnly` 스코프로 Bouncy Castle에 대한 직접 소스 코드 결합을 차단했습니다.

### 단점 / 주의사항
- `bcprov-jdk18on` 추가로 `bootJar` 크기가 약 11MB 증가합니다.
- 운영에서 `argon2`로 전환하기 전에는 실제 `t4g.small` 인스턴스에서 동시 로그인 부하 시 CPU/메모리 사용률을 계측해 `memory-kib`와 `iterations`를 조정하는 것이 안전합니다.

## 참고 자료 (References)

- [ADR-0005: 간편 가입 및 HttpOnly Cookie JWT](./0005-stateless-jwt-httponly-cookie-auth.md)
- [ADR-0011: JPA 더티 체킹 원칙](./0011-problem-details-error-handling-and-jpa-dirty-checking.md)
- [Spring Security Reference - DelegatingPasswordEncoder & Argon2PasswordEncoder](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html)
