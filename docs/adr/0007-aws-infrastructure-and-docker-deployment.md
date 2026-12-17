# ADR-0007: Docker 멀티플랫폼 빌드 및 AWS 인프라(`t4g.small` ASG + ALB + CloudFront/S3 + Valkey)

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 컨테이너 빌드, AWS 인프라 토폴로지, 배포 전략

## 배경 (Context)

`spring4aws`는 로컬 개발(macOS Apple Silicon / x86_64)과 AWS 클라우드 운영 환경 모두에서 일관되게 실행되어야 하며, 다음 운영 요구사항을 가집니다.

- Docker 멀티플랫폼 지원 (`linux/amd64`, `linux/arm64`)
- EC2 인스턴스에서 GitHub 저장소를 `git clone`하고 `.env` 파일을 배치한 뒤 `docker build` 후 컨테이너를 구동하는 단순 배포 흐름
- Graviton 기반 EC2(`t4g.micro` vs `t4g.small`) 2대 Auto Scaling + ALB 연결
- CloudFront를 통한 S3 정적/아바타 파일 서빙
- ElastiCache를 통한 Redis/Valkey 캐시 및 Pub/Sub 연결

## 결정 (Decision)

### 1. Docker 멀티플랫폼 및 빌드 전략
- 멀티스테이지 `Dockerfile`(Builder: `amazoncorretto:21-jdk`, Runtime: `amazoncorretto:21-headless`)을 작성하여 `linux/amd64`와 `linux/arm64` 모두 네이티브로 빌드·실행할 수 있게 합니다. 운영 EC2는 `t4g.small`(Graviton2, `linux/arm64`)이며 이미지는 `linux/arm64` 아치를 네이티브로 제공합니다.
- 컨테이너 실행 시 환경별 설정(DB 접속 정보, Valkey 호스트, S3 버킷, CloudFront 도메인, JWT 시크릿 등)은 `.env` 파일을 통해 주입(`--env-file .env` 또는 `docker compose`)하며 `.env`는 절대 Git에 커밋하지 않습니다.
- 컨테이너 내부 JVM 옵션에 `-XX:MaxRAMPercentage`를 지정해 소형 EC2 메모리 범위 내에서 안정적으로 동작하도록 제어합니다.

### 2. EC2 인스턴스 사양: `t4g.small` 2대 Auto Scaling + ALB
- **`t4g.small` (ARM64 Graviton2, 2 vCPU, 2 GiB RAM)**을 채택합니다.
  - 선정 근거: EC2 내부에서 직접 `docker build`(Gradle 데몬 + `javac` + QueryDSL APT)를 실행해야 하므로, `t4g.micro`(1 GiB RAM)는 빌드 단계에서 OOM(Out of Memory) 실패 위험이 매우 높습니다.
  - 추가 안전장치로 EC2 인스턴스 초기화(User Data) 시 **2 GiB Swap 파일**을 구성하고, Gradle 빌드 시 `--no-daemon`과 메모리 상한(`-Xmx1024m`)을 적용합니다.
- **Auto Scaling Group (ASG)**: 최소 2대 / 희망 2대 / 최대 4대(가용 영역 2개 분산)로 구성하여 무중단·고가용성을 확보합니다.
- **Application Load Balancer (ALB)**:
  - 외부 HTTP/HTTPS(ACM 인증서, HTTP/2 활성화) 트래픽을 받아 Target Group(EC2 2대)으로 분산합니다.
  - Health Check 경로는 Spring Actuator `/actuator/health`를 사용합니다.
  - SSE 장기 연결을 고려해 Idle Timeout을 여유 있게(예: 120~300초) 설정합니다.

### 3. 정적/아바타 스토리지: S3 + CloudFront (OAC)
- 아바타 이미지는 백엔드가 `spring-cloud-aws-starter-s3:4.2.2`를 통해 비공개(Private) S3 버킷에 업로드합니다.
- 브라우저는 S3에 직접 접근하지 않고 **CloudFront + OAC(Origin Access Control)**를 통해 아바타 이미지를 조회합니다.
- S3 객체 키에 UUID 또는 버전 해시를 포함해 CloudFront 캐시 무효화 비용 없이 즉시 새 아바타를 반영할 수 있도록 합니다.

### 4. 캐시 및 실시간 메시지 브로커: ElastiCache for Valkey
- **ElastiCache for Valkey**를 채택합니다.
  - 선정 근거: Redis RESP 프로토콜과 100% 호환되므로 `spring-boot-starter-data-redis`(Lettuce) 설정과 코드를 그대로 사용할 수 있으며, 동일 사양 ElastiCache for Redis 대비 AWS 비용이 약 20%(Serverless 기준 약 33%) 절감됩니다.
- 단일 Valkey 클러스터를 **애플리케이션 캐시**(회원 프로필/아바타 URL 등)와 **SSE 멀티 인스턴스 팬아웃용 Pub/Sub**에 함께 활용합니다.

## 고려한 대안 (Alternatives Considered)

1. **EC2 `t4g.micro` (1 GiB RAM) 직접 빌드**
   - 비용은 저렴하나 Gradle + QueryDSL APT 빌드 및 런타임 동시 운용 시 OOM 위험이 높아 제외. (향후 GitHub Actions + ECR로 빌드를 외부화하여 EC2가 `docker pull`만 수행하게 되면 런타임 전용으로 재검토 가능.)
2. **ElastiCache for Redis**
   - 기능상 동일하지만 Valkey 대비 비용 우위가 없고, AWS가 신규 워크로드에 Valkey를 권장하고 있어 Valkey 채택.
3. **S3 퍼블릭 버킷 직접 서빙**
   - 보안 통제(버킷 퍼블릭 노출), HTTPS 커스텀 도메인, 엣지 캐싱 및 데이터 전송 비용 측면에서 CloudFront + OAC 방식이 우수해 제외.

## 결과 및 트레이드오프 (Consequences)

### 장점
- 로컬(`arm64`/`amd64`)과 AWS Graviton(`arm64`)에서 동일한 `Dockerfile`로 실행됩니다.
- `t4g.small` 2대 + ALB + Valkey + CloudFront/S3 구성으로 비용을 억제하면서도 실제 프로덕션 수준의 수평 확장 아키텍처를 검증할 수 있습니다.
- S3 비공개 유지 및 CloudFront 캐싱으로 아바타 이미지 전송 성능과 보안을 동시에 확보합니다.

### 단점 / 주의사항
- EC2 Auto Scaling에서 새 인스턴스가 부팅될 때 `git clone` + `docker build`를 수행하면 인스턴스 기동(Warm-up) 시간이 길어집니다(수 분 소요). ASG Health Check Grace Period를 충분히 설정하고, 추후 운영 안정화 단계에서는 CI에서 이미지를 미리 빌드해 ECR에 푸시하는 방식으로 개선하는 것을 권장합니다.
- `.env` 파일은 Auto Scaling으로 새로 뜨는 인스턴스에도 일관되게 주입되어야 하므로, User Data에서 AWS Systems Manager Parameter Store 또는 Secrets Manager로부터 `.env`를 생성하는 방식을 권장합니다.

## 참고 자료 (References)

- [AWS 배포 및 인프라 운영 가이드](../deployment-aws.md)
- [ADR-0002: `spring-cloud-aws-starter-s3:4.2.2` 도입 예정](./0002-use-spring-cloud-aws-starter-s3.md)
- [ADR-0006: SSE + Valkey Pub/Sub 실시간 채팅](./0006-realtime-chat-sse-and-valkey-pubsub.md)
