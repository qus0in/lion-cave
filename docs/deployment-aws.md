# Docker 멀티플랫폼 및 AWS 배포 · 운영 가이드

## 서울 리전 배포 구성

사자굴은 같은 리전의 CloudFormation 스택 세 개를 사용합니다. 아래 순서대로 생성하고 각 스택의 출력을 다음 스택에 전달합니다. 소스에서 직접 빌드하는 수동 배포 방법은 3.2절에 별도로 정리했습니다.

| 스택 | 역할 | 주요 설정 |
| --- | --- | --- |
| [lion-data](../deploy/lion-data.yaml) | 회원·대화·세션 저장 | RDS MySQL 8.4 단일 인스턴스, Valkey 단일 노드, JWT 서명 키 |
| [lion-edge](../deploy/lion-edge.yaml) | 외부 요청 처리 | CloudFront 기본 HTTPS 주소, VPC 오리진, 내부 ALB, 비공개 S3와 OAC |
| [lion-app](../deploy/lion-app.yaml) | 애플리케이션 실행 | EC2 Auto Scaling 그룹, ARM64 인스턴스 2대, CloudWatch Logs 7일 보관 |

1. 두 가용 영역의 서브넷을 선택합니다. EC2는 패키지와 컨테이너 이미지 다운로드를 위해 퍼블릭 IPv4 주소를 사용하며, 앱 포트는 내부 ALB에서만 접근할 수 있습니다. SSH 인바운드는 열지 않습니다. RDS는 퍼블릭 액세스를 끄고 Valkey는 TLS를 사용합니다.
2. `lion-edge`에 앱 보안 그룹과 해당 리전의 CloudFront 오리진용 관리형 접두사 목록 ID를 전달합니다. 기본 동작은 캐시를 끄고 쿠키·쿼리·인증 헤더를 전달합니다. `/avatars/*`만 OAC로 S3를 읽습니다.
3. 검증된 `bootJar`의 SHA-256을 계산하고 `lion-edge`의 버킷에 `releases/<SHA-256>.jar`로 업로드합니다. 이 경로는 CloudFront에서 S3로 전달되지 않습니다. EC2는 파일의 해시를 확인한 뒤 고정된 Corretto 이미지에 읽기 전용으로 마운트합니다.
4. 첫 배포에만 `InitDatabase=yes`를 지정합니다. EC2가 Secrets Manager에서 관리자 자격 증명을 읽어 해당 데이터베이스 전용 사용자를 만듭니다. 두 대상이 정상 상태가 되면 즉시 `InitDatabase=no`로 스택을 갱신해 해당 권한을 회수합니다. 앱에는 전용 사용자만 전달합니다.
5. 후속 배포에서는 새 JAR을 업로드하고 `JarSha`를 갱신합니다. 시작 템플릿 변경 후 인스턴스 새로 고침을 진행하고 이전 버전으로 되돌릴 때도 같은 절차를 따릅니다. DB 마이그레이션의 하위 호환성을 먼저 확인합니다.

### CloudFront 종량제와 WAF

이 템플릿은 별도 정액제 구독이나 웹 ACL을 만들지 않습니다. 콘솔에서 직접 만들 때는 **Pay as you go**를 선택하고 WAF 보호를 활성화하지 않습니다. 생성 후 배포의 보안 설정에서 웹 ACL 연결 여부를 확인합니다.

기존 정액제는 웹 ACL 연결이 필수이므로 [AWS의 요금제별 WAF 안내](https://docs.aws.amazon.com/waf/latest/developerguide/cloudfront-features.html)를 확인합니다. 다른 서비스가 공유하는 ACL을 삭제하지 마세요. 연결 해제 후에도 사용하지 않는 ACL과 규칙에 요금이 발생하는지 [WAF 요금표](https://aws.amazon.com/waf/pricing/)에서 확인합니다.

WAF를 연결하지 않으면 관리형 공격 탐지 규칙 및 요청 빈도 제한이 적용되지 않습니다. CloudFront 전송량과 요청 수, ALB, EC2와 퍼블릭 IPv4, 데이터베이스, 캐시, 로그 및 시크릿 비용은 따로 발생합니다. 예상 트래픽에 따라 [정액제 포함 사용량](https://docs.aws.amazon.com/PricingPlanManager/latest/UserGuide/plans.html)도 비교하고 비용 알림을 설정하세요.

서비스를 종료할 때는 `lion-app`, `lion-edge`, `lion-data` 순서로 삭제합니다. 보존된 S3 버킷·객체, RDS 스냅샷, 앱 DB 비밀번호 시크릿은 별도로 비용이 발생할 수 있습니다. 데이터를 보존할지 확인한 뒤 정리합니다.

## 로컬 실행 및 검증

Amazon Corretto 21에서 `./gradlew bootRun`을 실행한 뒤 [로컬 사자굴](http://localhost:8080)에 접속합니다. 기본 설정에서는 서버를 재시작하면 회원 정보와 대화가 초기화됩니다.

```bash
./gradlew clean check bootJar
node --test src/test/js/*.test.cjs
docker build -t spring4aws:1.0.0 .
docker run --rm -p 127.0.0.1:8080:8080 -e SPRING_PROFILES_ACTIVE=local spring4aws:1.0.0
```

## 1. Docker 멀티플랫폼 빌드 전략

로컬 개발 환경(`arm64` / `amd64`)과 AWS Graviton2 EC2(`t4g.small`, `linux/arm64`) 모두에서 동일한 `Dockerfile`로 빌드·실행할 수 있도록 멀티스테이지 구성을 사용합니다.

### 1.1 `Dockerfile` 구성 방향

- **Builder 스테이지**: `amazoncorretto:21-jdk` (Amazon Corretto 공식 이미지, `linux/amd64`·`linux/arm64` 멀티아치 — 운영 EC2 `t4g.small`은 Graviton2 `linux/arm64` 네이티브)
  - Gradle Wrapper(`./gradlew`) 의존성 캐시 레이어 분리
  - 소형 EC2 직접 빌드 시 메모리 안정성을 위해 `--no-daemon` 및 `-Dorg.gradle.jvmargs=-Xmx1024m --max-workers=2` 적용
  - 기본 빌드는 `check bootJar`를 실행합니다. CI에서 같은 소스를 검증했다면 `--build-arg SKIP_TESTS=true`로 테스트를 생략할 수 있습니다.
- **Runtime 스테이지**: `amazoncorretto:21-headless` (Corretto 21의 런타임 전용 변형, 비루트 사용자 `appuser` 실행)
  - JVM 컨테이너 메모리 제어: `-XX:MaxRAMPercentage=70.0 -XX:+UseG1GC`
  - 포트: `8080` 노출, `HEALTHCHECK`는 `/actuator/health` 연동

### 1.2 멀티플랫폼 검증 명령 (로컬 `buildx`)

```bash
docker buildx build \
  --platform linux/amd64,linux/arm64 \
  --output=type=cacheonly \
  .
```

---

## 2. 환경 변수 (`.env`) 명세

`.env` 파일은 **절대 Git에 커밋하지 않으며**, 저장소에는 키 목록만 담긴 `.env.example`을 유지합니다.

| 변수명 | 설명 | 예시 / 비고 |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | 활성 프로파일 | `prod` (로컬은 `local`) |
| `SERVER_PORT` | 애플리케이션 포트 | `8080` |
| `DB_URL` | MySQL JDBC URL | `jdbc:mysql://<rds-endpoint>:3306/spring4aws` |
| `DB_USERNAME` | DB 사용자 | |
| `DB_PASSWORD` | DB 비밀번호 | |
| `VALKEY_HOST` | ElastiCache for Valkey 엔드포인트 | `<valkey-endpoint>` |
| `VALKEY_PORT` | Valkey 포트 | `6379` |
| `VALKEY_SSL_ENABLED` | 전송 중 암호화(TLS) 여부 | `true` (운영 권장) |
| `VALKEY_CONNECT_TIMEOUT` | Valkey 연결 타임아웃 (선택) | 기본 `2s` |
| `VALKEY_TIMEOUT` | Valkey 명령 타임아웃 (선택). 인증된 모든 요청이 활성 세션을 조회하므로 장애 시 빠르게 실패하도록 짧게 유지 | 기본 `2s` |
| `AWS_REGION` | AWS 리전 | `ap-northeast-2` |
| `AWS_S3_BUCKET` | 아바타 저장용 S3 버킷명 | Private 버킷 |
| `CLOUDFRONT_BASE_URL` | 아바타 서빙용 CloudFront 도메인 | `https://cdn.example.com` |
| `JWT_SECRET` | JWT 서명 시크릿 (Base64, 256bit 이상) | 모든 EC2 인스턴스 동일 값 공유 |
| `JWT_ACCESS_EXPIRATION_SECONDS` | Access Token 만료 시간(초) | 예: `3600` |
| `AUTH_COOKIE_SECURE` | HTTPS 전용 쿠키 여부 | 운영 `true` / 로컬 `false` |

> **AWS 자격 증명 원칙**: EC2 인스턴스에 **IAM Instance Profile(Role)**을 부여하여 S3(`PutObject`, `DeleteObject`) 및 CloudWatch Logs(`logs:CreateLogGroup`, `logs:CreateLogStream`, `logs:PutLogEvents`) 권한을 최소 권한으로 제공하고, `.env`에 정적 AWS Access Key/Secret Key를 넣지 않는 것을 원칙으로 합니다.

---

## 3. EC2 `t4g.small` 2대 Auto Scaling + ALB 구성

### 3.1 인스턴스 사양 선정 (`t4g.small` vs `t4g.micro`)

| 항목 | `t4g.micro` (1 GiB RAM) | `t4g.small` (2 GiB RAM) — **채택** |
| --- | --- | --- |
| 아키텍처 / vCPU | ARM64 (Graviton2) / 2 vCPU | ARM64 (Graviton2) / 2 vCPU |
| EC2 내 직접 `docker build` | Gradle + QueryDSL APT 시 OOM 위험 매우 높음 | **2 GiB Swap 병행 시 안정적 빌드 가능** |
| 런타임 안정성 (JVM + OS) | 빠듯함 (SSE 동시 연결 시 GC 압박) | 여유 있음 (`-XX:MaxRAMPercentage=70.0`) |

### 3.2 수동 배포와 롤백 (호스트에서 소스 빌드)

Linux 호스트에 Docker, Bash, `flock`을 설치하고 배포할 버전을 체크아웃합니다. 인스턴스 역할에 아래 S3 및 로그 권한을 부여합니다. 컨테이너에서 인스턴스 역할을 사용할 수 있도록 IMDSv2 설정과 네트워크를 확인합니다.

1. `.env.example`을 참고해 운영 설정을 준비합니다. 실행 사용자 소유의 일반 파일로 저장하고 권한을 `600`으로 제한합니다. 두 서버에 같은 JWT 시크릿을 설정합니다. 정적 AWS 키를 넣지 않습니다.
2. 대상 그룹에서 한 번에 한 인스턴스씩 연결을 종료하고 아래 명령을 실행합니다.
   ```bash
   ./scripts/production.sh deploy /etc/spring4aws/prod.env
   ```
3. 스크립트는 테스트와 빌드를 마친 뒤 기존 컨테이너를 중지하고 새 컨테이너를 시작합니다. `prod`, 포트 8080, Secure 쿠키를 강제합니다. 새 컨테이너가 180초 안에 정상 상태가 되지 않으면 직전 컨테이너 복구를 시도합니다.
4. 대상 그룹에 다시 등록하고 ALB 상태 검사와 채팅 송수신을 확인한 후 다음 인스턴스로 진행합니다. CloudWatch 로그 그룹의 보존 기간을 지정합니다.
5. 수동 롤백은 `./scripts/production.sh rollback`을 실행합니다. 이전 컨테이너와 환경 설정만 복원하므로 Flyway 변경 사항은 별도로 호환성을 확인해야 합니다.

멀티플랫폼 검증 명령은 빌드 캐시만 생성합니다. 호스트에서 실행할 이미지는 배포 스크립트가 해당 아키텍처로 빌드합니다.

### 3.3 CloudFormation의 Auto Scaling 그룹과 ALB 설정

- **ASG**: 2개 가용 영역(AZ)에 분산, `Min=2 / Desired=2 / Max=2`.
- **ALB Listener**: 내부 HTTP 80. 외부 HTTPS와 HTTP/2는 CloudFront에서 처리합니다.
- **Target Group**:
  - Protocol/Port: `HTTP : 8080`
  - Health Check Path: `/actuator/health` (Actuator는 `health` 엔드포인트만 노출, `prod`에서 `show-details=never`, 프로브 활성화: [ADR-0012](./adr/0012-observability-actuator-logback-and-di-convention.md))
  - Deregistration Delay: 30~60초 (배포 시 기존 연결 정리)
- **컨테이너 로깅**: `logback-spring.xml`(`prod` 프로파일)에서 `stdout` 단일 라인 구조화 포맷으로 출력하고, Docker 내장 **`awslogs` 로깅 드라이버**(`mode=non-blocking`)를 통해 추가 에이전트 메모리 부담 없이 CloudWatch Logs(`/spring4aws/prod/app`)로 전송합니다.
- **ALB Idle Timeout**: 180초로 설정하고, 서버는 25초마다 SSE Heartbeat 이벤트를 전송해 연결이 끊어지지 않게 유지합니다.
- **프록시 헤더** — EC2의 8080 포트에는 ALB 보안 그룹만 접근할 수 있습니다. CloudFront에서 HTTPS를 종료하므로 앱은 전달된 프로토콜 헤더를 신뢰하지 않고 상대 경로 리다이렉트를 사용합니다.
- **운영 프로파일 강제**: Docker 컨테이너 실행 시 `.env` 또는 `ENV`로 `SPRING_PROFILES_ACTIVE=prod`와 강력한 `JWT_SECRET`을 반드시 지정합니다(`prod`에서는 `JWT_SECRET` 누락 시 기동 즉시 fail-fast).
- **Sticky Session**: HttpOnly JWT + Valkey Pub/Sub 구조로 완전 무상태이므로 **불필요(비활성화)**.

---

## 4. S3 + CloudFront (OAC) 아바타 서빙

1. **S3 버킷**: 퍼블릭 액세스 전체 차단(Block All Public Access) 유지.
2. **CloudFront Distribution**:
   - Origin: 아바타 S3 버킷 + **OAC(Origin Access Control)** 연결.
   - S3 버킷 정책으로 해당 CloudFront Distribution의 `s3:GetObject`만 허용.
   - 캐시 정책: 객체 키가 `avatars/{memberId}/{uuid}.{ext}`처럼 불변(immutable)이므로 긴 TTL(`Cache-Control: public, max-age=31536000, immutable`) 적용 가능 → CloudFront 캐시 무효화 비용 제거.
3. **CORS / 보안 헤더**: 아바타 조회는 단순 `<img>` GET 요청이므로 최소한의 보안 응답 헤더만 구성.

---

## 5. ElastiCache for Valkey 구성

- **엔진**: ElastiCache for Valkey (Redis 호환 프로토콜 RESP).
- **네트워크**: EC2와 동일한 VPC에서 사설 IP 사용, 보안 그룹은 EC2 보안 그룹의 TCP `6379` 인바운드만 허용.
- **용도**:
  1. Spring Cache (`@Cacheable` / `@CacheEvict`: 회원 프로필 및 아바타 URL 캐싱)
  2. 실시간 채팅 Pub/Sub (`chat:lounge` 채널 — EC2 2대 간 SSE 메시지 팬아웃)
  3. 다중 로그인 제한용 단일 활성 세션 저장(`auth:active-session:{memberId}`) 및 기존 SSE 강제 종료 Pub/Sub(`auth:session-evicted`)

---

## 6. 배포 후 스모크 검증 체크리스트

2026-12-18 서울 리전에서 v1.0.0을 배포한 뒤 확인한 항목입니다. 비어 있는 항목은 이번 운영 검증에서 확인하지 않았습니다.

- [x] ALB Target Group 내 EC2 2대 모두 `/actuator/health` `Healthy` 상태 확인
- [x] CloudFront 기본 HTTPS 주소에서 회원가입, 라운지 진입 및 프로필 이미지 초기화 후 S3 객체 삭제 확인
- [x] 두 서버의 DB 초기화 후 EC2 역할에서 DB 관리자 시크릿 읽기 권한 회수 확인
- [ ] `username`/`password` 신규 가입 및 로그인 후 `ACCESS_TOKEN` 쿠키(`HttpOnly`, `Secure`, `SameSite=Lax`) 발급 확인
- [x] 아바타 이미지 업로드 후 S3 객체 생성 및 CloudFront URL로 이미지 정상 표시 확인
- [ ] 브라우저 2개 세션에서 공용 라운지 메시지 전송 시 양쪽(서로 다른 EC2 경유 포함) 실시간 수신 확인
- [ ] 동일 계정으로 다른 브라우저/시크릿 창에서 재로그인 시 기존 세션의 SSE 스트림 즉시 종료 및 기존 세션 API/페이지 접근 차단 확인
- [x] 라운지에서 96초 이상 실시간 연결 상태가 유지되고 종료된 스트림 요청이 없음을 확인
- [x] 다른 탭에서 로그아웃하면 라운지가 로그인 화면으로 이동하고 회원 API가 401을 반환함을 확인
- [x] CloudWatch Logs(`/spring4aws/prod/app`)에서 EC2 2대의 애플리케이션 로그 스트림 정상 수신 및 보존 기간(Retention) 설정 확인
