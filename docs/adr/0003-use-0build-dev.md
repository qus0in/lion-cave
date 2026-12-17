# ADR-0003: 서버 사이드 렌더링 UI 구성을 위해 0build (`0build.dev`) 도입 예정

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 프론트엔드 UI / 디자인 시스템 (Thymeleaf SSR 뷰 레이어)
- **대상 도구**: 0build (`https://0build.dev`)

## 배경 (Context)

`spring4aws` 프로젝트는 `spring-boot-starter-thymeleaf`와 `thymeleaf-extras-springsecurity6`를 포함한 서버 사이드 렌더링(SSR) 기반으로 웹 화면을 구성할 예정입니다.

일반적인 SPA 프레임워크(React, Vue 등)나 Tailwind CSS CLI/Vite 기반 프론트엔드 구성을 도입할 경우 Node.js, `package.json`, 번들러 설정, Gradle-프론트엔드 빌드 통합 등 별도의 프론트엔드 빌드 파이프라인 유지 비용이 발생합니다.
백엔드(Spring Boot + Thymeleaf) 중심의 단일 빌드·배포 구조를 유지하면서도 일관된 디자인 시스템과 모던 인터랙티브 UI 컴포넌트(다이얼로그, 드로어, 드롭다운, 토스트 등)를 활용할 수 있는 경량 솔루션이 필요합니다.

## 결정 (Decision)

프론트엔드 UI 및 디자인 시스템으로 **"HTML first. Server always. Build step never."** 철학을 따르는 **0build (`0build.dev`)**를 도입할 예정입니다.

- 별도의 Node.js/번들러 빌드 단계 없이 Thymeleaf 공통 레이아웃 템플릿에서 0build 스타일시트(`kit.min.css`)와 IIFE 스크립트 번들(`core.iife.js`, `essentials.iife.js` 등)을 로드합니다.
- 시맨틱 CSS 컴포넌트(`.z-*`), CSS 커스텀 프로퍼티(`--z-*`), 네이티브 CSS `@layer` 및 모듈형 Web Components(`<z-*>`)를 활용해 SSR 화면을 구성합니다.
- 모바일·태블릿·데스크톱 반응형/적응형 레이아웃을 고려하고, Flexbox(`display: flex`) 우선, HTML과 CSS/JS 엄격 분리(인라인 `style`/`script`/이벤트 핸들러 금지), `const` 우선·`querySelector`·`fetch` 기반 바닐라 JS 컨벤션을 준수합니다([UI · 디자인 시스템 가이드](../design-system.md)).
- 버전 변경으로 인한 예기치 않은 UI 깨짐을 방지하기 위해, 도입 시 특정 릴리스 버전을 명시적으로 고정(pinning)하여 사용합니다(필요 시 정적 리소스 자체 호스팅도 검토).

## 고려한 대안 (Alternatives Considered)

1. **별도 SPA 프레임워크 (React / Vue / Next.js + Vite)**
   - 풍부한 생태계를 갖추고 있으나, 현재 프로젝트의 Thymeleaf 기반 SSR 구조와 맞지 않으며 빌드·배포·인증 연동 복잡도가 크게 증가해 제외.
2. **Tailwind CSS (빌드 도구 연동) + 커스텀 JS**
   - 유연한 스타일링이 가능하지만 Node.js 기반 빌드 파이프라인(또는 CLI 바이너리 관리)과 모달·드롭다운 등의 인터랙티브 컴포넌트 직접 구현 비용이 발생해 제외.
3. **Bootstrap / DaisyUI CDN**
   - 검증된 선택지이나, 0build는 서버 렌더링 HTML 친화적인 Web Components(`<z-*>`)와 선택적 모듈 팩(Toast, Select, Date, Icon 등), CSS `@layer` 기반 커스터마이징 및 AI 에이전트 친화적 문서(`llms.txt`)를 제공하여 본 프로젝트 방향성과 더 잘 부합함.

## 예상 적용 방식 (Planned Integration)

추후 `src/main/resources/templates/`의 공통 레이아웃(Fragment)에 아래와 같은 구조로 0build 에셋을 연동할 예정입니다(버전은 도입 시 최신 안정 버전으로 고정).

```html
<!-- Base Stylesheet -->
<link rel="stylesheet" href="https://cdn.jsdelivr.net/gh/0builddotdev/0build@<VERSION>/dist/css/kit.min.css">

<!-- Core & Essentials Web Components -->
<script src="https://cdn.jsdelivr.net/gh/0builddotdev/0build@<VERSION>/dist/js/core.iife.js"></script>
<script src="https://cdn.jsdelivr.net/gh/0builddotdev/0build@<VERSION>/dist/js/essentials.iife.js"></script>
```

- 토스트(`toast`), 셀렉트(`select`), 날짜 선택(`date`), 아이콘(`icon`) 등 부가 기능은 실제 화면 요구사항이 생길 때 필요한 팩만 선택적으로 로드합니다.
- Spring Security CSP(Content Security Policy)를 엄격하게 적용하거나 폐쇄망/외부 CDN 장애에 대비해야 할 경우, 해당 버전의 `dist` 파일을 `src/main/resources/static/` 하위로 vendoring하는 방안을 검토합니다.

## 결과 및 트레이드오프 (Consequences)

### 장점
- Node.js, npm, Vite/Webpack 등의 프론트엔드 빌드 체인 없이 Gradle 단일 빌드로 전체 프로젝트를 관리할 수 있습니다.
- Thymeleaf SSR 템플릿에서 표준 HTML과 Web Components만으로 모던 UI와 인터랙션을 빠르게 구현할 수 있습니다.
- 필요한 기능 팩만 점진적으로 추가할 수 있어 초기 구성 부담이 적습니다.
- `llms.txt` 등 구조화된 문서를 제공해 개발 및 AI 보조 작업 시 컴포넌트 활용 효율이 높습니다.

### 단점 / 주의사항
- 대형 프론트엔드 프레임워크에 비해 생태계가 상대적으로 신생(0.x 버전대)이므로, 업그레이드 시 변경 사항(Breaking Changes)을 주의 깊게 확인하고 버전을 고정해야 합니다.
- CDN(jsDelivr) 직접 참조 시 외부 네트워크 의존성 및 CSP 정책 고려가 필요합니다.
- 복잡한 클라이언트 상태 관리가 필요한 화면이 추후 대거 등장할 경우, 추가 클라이언트 스크립트 전략(예: HTMX, Alpine.js 또는 부분 SPA)을 별도 ADR로 재검토해야 합니다.

## 참고 자료 (References)

- [0build 공식 웹사이트](https://0build.dev)
- [0build `llms.txt`](https://0build.dev/llms.txt)
