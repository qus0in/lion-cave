# ADR-0013: AWS 환경 정렬을 위한 Amazon Corretto 21 및 Graviton2(ARM64) 런타임 통일

- **상태**: Accepted
- **작성일**: 2026-12-17
- **대상 영역**: 개발/CI 툴체인, Docker 베이스 이미지, AWS 런타임 환경(Graviton2)
- **관련 의존성**: Amazon Corretto 21 (JDK 벤더), `org.gradle.toolchains.foojay-resolver-convention` `1.0.0` (툴체인 자동 프로비저닝), 공식 Docker 이미지 `amazoncorretto`

## 배경 (Context)

`spring4aws`는 AWS 환경에서 운영됩니다. 로컬 개발(Apple Silicon `arm64` / x86_64)과 CI를 거쳐, 운영 환경에서는 **EC2 `t4g.small`(Graviton2, `linux/arm64`) 2대 Auto Scaling + ALB + Docker 멀티플랫폼 컨테이너**([ADR-0007](./0007-aws-infrastructure-and-docker-deployment.md))로 실행됩니다.

JDK 벤더와 버전이 로컬·CI·운영 컨테이너마다 다르면 "로컬에서는 되는데 운영에서 안 되는" 환경 드리프트(바이트코드/런타임 거동, TLS 인증서 스토어, 기본 GC·컨테이너 감지 정책 차이)가 발생합니다. 특히 운영이 전부 AWS(Graviton2 `t4g` + Amazon Linux 2023 계열)인 만큼, JDK 역시 Amazon의 공식 OpenJDK 배포판인 **Amazon Corretto**로 로컬부터 운영까지 통일하면 이 드리프트를 제거할 수 있습니다.

또한 최초 기준이었던 Java 17에서 **Java 21(LTS)** 로 올리는 것은 Spring Boot `4.2.0`의 Java 17+ 요구사항을 충족하면서 가상 스레드 등 21의 기능을 향후 SSE 블로킹 처리([ADR-0006](./0006-realtime-chat-sse-and-valkey-pubsub.md)) 등에 활용할 여지를 확보하기 위함입니다.

## 결정 (Decision)

### 1. 로컬/CI 툴체인: Amazon Corretto 21 고정

- Gradle 툴체인을 **Amazon Corretto 21**로 고정합니다(`build.gradle`):
  ```gradle
  java {
      toolchain {
          languageVersion = JavaLanguageVersion.of(21)
          vendor = JvmVendorSpec.AMAZON
      }
  }
  ```
- `settings.gradle`에 `org.gradle.toolchains.foojay-resolver-convention` `1.0.0` 플러그인을 적용하여, Corretto가 설치되지 않은 환경에서는 Foojay Disco API를 통해 호스트 아치(`aarch64`/`x86_64`)에 맞는 Corretto 21을 자동 프로비저닝합니다. (`AMAZON` 벤더는 Disco API의 `Corretto` 배포판과 1:1로 매핑됩니다.)

### 2. Docker 베이스 이미지: Corretto 공식 이미지 멀티아치 사용

멀티스테이지 `Dockerfile`의 베이스 이미지도 동일한 Amazon Corretto 공식 이미지로 통일합니다(`docs/deployment-aws.md`):

- **Builder**: `amazoncorretto:21-jdk`
- **Runtime**: `amazoncorretto:21-headless` (GUI 라이브러리 없는 런타임 전용 변형. Corretto 11+에는 `-jre` 변형이 없고 런타임 전용은 `headless`/`headful`로 제공됩니다.)

두 이미지 모두 `linux/amd64`·`linux/arm64` 멀티아치를 제공하므로, 운영 EC2 **`t4g.small`(Graviton2, `linux/arm64`)에서 ARM64 네이티브로 실행**되며 에뮬레이션 오버헤드가 없습니다. 로컬 Apple Silicon(`arm64`) 개발 환경과도 아키텍처가 일치합니다.

기본 태그(`amazoncorretto:21*`)는 Amazon Linux 2023(AL2023) 기반으로, Corretto RPM이 AL2023 플랫폼 패키지 및 **플랫폼 인증서 스토어(`/etc/pki/java/cacerts`)** 와 정렬됩니다. 경량화가 필요해 Alpine 변형(`21-alpine-jdk` 등)으로 교체할 경우에는 glibc/musl(C 라이브러리) 차이로 인해 별도 재검증이 필요합니다.

### 3. AWS 환경과의 정렬 원칙

- **동일 벤더·동일 메이저 버전**을 로컬 개발, CI, 운영 컨테이너 세 환경에서 공유합니다. JDK 교체가 필요해지면 로컬이 아닌 이 ADR을 갱신(Supersede)하는 절차를 따릅니다.
- Corretto는 Amazon이 유지보수하는 무상 프로덕션용 OpenJDK 배포판으로, TCK 인증을 거쳤으며 LTS 라인에 대해 장기 보안 업데이트를 제공합니다. 보안 업데이트는 Amazon Linux Security Advisory(ALAS) 일정과 정렬되어 운영 환경(EC2/AL2023) 패치 주기와 함께 추적할 수 있습니다.
- 컨테이너 베이스 OS(AL2023)와 EC2 AMI를 AL2023 계열로 맞추면 운영 스택 전체가 Amazon Linux 플랫폼으로 통일됩니다.

## 고려한 대안 (Alternatives Considered)

1. **Eclipse Temurin 21 유지**
   - 가장 널리 쓰이는 OpenJDK 배포판으로 멀티아치 이미지도 제공합니다. 그러나 운영 환경이 전부 AWS인 본 프로젝트에서는 로컬/CI/운영 벤더를 Amazon Corretto로 통일해 얻는 환경 정렬(플랫폼 인증서 스토어, ALAS 기반 보안 업데이트, Graviton 최적화 검증) 이익이 없습니다. 코드 호환성은 동일하므로(같은 OpenJDK) 벤더 통일 비용도 낮습니다.
2. **Java 17 유지 (Temurin/Corretto 17)**
   - Spring Boot `4.2.0`이 Java 17+를 요구하므로 동작은 하지만, 가상 스레드 등 Java 21의 기능을 활용할 기회를 포기하고 생태계 지원 중심이 21 이상으로 이동하는 흐름과 역행합니다.
3. **Azul Zulu / Microsoft Build of OpenJDK 등 타 벤더 혼용**
   - 벤더마다 툴체인 지정과 컨테이너 이미지 유지 포인트가 늘어 환경 드리프트가 다시 발생합니다.

## 결과 및 트레이드오프 (Consequences)

### 장점

- 로컬·CI·운영(`t4g.small`)이 **동일 벤더(Amazon Corretto 21)** 로 통일되어 환경 드리프트와 "로컬에서만 되는" 문제를 제거합니다.
- `amazoncorretto` 공식 이미지가 `linux/arm64`를 네이티브로 제공하여 Graviton2 `t4g.small`에서 에뮬레이션 없이 실행되고, 로컬 Apple Silicon(`arm64`)과 아키텍처도 일치합니다.
- 기본 이미지의 AL2023 플랫폼 인증서 스토어·ALAS 보안 업데이트 정렬로 AWS 운영 환경과의 보안 패치 경로가 일원화됩니다.
- Foojay 프로비저닝으로 Corretto 미설치 환경에서도 `vendor = AMAZON` 조건을 만족하는 JDK를 자동으로 내려받아 빌드를 재현할 수 있습니다.

### 단점 / 주의사항

- 벤더를 `AMAZON`으로 고정하면 Temurin 등 다른 JDK만 설치된 환경에서는 툴체인을 찾지 못하고 자동 다운로드(Foojay) 또는 Corretto 수동 설치가 필요합니다.
- Alpine 변형(`21-alpine-*`)으로 교체하면 C 라이브러리(glibc↔musl)가 달라지므로 폰트·네이티브 라이브러리 등 런타임 거동을 재검증해야 합니다.
- `21-jdk`/`21-headless` 같은 메이저 태그는 최신 보안 업데이트를 가리키므로 재현성(reproducibility)이 버전 고정 태그보다 낮습니다. 배포 이미지는 필요 시 digest(`@sha256:...`) 고정 여부를 별도로 결정합니다.
- Corretto의 분기별 보안 업데이트를 추적해야 하며, 메이저 버전 업그레이드(예: 25)는 본 ADR의 후속 갱신(Supersede)으로 처리합니다.

## 참고 자료 (References)

- [시스템 아키텍처 설계서](../architecture.md)
- [AWS 배포 및 운영 가이드](../deployment-aws.md)
- [ADR-0007: Docker 멀티플랫폼 빌드 및 AWS 인프라](./0007-aws-infrastructure-and-docker-deployment.md)
- [ADR-0006: 실시간 채팅 SSE + Valkey Pub/Sub](./0006-realtime-chat-sse-and-valkey-pubsub.md)
- Gradle Toolchains 문서 — Foojay Toolchain Resolver Plugin (`AMAZON` ↔ `Corretto` 매핑)
