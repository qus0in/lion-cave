# `spring4aws` 0.3.0 리뷰

| 항목 | 내용 |
| --- | --- |
| 대상 버전 | `0.3.0` — 아바타 업로드 · 로컬/S3+CloudFront 스토리지 · 라이트/다크 테마 · 유동 JWT |
| 리뷰 일자 | 2026-12-17 |
| 검증 방법 | 전 소스 점검 + `./gradlew clean test smokeTest regressionTest` → **BUILD SUCCESSFUL, 64개 테스트 실패 0** |

**총평:** 0.3.0 범위(아바타 검증·스토리지·캐시·테마·유동 JWT)는 구현됐고 테스트도 통과합니다. 다만 **트랜잭션 커밋 순서 관련 결함 1건**, **레이어·설정 불일치 1건**, **캐시 무효화 경합 1건**을 우선 조치해야 합니다. 런타임 치명 결함은 없습니다.

---

## 잘된 점

- **아바타 검증:** 클라이언트 MIME + 확장자 + 매직 바이트 시그니처를 모두 대조하고, 객체 키는 서버에서 UUID로 생성합니다(`domain/member/AvatarPolicy.java`). 확장자 위장(MIME 불일치)을 차단하는 구조가 견고합니다.
- **스토리지 추상화:** `ObjectStoragePort` 아래 `local` 인메모리 / `prod` S3+CloudFront 어댑터 분리, S3 업로드 시 immutable `Cache-Control` 부여(`infra/storage/S3CloudFrontStorageAdapter.java`).
- **캐시 재도입이 실제로 쓰입니다:** `MemberProfileUseCase`의 `@Cacheable`/`@CacheEvict` + 프로필 조회 캐시, 더티 체킹(`member.updateAvatar`)의 트랜잭션 내 반영.
- **유동 JWT:** `SecurityConfig.isBearerFallbackRequest` 매처가 CSRF 우회를 `allowBearerFallback + /api/** + Bearer 헤더`(로그인/가입은 `X-Auth-Transport: bearer`)로 좁혀scoped 하게 구현했고, 클라이언트는 쿠키 불가 시에만 `sessionStorage`에 토큰을 저장합니다(`static/js/csrf.js`). 로그아웃 시 `clearSessionCaches()`로 세션 저장소까지 정리합니다(`navbar-actions.js`).
- **테마:** `theme-init.js`를 `<head>`에 배치해 FOUC를 방지하고, `tokens.css`의 `[data-theme="dark"]` 토큰과 연동했습니다. 저장소 접근 실패 시 메모리 폴백(`client-storage.js`)도 갖췄습니다.
- **뷰 계약 일관성:** `MemberProfileView.avatarUrl` 필드명과 JS(`avatar-uploader.js`의 `result.data.avatarUrl`)가 일치합니다.

---

## 🔴 P1 — 우선 조치

### 1. 아바타 교체/초기화의 객체 삭제가 커밋 전에 실행됨

`app/member/MemberProfileUseCase.java`의 `uploadAvatar`/`resetAvatar`는 트랜잭션 안에서 이전 아바타 객체를 삭제한 뒤 반환합니다. 실제 커밋(flush)은 메서드 반환 이후 발생하므로, **커밋 실패 시 DB는 이전 키를 그대로 참조하는데 객체는 이미 삭제된 상태**가 됩니다. 반대로 신규 객체 업로드에 대한 보상 삭제는 `updateAvatar` 호출 중 예외만 잡으며, 커밋 실패 시 신규 객체가 고아(S3 잔재)로 남습니다.

→ 이전 객체 삭제는 `TransactionSynchronization.afterCommit`에, 신규 객체 보상 삭제는 롤백 시점에 등록하는 방식으로 순서를 바로잡아야 합니다.

### 2. `LocalStorageController`의 레이어 위반 + 서빙 경로 설정 불일치

- `@RestController`가 `infra/storage` 패키지에 있어 ADR-0004의 레이어 규칙(프레젠테이션은 `ui`)을 위반합니다.
- 매핑 경로 `/local-storage/{*key}`가 하드코딩인데, 어댑터의 공개 URL은 `AppStorageProperties.localServePath` 설정으로 조립됩니다. 설정값을 바꾸면 생성 URL과 실제 매핑이 어긋나 404가 됩니다.

→ 컨트롤러를 `ui` 계층으로 옮기고, 경로를 단일 설정(또는 상수)에서 도출해야 합니다.

### 3. 캐시 무효화가 커밋 전에 일어날 수 있는 경합

`CacheConfig`가 plain `@EnableCaching`이라 트랜잭션 인식이 없습니다. `@CacheEvict`는 메서드 반환 직후(커밋 전) 무효화하므로, 그 사이 동시 조회가 구 프로필을 다시 캐시에 채울 수 있습니다.

→ `TransactionAwareCacheManagerProxy`를 쓰거나 커밋 후 무효화로 바꿔야 합니다.

---

## 🟠 P2 — 개선 권장

- **`allow-bearer-fallback` 기본값이 `true`** (`application.yaml:51`)라 prod 프로파일도 상속합니다. `sessionStorage` Bearer 토큰 노출을 기본 허용하는 셈이므로, ADR-0016의 결정이라도 prod 기본값은 별도 재검토 지점입니다.
- **Bearer 모드에서도 쿠키를 항상 발급**합니다(`AuthApiController.buildAuthResponse`). 쿠키 차단 환경에서는 어차피 버려지므로 실해는 없지만, 최소 노출 원칙상 bearer 모드에서는 쿠키 헤더를 생략하는 편이 낫습니다.
- **캐시된 프로필의 `avatarUrl`**은 캐시 시점의 공개 URL이 그대로 들어갑니다. 스토리지 베이스 URL이 바뀌면 TTL(10분) 동안 구 URL이 유지됩니다. 실무상 무해하나 인지할 지점입니다.
- **테마 판정 로직 중복**: 해소 판정(`resolveEffectiveTheme`/`resolveEffective`)과 저장 키 해석이 `theme-init.js`(원본 `localStorage` 직접 접근), `theme-toggle.js`, `client-storage.js`(프리픽스 래퍼)에 분산돼 있습니다. `<head>` 스크립트의 독립성은 정당화되나, 키 규칙 변경 시 3곳을 함께 고쳐야 합니다.
- **IndexedDB 선행 구현**: `client-storage.js`의 `chat_messages` 스토어와 `openDb`는 0.4.0 채팅 캐시용으로 0.3.0에 미리 들어갔습니다(로그아웃 정리 경로에서는 실제로 사용됩니다). 계획된 선행이라 결함은 아니나, 0.4.0에서 스키마를 확정할 때 재검토가 필요합니다.
- **아바타 차원(픽셀 폭탄) 검증 없음**: 시그니처가 올바른 작은 파일이 비정상 차원을 선언할 수 있습니다. 서버는 원본 바이트만 보관·서빙하므로 영향은 클라이언트 디코딩에 국한됩니다.
- **`ValidatedAvatar`의 `byte[]` 별칭**: record 액세서가 내부 배열 참조를 그대로 노출합니다. 인메모리 어댑터가 복사본을 저장해 실해는 없으나, 불변식 측면에서는 방어 복사가 낫습니다.
- **`UiViewModelInterceptor`의 패턴 매칭 `instanceof`** 등 허용 목록(isBlank·switch·`List/Map.of`·`orElseThrow`) 외의 후기 문법이 섞여 있습니다. 허용 범위 확인이 필요합니다.
- **테스트 공백**: S3 어댑터는 목(mock) 단위 테스트만 있고 실제 S3 연동 검증이 없습니다. 테마·IndexedDB 등 브라우저 JS는 스모크의 문자열 포함 확인 수준입니다.

---

## Spring Boot 4.2 / 스타일 준수 점검

- ✅ `starter-cache`, `spring-cloud-aws-starter-s3:4.2.2` 재도입이 실제 기능과 함께 이뤄졌습니다 (0.2.2에서 제거했던 선행 선언이 0.3.0에 맞춰 복귀).
- ✅ `@Cacheable`/`@CacheEvict`, `S3Template`, MVC 경로 패턴 `{*key}`, `CacheControl.immutable()` 등 Boot 4 관용 API를 사용합니다.
- ✅ 0.2.2 조치(default-deny, 필터 `@Bean` 등록, 파생 쿼리, Auditing)는 0.3.0에서도 유지되고 있습니다. `AuthUseCase.getProfile` 중복 메서드는 제거됐습니다.
- ✅ 이름 규칙: `avatarUrl`처럼 서버가 해석한 공개 URL을 필드명에 반영한 점, `validateAndBuildKey`·`resolvePublicUrl` 등 관용 동사명을 유지했습니다. pass-through 어댑터(`AppAvatarPolicyConfig`, `AppAuthTransportPolicy`)는 기존 DIP 패턴을 일관되게 따릅니다.
- ⚠️ `LocalStorageController`만 `infra`에 위치한 `@RestController`로 레이어 규칙과 어긋납니다 (위 P1-2).

## 권장 순서

1. **0.3.0 패치:** 객체 삭제/보상을 커밋 콜백으로 이동, `LocalStorageController`의 `ui` 이전 + 경로 단일화, 트랜잭션 인식 캐시 매니저 적용
2. **결정 사항:** prod의 `allow-bearer-fallback` 기본값, bearer 모드 쿠키 발급 여부
3. **1.0.0 검증:** 실제 S3/CloudFront, 실제 Valkey 구독 컨테이너, 브라우저 테마/IndexedDB 동작 확인
