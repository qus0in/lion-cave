# 사자굴
> AWS 기반 실시간 채팅 라운지

## 실행 및 검증

Amazon Corretto 21에서 `./gradlew bootRun`을 실행한 뒤 [로컬 사자굴](http://localhost:8080)에 접속합니다. 기본 설정에서는 서버를 재시작하면 회원 정보와 대화가 초기화됩니다.

```bash
./gradlew clean check bootJar
node --test src/test/js/*.test.cjs
docker build -t spring4aws:1.0.0 .
docker run --rm -p 127.0.0.1:8080:8080 -e SPRING_PROFILES_ACTIVE=local spring4aws:1.0.0
```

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

## AWS 배포 아키텍처 (계획)

![EC2 Auto Scaling](https://img.shields.io/badge/EC2%20Auto%20Scaling-t4g.small-FF9900?logo=amazonaws&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-amd64%20%2F%20arm64-2496ED?logo=docker&logoColor=white)

```mermaid
flowchart LR
    Browser["브라우저<br/>Thymeleaf SSR · IndexedDB"]

    subgraph AWS["AWS"]
        ALB["Application Load Balancer<br/>HTTPS · HTTP/2"]
        subgraph ASG["EC2 Auto Scaling 그룹 · t4g.small 인스턴스 2대"]
            App["Docker · Spring Boot<br/>Spring MVC · Security · Actuator"]
        end
        RDS["Amazon RDS for MySQL<br/>회원 정보 · 채팅 메시지"]
        Valkey["ElastiCache for Valkey<br/>캐시 · 활성 세션 · Pub/Sub"]
        CF["CloudFront"]
        S3["Amazon S3<br/>아바타 저장용 비공개 버킷"]
        CW["CloudWatch Logs"]
    end

    Browser <-->|"SSR · REST · SSE"| ALB
    ALB <-->|"요청 · 응답 · SSE 스트림"| App
    App <-->|"JPA · QueryDSL"| RDS
    App <-->|"캐시 · 세션 관리 · Pub/Sub"| Valkey
    App -->|"아바타 업로드 · 삭제"| S3
    Browser -->|"아바타 조회"| CF
    CF -->|"OAC 서명 요청"| S3
    App -.->|"stdout · awslogs"| CW
```

- **메시지 전송** — 서버는 메시지를 MySQL에 저장한 뒤 Valkey 채널에 메시지 이벤트를 발행합니다. 이 채널을 구독하는 각 서버는 연결된 브라우저에 SSE로 메시지를 전달합니다.
- **대화 캐시** — 브라우저는 최근 대화를 IndexedDB에 저장합니다.
- **재연결 시 메시지 복구** — SSE 연결이 복구되면 서버는 브라우저가 마지막으로 받은 메시지 ID를 기준으로 놓친 메시지를 다시 보냅니다. 놓친 메시지가 한 페이지를 넘으면 서버가 `resync` 이벤트를 보내고 브라우저가 최신 메시지 목록을 다시 불러옵니다.
- **단일 세션** — 같은 계정으로 다시 로그인하면 서버는 기존 세션의 브라우저에 `session-expired` 이벤트를 보내고 해당 SSE 연결을 닫습니다.

[애플리케이션 아키텍처](docs/architecture.md) · [AWS 배포 가이드](docs/deployment-aws.md)
