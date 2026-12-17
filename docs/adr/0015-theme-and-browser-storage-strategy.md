# ADR-0015: 라이트/다크 모드 및 브라우저 저장소(`localStorage`·`sessionStorage`·`IndexedDB`) 역할 분담

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 프론트엔드 테마 시스템, 클라이언트 상태·캐시 저장소 아키텍처
- **관련 문서**: [UI · 디자인 시스템 가이드](../design-system.md), [SemVer 마일스톤 로드맵](../roadmap.md)

## 배경 (Context)

`spring4aws`(사자굴)는 장시간 대화가 이루어지는 공용 채팅 라운지이므로 사용자의 시청 환경에 맞는 **라이트/다크 모드** 지원이 필요하며, 사용자 환경설정(테마, 글꼴 배율, 알림 옵션), 탭별 임시 입력 상태(채팅 초안, 쿠키 비허용 폴백 세션), 대용량 로컬 캐시(최근 메시지 히스토리·오프라인 대기열)를 성격에 맞게 분리 저장할 필요가 있습니다.

모든 데이터를 `localStorage` 하나에 몰아넣으면 메인 스레드 동기 블로킹, 용량 제한(약 5MB), 탭 간 임시 상태 충돌, 보안 경계 혼재 문제가 발생합니다.

## 결정 (Decision)

### 1. 라이트/다크 모드 (`system` / `light` / `dark`)
- `<html data-theme="light|dark">` 속성 기반으로 무채색 주조 토큰과 Coolors 5색 시맨틱/소프트 틴트 토큰을 전환합니다.
  - 기본값은 `system`(`window.matchMedia('(prefers-color-scheme: dark)')` 추종)이며, 네비게이션 토글 버튼으로 `system` / `light` / `dark`를 순환·선택할 수 있습니다.
  - 다크 모드에서도 무채색 주조(예: `#0F0F12` 캔버스, `#18181B` 서피스, `#F4F4F5` 텍스트)를 유지하고, `#540D6E` 등 강조색은 다크 배경 대비(WCAG AA 이상)를 확보한 전용 토큰으로 매핑합니다.
- **FOUC(화면 깜빡임) 방지**: 인라인 `<script>` 금지 및 CSP `'self'` 원칙을 유지하면서 `<head>` 최상단에 초경량 외부 스크립트 `static/js/theme-init.js`(동기 로드)를 배치해 첫 페인트 전에 `data-theme`을 적용합니다.

### 2. 브라우저 저장소별 역할 분담

| 저장소 | 수명 · 특성 | 보관 대상 | 보관 금지 대상 |
| --- | --- | --- | --- |
| **`localStorage`** | 영구(브라우저 재시작 유지), 동기, ~5MB | 사용자 영속 UI 설정: `sajagul.prefs.theme`(`system`/`light`/`dark`), `fontScale`(`18px` 기준 `100`/`110`/`125`), `chatDensity`(`comfortable`/`compact`), `toastSound`(`true`/`false`) | 비밀번호, 장기 인증 토큰(XSS 위험), 대용량 메시지/바이너리 |
| **`sessionStorage`** | 탭 단위 휘발, 동기, ~5MB | 탭 수명 임시 상태: 작성 중 채팅 초안(`sajagul.chat.draft`), 로그인 후 복귀 경로(`sajagul.auth.returnUrl`), **쿠키 비허용 환경 폴백 JWT Access Token**([ADR-0016](./0016-adaptive-jwt-transport-cookie-and-bearer-fallback.md)) | 타 탭과 공유해야 하는 영속 UI 설정 |
| **`IndexedDB`** | 영구, 비동기, 대용량, 인덱스 지원 | 최근 라운지 메시지 로컬 캐시(재방문 즉시 렌더링 + `Last-Event-ID` 델타 보충, 최대 200건 LRU), 아바타 업로드 전 리사이즈/임시 블롭 초안, 일시 단절 시 메시지 재전송 대기열(Outbox) | 인증 토큰, 민감 개인정보 |

- 모든 저장소 접근은 전용 래퍼 모듈(`static/js/client-storage.js`)을 경유하며, 사파리 사생활 보호 모드·스토리지 쿼터 초과(`QuotaExceededError`)·브라우저 차단 시 예외로 화면이 깨지지 않도록 메모리 폴백으로 안전하게 강등(graceful degradation)합니다.
- 네임스페이스 키 접두사(`sajagul.*`)와 스키마 버전을 명시해 향후 필드 변경 시 안전하게 마이그레이션합니다.

## 고려한 대안 (Alternatives Considered)

1. **`localStorage` 단일 저장소 사용**
   - 대용량 채팅 캐시 저장 시 동기 I/O로 UI 프레임 드롭 및 5MB 초과 위험이 있고, 탭 단위 초안·폴백 토큰이 영구 잔존해 제외.
2. **테마·설정을 서버 DB(`members` 테이블)에 저장**
   - 비로그인 상태(`/`, `/login`, `/signup`)에서도 일관된 라이트/다크 모드를 즉시 적용할 수 없고 불필요한 DB 쓰기가 발생해 클라이언트 저장소를 1차 저장소로 채택.

## 결과 및 트레이드오프 (Consequences)

### 장점
- 각 저장소의 특성(영구성, 탭 격리, 비동기 대용량)에 맞는 최적의 데이터 배치로 성능과 보안을 균형 있게 확보합니다.
- FOUC 없는 라이트/다크 모드 전환을 CSP `'self'`와 HTML/JS 분리 원칙을 깨지 않고 구현할 수 있습니다.
- `IndexedDB` 캐시로 라운지 재진입 체감 속도를 높이고 네트워크 순단 시 사용자 입력 유실을 줄입니다.

### 단점 / 주의사항
- `IndexedDB`는 비동기 API이므로 얇은 Promise 래퍼(`client-storage.js`)를 두어 코드 복잡도를 통제하고, 공용 PC 사용자를 고려해 **로그아웃 시 `sessionStorage`와 `IndexedDB`의 채팅 캐시를 즉시 정리**합니다(`localStorage`의 테마 설정은 유지).

## 참고 자료 (References)

- [UI · 디자인 시스템 가이드](../design-system.md)
- [ADR-0016: 쿠키 허용 여부에 따른 유동적 JWT 전송 전략](./0016-adaptive-jwt-transport-cookie-and-bearer-fallback.md)
- [SemVer 마일스톤 로드맵](../roadmap.md)
