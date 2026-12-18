# Docker 멀티플랫폼 및 AWS 배포 · 운영 가이드

본 문서는 `spring4aws`의 **Docker 멀티플랫폼 빌드(`linux/amd64`, `linux/arm64`)**, `.env` 기반 설정 주입, 그리고 **EC2 `t4g.small` 2대 Auto Scaling + ALB + CloudFront/S3 + ElastiCache(Valkey)** 운영 배포 청사진을 정리합니다.

---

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

### 3.2 EC2 배포와 롤백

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

### 3.3 Auto Scaling Group & ALB 설정 포인트

- **ASG**: 2개 가용 영역(AZ)에 분산, `Min=2 / Desired=2 / Max=4`.
- **ALB Listener**: HTTPS(443, ACM 인증서, **HTTP/2 활성화** — 브라우저 SSE 동시 연결 제한 완화) + HTTP(80 → 443 리다이렉트).
- **Target Group**:
  - Protocol/Port: `HTTP : 8080`
  - Health Check Path: `/actuator/health` (Actuator는 `health` 엔드포인트만 노출, `prod`에서 `show-details=never`, 프로브 활성화: [ADR-0012](./adr/0012-observability-actuator-logback-and-di-convention.md))
  - Deregistration Delay: 30~60초 (배포 시 기존 연결 정리)
- **컨테이너 로깅**: `logback-spring.xml`(`prod` 프로파일)에서 `stdout` 단일 라인 구조화 포맷으로 출력하고, Docker 내장 **`awslogs` 로깅 드라이버**(`mode=non-blocking`)를 통해 추가 에이전트 메모리 부담 없이 CloudWatch Logs(`/spring4aws/prod/app`)로 전송합니다.
- **ALB Idle Timeout**: 기본 60초 대신 **120~300초**로 상향하고, 서버는 25~30초마다 SSE Heartbeat 이벤트를 전송해 연결이 끊어지지 않게 유지합니다.
- **보안 그룹 & `X-Forwarded-*` 전제조건**: 애플리케이션이 `server.forward-headers-strategy=framework`를 사용하므로, EC2 인스턴스의 `8080` 포트는 **반드시 ALB 보안 그룹으로부터의 인바운드만 허용**해야 합니다(퍼블릭 직접 접근 차단으로 `X-Forwarded-For`/`Proto` 스푸핑 방지).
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
- **네트워크**: EC2와 동일 VPC 내 프라이빗 서브넷 배치, 보안 그룹은 EC2 보안 그룹의 TCP `6379` 인바운드만 허용.
- **용도**:
  1. Spring Cache (`@Cacheable` / `@CacheEvict`: 회원 프로필 및 아바타 URL 캐싱)
  2. 실시간 채팅 Pub/Sub (`chat:lounge` 채널 — EC2 2대 간 SSE 메시지 팬아웃)
  3. 다중 로그인 제한용 단일 활성 세션 저장(`auth:active-session:{memberId}`) 및 기존 SSE 강제 종료 Pub/Sub(`auth:session-evicted`)

---

## 6. 배포 후 스모크 검증 체크리스트

통합/E2E 자동 테스트를 생략하는 대신([ADR-0008](./adr/0008-testing-strategy-tdd-bdd-unit-regression-smoke.md)), AWS 배포 직후 아래 항목을 반드시 확인합니다.

- [ ] ALB Target Group 내 EC2 2대 모두 `/actuator/health` `Healthy` 상태 확인
- [ ] `username`/`password` 신규 가입 및 로그인 후 `ACCESS_TOKEN` 쿠키(`HttpOnly`, `Secure`, `SameSite=Lax`) 발급 확인
- [ ] 아바타 이미지 업로드 후 S3 객체 생성 및 CloudFront URL로 이미지 정상 표시 확인
- [ ] 브라우저 2개 세션에서 공용 라운지 메시지 전송 시 양쪽(서로 다른 EC2 경유 포함) 실시간 수신 확인
- [ ] 동일 계정으로 다른 브라우저/시크릿 창에서 재로그인 시 기존 세션의 SSE 스트림 즉시 종료 및 기존 세션 API/페이지 접근 차단 확인
- [ ] 90초 이상 유휴 상태에서 SSE Heartbeat 유지 및 연결 끊김 없음 확인
- [ ] CloudWatch Logs(`/spring4aws/prod/app`)에서 EC2 2대의 애플리케이션 로그 스트림 정상 수신 및 보존 기간(Retention) 설정 확인
