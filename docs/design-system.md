# UI · 디자인 시스템 및 프론트엔드 모듈화 가이드

본 문서는 `spring4aws`의 **Thymeleaf + 0build (`0build.dev`)** 기반 SSR 페이지·컴포넌트 모듈화 규칙, 타이포그래피, 컬러 토큰, 그리고 Favicon 디자인 명세를 정의합니다.

---

## 1. 페이지 및 컴포넌트 모듈화 (Thymeleaf + 0build)

Node.js나 별도 번들러 없이 **Thymeleaf Fragment**로 서버 컴포넌트 경계를 나누고, **0build**의 시맨틱 CSS(`.z-*`) 및 Web Components(`<z-*>`)로 인터랙션을 구성합니다.

### 1.1 템플릿 및 정적 리소스 디렉터리 구조 (예정)

```text
src/main/resources/
├── application.yaml                # 공통 기본 설정 및 환경변수 플레이스홀더
├── application-local.yaml          # 로컬(H2·인메모리) 프로파일 설정
├── application-prod.yaml           # AWS 운영 프로파일 설정
├── messages.properties             # 기본 UI/검증/에러 메시지 번들 (한국어, 유사 i18n)
├── messages_ko.properties          # 명시적 한국어 메시지 번들 (향후 messages_en 확장 가능)
├── static/
│   ├── favicon.svg                 # 추상적 대화 실루엣 SVG 파비콘 (라이트/다크 대응)
│   ├── css/
│   │   ├── tokens.css              # @font-face, 무채색·시맨틱 CSS 변수, 0build 오버라이드
│   │   └── app.css                 # 레이아웃·채팅 라운지·아바타 업로더 전용 스타일
│   └── js/
│       ├── csrf.js                 # fetch 요청용 CSRF 토큰 헬퍼
│       ├── chat-stream.js          # EventSource(SSE) 구독, 재연결, 메시지 렌더링
│       └── avatar-uploader.js      # 아바타 선택 즉시 미리보기, 용량/형식 클라이언트 사전 검증
└── templates/
    ├── layouts/
    │   └── base.html               # 공통 <head>, 0build 에셋, favicon, 헤더/메인/토스트 슬롯
    ├── components/
    │   ├── navbar.html             # 상단 네비게이션 (브랜드 마크, 현재 사용자 아바타, 로그아웃)
    │   ├── avatar.html             # 재사용 아바타 컴포넌트 (sm/md/lg, 이미지 미설정 시 이니셜 폴백)
    │   ├── status-badge.html       # SSE 연결 상태 배지 (연결됨 / 재연결 중 / 오프라인)
    │   ├── chat-message.html       # 단일 채팅 메시지 아이템 (아바타, 유저명, 시간, 본문)
    │   ├── chat-composer.html      # 메시지 입력창 및 전송 버튼 (글자 수 카운터 포함)
    │   └── alert.html              # 시맨틱 알림/오류 배너
    ├── error/                      # Whitelabel Error Page 대체 커스텀 에러 페이지
    │   ├── 403.html                # 접근 권한 없음
    │   ├── 404.html                # 페이지를 찾을 수 없음
    │   ├── 500.html                # 서버 내부 오류
    │   └── error.html              # 기타 상태 코드 공통 폴백
    └── pages/
        ├── auth/
        │   ├── login.html          # 로그인 페이지 (username, password)
        │   └── signup.html         # 간편 회원가입 페이지
        ├── lounge/
        │   └── index.html          # 단일 공용 채팅방 메인 페이지
        └── profile/
            └── index.html          # 내 아바타 업로드·교체·초기화 페이지
```

### 1.2 0build 에셋 로딩 및 레이어 우선순위

`layouts/base.html`에서 0build의 버전을 고정(pinning)해 로드하고, 프로젝트 커스텀 CSS(`tokens.css`, `app.css`)를 그 뒤에 배치합니다.

```html
<!-- 0build Core Stylesheet (도입 시 버전 고정) -->
<link rel="stylesheet" href="https://cdn.jsdelivr.net/gh/0builddotdev/0build@<VERSION>/dist/css/kit.min.css">
<!-- Project Design Tokens & Styles -->
<link rel="stylesheet" th:href="@{/css/tokens.css}">
<link rel="stylesheet" th:href="@{/css/app.css}">

<!-- 0build Core & Essentials + Icon(Lucide) + Toast Pack -->
<script src="https://cdn.jsdelivr.net/gh/0builddotdev/0build@<VERSION>/dist/js/core.iife.js"></script>
<script src="https://cdn.jsdelivr.net/gh/0builddotdev/0build@<VERSION>/dist/js/essentials.iife.js"></script>
<script src="https://cdn.jsdelivr.net/gh/0builddotdev/0build@<VERSION>/dist/js/pack/icon.iife.js"></script>
<script src="https://cdn.jsdelivr.net/gh/0builddotdev/0build@<VERSION>/dist/js/pack/toast.iife.js"></script>
```

- **모듈화 및 픽토그램 아이콘 원칙**:
  - 모든 페이지(`pages/**`)는 `layouts/base.html`을 확장(또는 프래그먼트 인자 전달)하여 헤더·폰트·토큰·스크립트 중복을 제거합니다.
  - 아바타(`components/avatar.html`)와 메시지 아이템(`components/chat-message.html`)은 SSR 초기 렌더링과 클라이언트 SSE 동적 추가 시 동일한 마크업 클래스 구조를 공유합니다.
  - 인터랙션(모달, 드롭다운, 토스트 등)은 0build 기본 `<z-dialog>`, `<z-drop>`, `window.zToast`를 우선 활용합니다.
  - **오픈소스 픽토그램 아이콘**: 0build 내장 **Lucide 아이콘 팩(`js/pack/icon.iife.js`, ISC 라이선스)**의 `<z-icon icon="..." size="..." stroke-width="2" decorative>` 컴포넌트를 전역 표준으로 사용합니다. 장식용 아이콘에는 `decorative` 속성을 부여하고, 색상은 인라인 `color`/`style` 대신 CSS 클래스(`color: var(--color-...)`)로 제어합니다.

### 1.3 반응형 · 적응형 레이아웃 및 HTML/CSS/JS 작성 원칙

- **반응형(Responsive) + 적응형(Adaptive) 설계**:
  - 모바일(`~640px`), 태블릿(`641px~1024px`), 데스크톱(`1025px~`) 뷰포트를 모두 고려합니다.
  - 채팅 라운지 화면은 모바일 가상 키보드와 주소창 변화를 고려해 `100dvh` 기반 풀-하이트 구조를 사용하고, 상단 헤더와 하단 입력 바를 고정한 채 메시지 영역만 스크롤(`flex: 1; min-height: 0; overflow-y: auto`)되도록 구성합니다.
  - 데스크톱에서는 적절한 최대 너비의 중앙 라운지 카드 및 보조 정보(내 프로필 요약/연결 상태)를 여유 있게 배치하고, 모바일에서는 불필요한 보조 요소를 축약·드로어/컴팩트 헤더로 전환하는 적응형 레이아웃을 적용합니다.
- **관심사 분리 (HTML / CSS / JS 엄격 분리)**:
  - HTML 템플릿 내부에 인라인 `style="..."` 속성이나 `<style>` 블록을 작성하지 않고 `static/css/tokens.css`, `static/css/app.css`로 분리합니다.
  - HTML 태그에 인라인 이벤트 핸들러(`onclick`, `onsubmit` 등)나 인라인 `<script>` 로직을 작성하지 않고 `static/js/*.js` 외부 스크립트로 분리합니다(동적 설정·다국어 문구는 `data-*` 속성으로 전달).
- **CSS 레이아웃 원칙**:
  - 주요 페이지 골격, 네비게이션, 메시지 버블, 폼 정렬에는 **Flexbox(`display: flex`)**를 우선적으로 사용합니다.
- **JavaScript 작성 원칙**:
  - 변수 선언은 불변을 기본으로 **`const`를 `let`보다 우선 사용**하며, 재할당이 반드시 필요한 경우에만 `let`을 사용합니다(`var` 금지).
  - DOM 요소 탐색은 `data-*` 훅과 함께 **`document.querySelector` / `document.querySelectorAll`**을 일관되게 사용합니다.
  - 서버 비동기 통신은 표준 **`fetch` API**(`async/await` + `csrf.js` 공통 헤더 + `ProblemDetail` 응답 처리)를 사용합니다.

---

## 2. 타이포그래피 (Typography)

프로젝트 기본 서체로 **`WindowsKorean`** 웹폰트를 사용합니다.

```css
@font-face {
    font-family: 'WindowsKorean';
    src: url('https://cdn.jsdelivr.net/gh/projectnoonnu/2508-1@1.0/WinKor.woff2') format('woff2');
    font-weight: normal;
    font-display: swap;
}
```

### 폰트 스택 및 스케일

- **기본 폰트 스택**: `'WindowsKorean', -apple-system, BlinkMacSystemFont, 'Apple SD Gothic Neo', 'Noto Sans KR', sans-serif`
- **고정폭 폰트 (ID/상태 코드 등)**: `ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace`
- **주의사항**: `WindowsKorean`은 `font-weight: normal` 단일 웨이트 기반이므로, 과도한 합성 볼드(`font-weight: 700~900`)로 글자가 뭉개지지 않도록 제목/강조는 **크기(Scale), 자간, 명도 대비(무채색 단계)** 위주로 계층을 구분하고 필요 시에만 절제된 강조를 사용합니다.

- **최소 폰트 크기 원칙**: `WindowsKorean` 특유의 선명한 픽셀/가독성 확보를 위해 **모든 UI 텍스트(배지·타임스탬프·라벨 포함)는 최소 `18px` 이상**을 유지합니다.
- **줄바꿈 규칙**: 한글 어절이 어색하게 끊기지 않도록 전역 `word-break: keep-all`을 적용하되, 긴 URL/연속 영문 문자열이 모바일 레이아웃을 깨지 않도록 `overflow-wrap: anywhere`를 병행합니다.

| 용도 | 크기 | 행간 (`line-height`) | 비고 |
| --- | --- | --- | --- |
| 페이지 타이틀 | `28px` (모바일 `24px`) | `1.35` | 진한 무채색 (`--color-ink-strong`) |
| 섹션/카드 타이틀 | `20px` | `1.4` | 라운지 헤더, 프로필·기능 섹션 |
| 본문 / 채팅 메시지 / 버튼 | `18px` | `1.55` | 한국어 대화 가독성 우선 |
| 보조 텍스트 / 입력 라벨 / 타임스탬프 / 배지 | `18px` (최소 기준) | `1.4` | 중간·연한 무채색 명도 대비로 위계 구분 |

---

## 3. 컬러 시스템 (Neutral-First + Coolors Semantic Palette)

### 3.1 핵심 원칙

- **85~90% 무채색 주조 (Neutral-First)**: 배경, 카드, 채팅 패널, 경계선, 텍스트, 일반 버튼 등 대부분의 UI 면적은 차분한 무채색 스케일로 구성하여 아바타 이미지와 채팅 대화가 시각적으로 돋보이게 합니다.
- **10~15% 강조·포인트·시맨틱 컬러**: [Coolors 팔레트](http://coolors.co/540d6e-ee4266-ffd23f-3bceac-0ead69)의 5개 색상은 **브랜드 포인트, 핵심 액션(CTA), 시맨틱 상태 피드백**에만 명확한 역할을 부여해 절제하여 사용합니다.

### 3.2 무채색 주조 스케일 (Neutrals)

| 토큰 | Hex | 용도 |
| --- | --- | --- |
| `--color-bg-canvas` | `#F7F7F8` | 전체 페이지 기본 배경 |
| `--color-bg-surface` | `#FFFFFF` | 카드, 채팅 영역, 입력 폼 표면 |
| `--color-bg-subtle` | `#EFEFF1` | 상대방 메시지 배경, 호버 배경, 비활성 영역 |
| `--color-border-subtle` | `#E4E4E7` | 구분선, 카드 기본 보더 |
| `--color-border-strong` | `#D4D4D8` | 입력창 보더, 강조 구분선 |
| `--color-ink-strong` | `#18181B` | 주요 제목, 핵심 본문, 기본 진한 버튼 |
| `--color-ink-default` | `#27272A` | 일반 채팅 메시지 본문 |
| `--color-ink-muted` | `#52525B` | 라벨, 보조 설명, 닉네임 보조 |
| `--color-ink-subtle` | `#71717A` | 타임스탬프, 플레이스홀더 |

### 3.3 강조 · 포인트 · 시맨틱 5색 매핑

원본 팔레트: `http://coolors.co/540d6e-ee4266-ffd23f-3bceac-0ead69`

| 색상명 | Hex | 역할 (Semantic / Accent) | 사용 예시 | 텍스트 대비 조합 |
| --- | --- | --- | --- | --- |
| **Deep Purple** | `#540D6E` | **Primary Accent / Brand** | 핵심 CTA 버튼(전송, 가입), 활성 탭/링크, 내 메시지 포인트 보더·배지 | 배경 사용 시 `#FFFFFF` 텍스트 (높은 대비) |
| **Coral Rose** | `#EE4266` | **Danger / Error / Alert** | 오류 메시지, 아바타 삭제, 연결 끊김 배지, 필수 입력 경고 | 배경 사용 시 `#FFFFFF` 텍스트 / 연한 틴트 `#FDF2F4` 위 진한 텍스트 |
| **Saffron** | `#FFD23F` | **Warning / Highlight** | SSE 재연결 중 배지, 공지/하이라이트 포인트, 주의 안내 | **반드시 어두운 텍스트 `#18181B` 사용** (흰색 텍스트 금지) |
| **Mint Turquoise** | `#3BCEAC` | **Info / Active Accent** | 실시간 스트림 활성 포인트, 정보 팁, 포커스 링/호버 보조 포인트 | 배경 사용 시 `#18181B` 텍스트 / 틴트 `#ECFAF6` |
| **Jade Green** | `#0EAD69` | **Success / Online** | 온라인 상태 점, SSE 연결 성공, 아바타 업로드 완료 토스트 | 배경 사용 시 `#FFFFFF` 텍스트 (또는 `#18181B`) |

### 3.4 CSS 토큰 초안 (`static/css/tokens.css`)

```css
@font-face {
    font-family: 'WindowsKorean';
    src: url('https://cdn.jsdelivr.net/gh/projectnoonnu/2508-1@1.0/WinKor.woff2') format('woff2');
    font-weight: normal;
    font-display: swap;
}

:root {
    /* Typography */
    --font-sans: 'WindowsKorean', -apple-system, BlinkMacSystemFont, 'Apple SD Gothic Neo', sans-serif;

    /* Neutral-first Core */
    --color-bg-canvas: #F7F7F8;
    --color-bg-surface: #FFFFFF;
    --color-bg-subtle: #EFEFF1;
    --color-border-subtle: #E4E4E7;
    --color-border-strong: #D4D4D8;
    --color-ink-strong: #18181B;
    --color-ink-default: #27272A;
    --color-ink-muted: #52525B;
    --color-ink-subtle: #71717A;

    /* Coolors Accent & Semantic Tokens */
    --color-accent-primary: #540D6E;
    --color-accent-primary-soft: #F5EDF8;
    --color-semantic-danger: #EE4266;
    --color-semantic-danger-soft: #FDF2F4;
    --color-semantic-warning: #FFD23F;
    --color-semantic-warning-soft: #FFFBEB;
    --color-semantic-info: #3BCEAC;
    --color-semantic-info-soft: #ECFAF6;
    --color-semantic-success: #0EAD69;
    --color-semantic-success-soft: #ECFDF5;
}
```

---

## 4. Favicon 디자인 명세

### 4.1 컨셉 및 조형 원칙

- **키워드**: *사람들이 적당히 떠드는 느낌(가벼운 웅성거림·대화)* + *GitHub Octocat 파비콘 같은 추상적·아이코닉 실루엣*
- **조형 기준**:
  1. **극도의 단순함 (16×16px 가독성)**: 얇은 선이나 복잡한 얼굴 묘사를 피하고, 굵직한 단일 실루엣 + 최소한의 네거티브 스페이스로 구성합니다.
  2. **추상화된 군중/대화 모티프**: 두 사람(또는 세 사람)이 마주 보고 떠드는 장면을 **서로 겹친 원형 두상 실루엣 + 말풍선 꼬리/리듬 점**으로 추상화해, 가까이 보면 "대화하는 사람들", 작게(16×16) 보면 하나의 단단한 캐릭터/심볼 실루엣처럼 보이도록 설계합니다.
  3. **무채색 중심 + 브라우저 테마 대응**: GitHub 파비콘처럼 기본은 단색 무채색 실루엣(`#18181B`, 다크 탭에서는 `#F4F4F5`)을 유지하고, 선택적으로 아주 작은 대화 포인트 점에만 브랜드 컬러(`#540D6E` 또는 `#3BCEAC`)를 적용할 수 있습니다.

### 4.2 SVG 파비콘 시안 (`static/favicon.svg` 초안)

서로 다른 높이의 추상화된 두 인물 실루엣이 하나의 둥근 대화 군집(말풍선 느낌의 외곽 실루엣)을 이루고, 그 안에 세 개의 말줄임/대화 리듬 네거티브 컷아웃을 둔 기하학적 시안입니다.

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32" role="img" aria-label="spring4aws chat icon">
  <style>
    .mark { fill: #18181B; }
    .cutout { fill: #FFFFFF; }
    .spark { fill: #3BCEAC; }
    @media (prefers-color-scheme: dark) {
      .mark { fill: #F4F4F5; }
      .cutout { fill: #18181B; }
      .spark { fill: #3BCEAC; }
    }
  </style>
  <!-- 추상화된 군집 말풍선 + 인물 실루엣 -->
  <path class="mark" d="M16 3C8.82 3 3 8.15 3 14.5c0 3.24 1.52 6.16 3.97 8.23-.24 2.13-1.15 3.98-2.32 5.27 2.66-.18 5.24-1.08 7.22-2.46 1.3.3 2.69.46 4.13.46 7.18 0 13-5.15 13-11.5S23.18 3 16 3z"/>
  <!-- 내부 추상 인물/대화 리듬(왼쪽·오른쪽 두상 + 대화 점) -->
  <circle class="cutout" cx="11.5" cy="13.5" r="2.2"/>
  <circle class="cutout" cx="20.5" cy="13.5" r="2.2"/>
  <path class="cutout" d="M8.5 19.2c.65-1.9 2.2-2.7 4.2-2.7 1.15 0 2.15.32 2.9 1 .75-.68 1.75-1 2.9-1 2 0 3.55.8 4.2 2.7.15.45-.18.8-.65.8H9.15c-.47 0-.8-.35-.65-.8z"/>
  <!-- 적당히 떠드는 느낌을 주는 작은 대화 스파크 -->
  <circle class="spark" cx="16" cy="10.2" r="1.45"/>
</svg>
```

> 실제 구현 시 `layouts/base.html`에 `<link rel="icon" type="image/svg+xml" th:href="@{/favicon.svg}">`로 등록하며, 구형 브라우저 호환이 필요하면 동일 벡터에서 32×32 PNG/ICO 폴백을 생성해 병행합니다.

---

## 5. Thymeleaf 메시지 외부화 (유사 i18n) 및 커스텀 에러 페이지

### 5.1 UI 문구 하드코딩 최소화 (`messages.properties`)

- 템플릿 내 모든 고정 문구는 `#{...}` 표현식으로 조회합니다([ADR-0010](./adr/0010-externalized-configuration-and-thymeleaf-i18n.md)).
- 키 네이밍 컨벤션:
  - `app.*`: 브랜드명, 문서 타이틀, Open Graph 메타 문구 (`app.name`, `app.title`, `app.og.title`, `app.og.description`)
  - `ui.nav.*`: 상단 네비게이션 (`ui.nav.lounge`, `ui.nav.profile`, `ui.nav.logout`)
  - `ui.auth.*`: 로그인·회원가입 폼 라벨, 버튼, 중복 로그인 만료 안내 (`ui.auth.duplicate-login`)
  - `ui.lounge.*`: 채팅 입력 플레이스홀더, 연결 상태 배지, 빈 화면 안내
  - `ui.profile.*`: 아바타 업로드 안내, 용량/확장자 가이드, 초기화 버튼
  - `error.page.*` / `error.api.*`: 커스텀 에러 페이지 제목·설명 및 `ProblemDetail` 상세 메시지
- 클라이언트 JS(`chat-stream.js`, `avatar-uploader.js`)에서 출력하는 토스트·상태 문구는 HTML 루트 컨테이너의 `data-msg-*` 속성에 Thymeleaf `th:attr`로 주입해 JS 하드코딩도 최소화합니다.

### 5.2 Whitelabel Error Page 대체 (`templates/error/`)

- `server.error.whitelabel.enabled=false`로 기본 Whitelabel 페이지를 비활성화하고 `templates/error/{403,404,500,error}.html`을 제공합니다([ADR-0011](./adr/0011-problem-details-error-handling-and-jpa-dirty-checking.md)).
- 에러 페이지 역시 `layouts/base.html`과 동일한 무채색 캔버스 위에서 상태 코드별 시맨틱 컬러(403/500: `#EE4266`, 404: `#FFD23F` 배지)와 `messages.properties` 문구, 그리고 라운지/로그인 복귀 CTA 버튼(`#540D6E`)을 제공합니다.

---

## 6. 라이트/다크 모드 및 브라우저 저장소 계획

상세 결정은 [ADR-0015](./adr/0015-theme-and-browser-storage-strategy.md) 및 [ADR-0016](./adr/0016-adaptive-jwt-transport-cookie-and-bearer-fallback.md)을 따릅니다.

- **라이트/다크 테마 (`[data-theme="light|dark"]`)**:
  - `system`(OS 기본) / `light` / `dark` 3모드 지원, 네비게이션 토글에 Lucide `<z-icon>`(`monitor` / `sun` / `moon`) 배치.
  - 다크 모드 무채색 팔레트(`#0F0F12` 캔버스, `#18181B` 서피스, `#232329` 서브틀, `#2E2E36` 보더, `#F4F4F5` 기본 잉크, `#A1A1AA` 보조 잉크)와 다크 전용 Coolors 강조/틴트 토큰을 `tokens.css`에 병행 정의.
  - FOUC 방지를 위해 초경량 외부 스크립트 `static/js/theme-init.js`를 `<head>` 상단에서 로드(인라인 스크립트 금지·CSP `'self'` 유지).
- **클라이언트 저장소 역할 (`static/js/client-storage.js`)**:
  - `localStorage`: 영속 UI 환경설정 (`theme`, `fontScale`, `chatDensity`, `toastSound`).
  - `sessionStorage`: 탭 수명 임시 데이터 (`chat.draft`, `auth.returnUrl`, 쿠키 차단 시 폴백 JWT Bearer 토큰).
  - `IndexedDB`: 최근 라운지 메시지 로컬 캐시(최대 200건 LRU), 아바타 업로드 임시 블롭 초안, 오프라인 재전송 대기열(Outbox). 로그아웃 시 `sessionStorage`와 `IndexedDB` 채팅 캐시는 즉시 비움.
