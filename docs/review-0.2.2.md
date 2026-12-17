# `spring4aws` 0.2.2 조치 보고서

| 항목 | 내용 |
| --- | --- |
| 대상 버전 | `0.2.2` (리뷰 조치 패치) — 직전 리뷰(0.2.1 시점) 지적사항에 대한 직접 조치 결과 |
| 조치 일자 | 2026-12-17 |
| 검증 방법 | `./gradlew cleanTest test smokeTest regressionTest` → **BUILD SUCCESSFUL, 52개 테스트 실패 0** / `./gradlew bootJar` 산출물 `spring4aws-0.2.2.jar`(83MB) 생성 확인 |

> 범위 결정: `String.isBlank()`, switch expression, `List.of`/`Map.of`, `Optional.orElseThrow()`는 **Java 8 스타일 예외로 허용**됨이 확인되어 전환하지 않았습니다. 아래 조치는 DRY 통합 · Boot 관용 정리 · YAGNI 정리만 다룹니다.

---

## 1. DRY 통합

| 항목 | 조치 |
| --- | --- |
| ProblemDetail 변환 복붙 (`ProblemDetailMapper` ≡ `ProblemDetailConverter`) | `ui/advice/ProblemDetailMapper` 삭제, `infra/web/ProblemDetailConverter` 단일 변환기로 통일. `ApiExceptionHandler`, `GlobalResourceExceptionHandler`가 이를 공유합니다. (레이어 트레이드오프: 표현 변환 책임이 `infra.web`에 모이며, `ui` 핸들러가 이를 참조합니다.) |
| `isApiRequest` 복붙 | `GlobalResourceExceptionHandler`의 private 복사본 삭제, `infra/web/HttpRequestClassifier.isApiRequest` 단일 구현 사용 |
| 만료 쿠키 조립 중복 | `AuthCookieFactory`를 `ui.api`에서 `app.auth`로 이동하고 `JwtCookieAuthenticationFilter.clearAuthCookie`가 `createExpiredCookie()`를 재사용하도록 통일 (기존: 필터가 `AppCookieProperties`로 쿠키 속성 재조립) |
| 회원 DTO 중복 (`MemberProfileView` 중첩 record ≡ `MemberMeResponse`) | `app/auth/MemberProfileView` 최상위 record 하나로 통합, `ui/dto/MemberMeResponse` 삭제. `MemberApiController`가 프로필 뷰를 그대로 응답합니다. |
| 검증 규칙 이중화 (`SignupRequest @Size` vs 도메인 정책) | DTO의 `@Size` 제거. `UsernamePolicy`(정규식)·`PasswordPolicy`(바이트 상한)를 단일 기준으로 삼고, DTO는 `@NotBlank`만 유지합니다. 문자 수/바이트 수 불일치(72자 vs 72바이트) 해소 |
| 해시 공백 검증 복붙 (`Member.register`/`updatePasswordHash`) | `requireHash()` 헬퍼로 통합 |

## 2. Boot 관용 정리

| 항목 | 조치 |
| --- | --- |
| 필터 `@Component` 이중 등록 | `JwtCookieAuthenticationFilter`, `CsrfCookieEagerFilter`에서 `@Component`를 제거하고 `@Bean`으로도 노출하지 않은 채 `SecurityConfig.securityFilterChain(...)` 내부에서 직접 인스턴스화해 Security 체인에만 단일 등록합니다(Spring Boot의 `Filter` 빈 서블릿 자동 등록 방지). `RequestLoggingMdcFilter`는 Security 체인에 포함되지 않는 서블릿 필터라 `@Component` 단일 등록이 올바른 형태라 유지 |
| `SecurityConfig` fail-open (`anyRequest().permitAll()`) | default-deny로 전환: 공개 경로(`/`, `/login`, `/signup`, 정적 리소스, `/error`, `/h2-console/**`, Actuator health, `POST /api/auth/{signup,login}`)만 `permitAll`, 나머지는 `anyRequest().authenticated()`. 미인증 404 스모크 기대값은 인증 사용자(`@WithMockUser`) 기준으로 갱신 |
| `Member` 타임스탬프 3중 설정 | `@EntityListeners(AuditingEntityListener.class)` + `@CreatedDate`/`@LastModifiedDate` + 신규 `JpaAuditingConfig(@EnableJpaAuditing)`로 통일. 생성자·`@PrePersist`/`@PreUpdate`·각 수정 메서드의 수동 `updatedAt` 설정을 모두 제거 |

## 3. YAGNI 정리

| 항목 | 조치 |
| --- | --- |
| 세션 퇴출 발행 무소비자 | 소비자를 추가했습니다. 로컬: `InMemorySessionEvictionListener`(`@EventListener`). prod: `ValkeySessionEvictionListener` + `ValkeyPubSubConfig`(`RedisMessageListenerContainer`, 채널 `auth:session-evicted`)가 Pub/Sub을 구독합니다. 현재 본문은 로깅만 하며, 실제 SSE 연결 종료는 0.4.0 `SseEmitterRegistry`에서 연동합니다. 회귀 테스트 `SessionEvictionListenerTest` 추가 |
| 미사용 `spring-boot-starter-cache` | 의존성 및 `spring.cache` 설정(`application-local.yaml`/`application-prod.yaml`) 제거. 캐시는 0.3.0 아바타 캐시 무효화 도입 시점에 재추가합니다 |
| 미사용 `spring-cloud-aws-starter-s3 4.2.2` | 의존성, `gradle.properties`의 `springCloudAwsVersion`, 로컬 autoconfigure 제외 목록의 AWS 7종, prod `spring.cloud.aws` 설정을 제거. 0.3.0에서 재추가합니다 |
| 미사용 `AppAvatarProperties` | 클래스·빈 등록·`application.yaml`의 `app.avatar` 블록·관련 테스트 단언 제거. 아바타 정책은 0.3.0에서 검증 정책과 함께 도입합니다 (멀티파트 크기 설정은 유지) |
| 단순 동등 조회에 QueryDSL 과잉 | `QuerydslMemberRepository` 삭제. `SpringDataMemberJpaRepository` 파생 쿼리(`findByUsername`, `existsByUsername`)로 전환하고 `MemberRepositoryAdapter` 단일화. 회귀 테스트를 `SpringDataMemberJpaRepositoryTest`로 교체. `QuerydslConfig`와 QueryDSL 의존성은 0.4.0 커서 페이징을 위해 유지합니다 |

## 4. Argon2 기본 파라미터 보정

- 기본 `memory-kib`를 `16384` → **`19456`** (19 MiB)으로 상향해 OWASP Argon2id 권장 최소 조합(t=2, p=1, m=19MiB)에 맞춥니다. 반영 위치: `application.yaml`, `.env.example`, ADR-0014 본문.
- `t4g.small`(2 GiB) 동시 로그인 스파이크 시 메모리 압박은 ADR-0014의 `APP_PASSWORD_ARGON2_*` 외부화로 운영 중 조정 가능합니다.

## 5. 확인 후 유지 결정 (조치 없음)

| 항목 | 유지 사유 |
| --- | --- |
| `thymeleaf-extras-springsecurity6` (Security 7.2.0 조합) | 조사 결과 `springsecurity7` 아티팩트는 Maven Central에 존재하지 않으며, `springsecurity6` 3.1.x가 Boot BOM이 관리하는 현재 모듈입니다(Thymeleaf 공식 이슈로도 7.x 런타임 동작 확인됨). 스모크 테스트가 `sec:authorize`를 렌더링함을 검증하므로 유지합니다 |
| pass-through 어댑터 `AppAuthCookieConfig`, `AppUiAssetProvider` | `ui`와 필터가 `infra` 설정 타입을 직접 참조하지 않게 하는 DIP 경계이므로 유지합니다. 제거 시 레이어 규칙(ADR-0004) 위반이라 이득보다 비용이 큽니다 |
| `PasswordPolicy` 72바이트 상한 | BCrypt 기본값(`algorithm: bcrypt`)에서는 필요한 상한이며, Argon2 전환 시에도 보수적 상한으로 유지합니다 (제품 정책 결정). 알고리즘별 분기는 도입하지 않습니다 |

## 6. 검증 결과

- `./gradlew cleanTest test smokeTest regressionTest` → **BUILD SUCCESSFUL, 52개 테스트 전부 통과** (기존 50개 + 신규 파생 쿼리/구독자 테스트, QueryDSL 테스트 교체 포함)
- `./gradlew bootJar` → 실행 JAR 생성 확인
- 미검증 범위: prod 프로파일의 `RedisMessageListenerContainer` 빈은 로컬에 Valkey가 없어 런타임 기동 검증이 아닌 컴파일·단위 테스트로만 확인했습니다. 1.0.0 배포 검증 단계에서 실제 Valkey로 확인해야 합니다.

## 7. 후속 작업

- 0.3.0: `starter-cache`·S3 스타터·`AppAvatarProperties`를 아바타/캐시 기능과 함께 재도입
- 0.4.0: 세션 퇴출 구독자 본문에 SSE 연결 종료(`SseEmitterRegistry`) 연동, QueryDSL 커서 페이징 사용
- Argon2를 기본값으로 전환하는 배포 시 `APP_PASSWORD_ARGON2_*` 실측/t4g 메모리 검증
