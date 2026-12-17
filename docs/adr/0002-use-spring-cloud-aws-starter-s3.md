# ADR-0002: AWS S3 연동을 위해 `spring-cloud-aws-starter-s3` 4.2.2 도입 예정

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 파일 스토리지 / AWS S3 연동
- **대상 아티팩트**: `io.awspring.cloud:spring-cloud-aws-starter-s3:4.2.2`

## 배경 (Context)

`spring4aws` 프로젝트는 Spring Boot `4.2.0` 기반의 AWS 연계 애플리케이션으로, 이미지·문서 등 정적/사용자 업로드 파일 저장을 위해 Amazon S3 연동이 필요합니다.

AWS SDK for Java v2(`software.amazon.awssdk:s3`)를 직접 구성할 수도 있지만, 자격 증명(Credentials), 리전(Region), Presigned URL 생성, `S3Template` 추상화, Spring `Resource` 통합, 테스트용 엔드포인트(LocalStack 등) 설정을 일관된 Spring Boot 자동 구성 방식으로 관리할 필요가 있습니다.

## 결정 (Decision)

Spring Boot 4.x 생태계와 호환되는 **Spring Cloud AWS S3 Starter `4.2.2`** (`io.awspring.cloud:spring-cloud-aws-starter-s3:4.2.2`)를 도입할 예정입니다.

- `spring-cloud-aws-starter-s3:4.2.2`를 통해 Spring Boot 자동 구성(Auto-configuration)과 `S3Template` / `S3Client` / `S3Presigner` 빈을 활용합니다.
- 추후 S3 외 다른 AWS 서비스(SQS, Secrets Manager, SES 등)로 확장할 경우 동일 버전의 BOM(`io.awspring.cloud:spring-cloud-aws-dependencies:4.2.2`) 도입을 함께 검토합니다.

## 고려한 대안 (Alternatives Considered)

1. **AWS SDK for Java v2 (`software.amazon.awssdk:s3`) 직접 사용**
   - 세밀한 제어가 가능하나, `S3Client`/`S3Presigner` 빈 구성, 프로퍼티 바인딩, `S3Template` 수준의 편의 기능 및 리소스 추상화를 직접 작성해야 하므로 보일러플레이트가 증가합니다.
2. **Spring Cloud AWS 3.x 사용**
   - Spring Boot 3.x 대상 릴리스 라인으로, 현재 프로젝트의 Spring Boot `4.2.0`과 호환되지 않아 제외.
3. **로컬 파일 시스템 저장**
   - 다중 인스턴스/클라우드 배포 환경에서 파일 공유 및 내구성 확보가 어려워 제외(로컬 개발 프로파일에서의 대체 전략은 별도 검토).

## 예상 적용 방식 (Planned Integration)

추후 `build.gradle`에 아래와 같이 의존성을 추가할 예정입니다.

```groovy
dependencies {
    implementation 'io.awspring.cloud:spring-cloud-aws-starter-s3:4.2.2'
}
```

- `application.properties` (또는 프로파일별 설정)에 `spring.cloud.aws.region.static`, `spring.cloud.aws.credentials.*` 및 커스텀 버킷 설정을 구성합니다.
- 운영 환경에서는 정적 액세스 키 대신 IAM Role(IRSA / EC2 Instance Profile 등) 기본 자격 증명 체인을 우선 사용합니다.
- 로컬/테스트 환경에서는 프로파일 분리 또는 LocalStack 엔드포인트 오버라이드(`spring.cloud.aws.s3.endpoint`)를 검토합니다.

## 결과 및 트레이드오프 (Consequences)

### 장점
- Spring Boot 4 자동 구성과 표준 프로퍼티 체계(`spring.cloud.aws.*`)로 S3 연동을 간결하게 구성할 수 있습니다.
- `S3Template`, `ResourceLoader`(`s3://...`), Presigned URL 지원 등 고수준 추상화를 바로 활용할 수 있으면서, 필요 시 하위 `S3Client`에도 직접 접근할 수 있습니다.
- AWS SDK v2 기반으로 동작하여 최신 AWS 기능과 보안 업데이트를 따릅니다.

### 단점 / 주의사항
- Spring Boot `4.2.0`과의 마이너 버전 간 세부 호환성(자동 구성 클래스, 전이 의존성 충돌 여부)은 실제 의존성 추가 시 통합 테스트로 반드시 검증해야 합니다.
- 추후 Spring Cloud AWS 상위 패치 릴리스가 나올 경우 버전 업그레이드 관리가 필요합니다.

## 참고 자료 (References)

- [Maven Repository - `io.awspring.cloud:spring-cloud-aws-starter-s3:4.2.2`](https://mvnrepository.com/artifact/io.awspring.cloud/spring-cloud-aws-starter-s3/4.2.2)
- [Spring Cloud AWS 공식 문서](https://docs.awspring.io/spring-cloud-aws/docs/current/reference/html/index.html)
