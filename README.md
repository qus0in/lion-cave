# 사자굴
> AWS 기반 실시간 채팅 라운지

## 기술 스택

![Amazon Corretto 21](https://img.shields.io/badge/Amazon%20Corretto-21-FF9900?logo=amazonaws&logoColor=white)
![Spring Boot 4.2.0](https://img.shields.io/badge/Spring%20Boot-4.2.0-6DB33F?logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring%20Security-OAuth2%20Resource%20Server%20%2B%20JWT-6DB33F?logo=springsecurity&logoColor=white)
![Spring Data JPA](https://img.shields.io/badge/Spring%20Data%20JPA-QueryDSL%207.7-6DB33F?logo=spring&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-Migration-CC0200?logo=flyway&logoColor=white)
![Thymeleaf](https://img.shields.io/badge/Thymeleaf-SSR-005F0F?logo=thymeleaf&logoColor=white)
![SSE](https://img.shields.io/badge/SSE-EventSource%20%2F%20Fetch-005A9C)
![IndexedDB](https://img.shields.io/badge/IndexedDB-Chat%20Cache-374151)
![Spring Boot Actuator](https://img.shields.io/badge/Actuator-Health-6DB33F?logo=springboot&logoColor=white)
![Spring Cloud AWS](https://img.shields.io/badge/Spring%20Cloud%20AWS-4.2.2-6DB33F?logo=spring&logoColor=white)
![Amazon RDS for MySQL](https://img.shields.io/badge/Amazon%20RDS-MySQL-4479A1?logo=mysql&logoColor=white)
![Valkey](https://img.shields.io/badge/ElastiCache%20for%20Valkey-Cache%20%2F%20Pub%2FSub-DC382D?logo=redis&logoColor=white)
![Amazon S3](https://img.shields.io/badge/Amazon%20S3-Avatar%20Storage-569A31?logo=amazonaws&logoColor=white)
![CloudFront](https://img.shields.io/badge/CloudFront-OAC-232F3E?logo=amazonaws&logoColor=white)

`local`에서는 H2와 인메모리 어댑터로 실행합니다. `prod`에서는 Amazon RDS for MySQL에 회원 정보와 채팅 메시지를 저장합니다. 서버 간에 캐시와 세션 정보를 공유할 때는 Valkey를 사용합니다.

### Spring에서 각 기술이 맡는 역할

- **Spring MVC · Thymeleaf** — 첫 화면은 서버에서 HTML로 렌더링하고 새 메시지는 SSE로 전달합니다.
- **Spring Security · JWT** — HttpOnly 쿠키의 토큰을 검증하고 회원별로 한 세션만 유지합니다.
- **Bouncy Castle** — Spring Security에서 Argon2로 비밀번호를 해싱할 때 쓰는 암호화 라이브러리입니다. 기본 설정은 BCrypt입니다.
- **Spring Data JPA · QueryDSL** — 회원과 메시지를 저장하고 마지막 메시지 ID를 기준으로 이전 대화나 놓친 메시지를 조회합니다.
- **Flyway** — 앱이 시작될 때 아직 적용하지 않은 SQL 마이그레이션을 버전 순서대로 실행합니다.
- **Spring Data Redis · Valkey** — 서버 간에 캐시와 세션을 공유하고 Pub/Sub으로 채팅과 세션 종료 이벤트를 전파합니다.
- **Spring Cloud AWS** — `S3Template`으로 프로필 이미지를 비공개 S3 버킷에 저장하거나 삭제합니다.
- **Spring Boot Actuator** — 로드 밸런서가 `/actuator/health`로 각 서버의 상태를 확인합니다.

## 1. 클라우드 아키텍처

![EC2 Auto Scaling](https://img.shields.io/badge/EC2%20Auto%20Scaling-t4g.small-FF9900?logo=amazonaws&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-amd64%20%2F%20arm64-2496ED?logo=docker&logoColor=white)

```mermaid
flowchart LR
    Browser["브라우저"]

    subgraph AWS["AWS"]
        ALB["내부 Application Load Balancer"]
        subgraph ASG["EC2 Auto Scaling 그룹 · t4g.small 인스턴스 2대"]
            App["Docker · Spring Boot"]
        end
        RDS["Amazon RDS for MySQL<br/>회원 정보 · 채팅 메시지"]
        Valkey["ElastiCache for Valkey<br/>캐시 · 활성 세션 · Pub/Sub"]
        CF["CloudFront<br/>HTTPS · HTTP/2"]
        S3["Amazon S3<br/>아바타 저장용 비공개 버킷"]
        CW["CloudWatch Logs"]
    end

    Browser <-->|"HTTPS"| CF
    CF <-->|"VPC 오리진 · SSR · REST · SSE"| ALB
    ALB <-->|"요청 · 응답 · SSE 스트림"| App
    App <-->|"JPA · QueryDSL"| RDS
    App <-->|"캐시 · 세션 관리 · Pub/Sub"| Valkey
    App -->|"아바타 업로드 · 삭제"| S3
    CF -->|"아바타 조회 · OAC 서명"| S3
    App -.->|"stdout · awslogs"| CW
```

### CloudFront 비용 관리

- **요금제** — 이 구성은 종량제(Pay as you go)를 사용합니다. `/avatars/*`만 캐시하며 로그인, API, SSE는 캐시하지 않습니다. 트래픽에 따라 비용이 달라지므로 [CloudFront 요금](https://aws.amazon.com/cloudfront/pricing/)과 정액제의 포함 사용량을 비교하세요.
- **AWS WAF** — 실습 비용을 줄이기 위해 웹 ACL을 생성하거나 연결하지 않습니다. 콘솔에서 배포를 만들 때도 WAF 보호를 활성화하지 않는 옵션을 선택합니다. 이 경우 WAF의 관리형 규칙과 요청 빈도 제한이 적용되지 않습니다. 공개 서비스에서는 로그인·가입 악용 위험과 [WAF 요금](https://aws.amazon.com/waf/pricing/)을 함께 검토하세요.

## 2. 애플리케이션 아키텍처

Spring MVC가 화면과 API 요청을 받습니다. 유스케이스는 도메인 규칙을 적용하고, 저장소와 메시지 전달 방식은 실행 환경에 맞는 구현체에 맡깁니다.

```mermaid
flowchart TB
    Client["브라우저 · JavaScript · IndexedDB"]
    Security["Spring Security · JWT 인증"]
    subgraph UI["ui · 요청과 응답"]
        Web["웹 컨트롤러 · Thymeleaf"]
        API["API 컨트롤러 · REST / SSE"]
    end
    subgraph Application["app · 유스케이스"]
        Accounts["인증 · 프로필 관리"]
        Chat["메시지 전송 · 이력 조회"]
    end
    subgraph Domain["domain · 비즈니스 규칙"]
        Member["회원 · 아바타 정책"]
        Message["채팅 메시지"]
    end
    subgraph Infra["infra · 운영 환경 구현"]
        Storage["Spring Cloud AWS · S3"]
        Sessions["토큰 발급 · Valkey 세션"]
        DB["Spring Data JPA · QueryDSL"]
        Broker["Valkey Pub/Sub"]
        SSE["SseEmitterRegistry"]
    end
    Client --> Security
    Security --> Web & API
    Web --> Accounts & Chat
    API --> Accounts & Chat
    Accounts --> Member
    Chat --> Message
    Accounts -->|"저장소·인증 포트"| Storage & Sessions
    Accounts -->|"회원 저장소"| DB
    Chat -->|"메시지 저장소"| DB
    Chat -->|"커밋 후 발행"| Broker
    API -->|"스트림 구독"| SSE
    Broker -->|"이벤트 수신"| SSE
    SSE -->|"실시간 알림"| Client
```

- **메시지 전송** — 서버는 메시지를 MySQL에 저장한 뒤 Valkey 채널에 메시지 이벤트를 발행합니다. 이 채널을 구독하는 각 서버는 연결된 브라우저에 SSE로 메시지를 전달합니다.
- **대화 캐시** — 브라우저는 최근 대화를 IndexedDB에 저장합니다.
- **재연결 시 메시지 복구** — SSE 연결이 복구되면 서버는 브라우저가 마지막으로 받은 메시지 ID를 기준으로 놓친 메시지를 다시 보냅니다. 놓친 메시지가 한 페이지를 넘으면 서버가 `resync` 이벤트를 보내고 브라우저가 최신 메시지 목록을 다시 불러옵니다.
- **단일 세션** — 같은 계정으로 다시 로그인하면 서버는 기존 세션의 브라우저에 `session-expired` 이벤트를 보내고 해당 SSE 연결을 닫습니다.

[상세 설계서](docs/architecture.md) · [AWS 배포 가이드](docs/deployment-aws.md) · [실습 정리에서 발생한 공용 IAM 삭제 위험 회고](docs/postmortem-aws-lab-iam.md)
