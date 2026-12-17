# 사자굴
> AWS 클라우드 기반 동시채팅

![Amazon Corretto 21](https://img.shields.io/badge/Amazon%20Corretto-21-FF9900?logo=amazonaws&logoColor=white)
![Spring Boot 4.2.0](https://img.shields.io/badge/Spring%20Boot-4.2.0-6DB33F?logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring%20Security-OAuth2%20Resource%20Server-6DB33F?logo=springsecurity&logoColor=white)
![Spring Data JPA](https://img.shields.io/badge/Spring%20Data%20JPA-QueryDSL-6DB33F?logo=spring&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-Migration-CC0200?logo=flyway&logoColor=white)
![Thymeleaf](https://img.shields.io/badge/Thymeleaf-SSR-005F0F?logo=thymeleaf&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-RDS-4479A1?logo=mysql&logoColor=white)
![Valkey](https://img.shields.io/badge/ElastiCache%20for%20Valkey-Cache%20%2F%20PubSub-DC382D?logo=redis&logoColor=white)
![AWS S3](https://img.shields.io/badge/Amazon%20S3-Avatar%20Storage-569A31?logo=amazonaws&logoColor=white)
![CloudFront](https://img.shields.io/badge/CloudFront-OAC-232F3E?logo=amazonaws&logoColor=white)
![EC2 ASG](https://img.shields.io/badge/EC2%20%EC%9E%90%EB%8F%99%20%ED%99%95%EC%9E%A5%20%EA%B5%AC%EB%8B%A8-FF9900?logo=amazonaws&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-%EB%A9%80%ED%8B%B0%ED%94%8C%EB%9E%AB%ED%8F%BC-2496ED?logo=docker&logoColor=white)

```mermaid
flowchart LR
    Browser["브라우저<br/>(Thymeleaf + SSE)"]

    subgraph AWS["AWS"]
        ALB["Application Load Balancer<br/>(HTTPS / HTTP2)"]
        EC2A["EC2 t4g.small #1<br/>(Docker · Spring Boot)"]
        EC2B["EC2 t4g.small #2<br/>(Docker · Spring Boot)"]
        CF["CloudFront<br/>(OAC)"]
        S3["Amazon S3<br/>(비공개 아바타 버킷)"]
        VALKEY["ElastiCache for Valkey<br/>(캐시 · Pub/Sub · 세션)"]
        RDS["Amazon RDS · MySQL<br/>(Flyway)"]
        CW["CloudWatch Logs<br/>(awslogs)"]
    end

    Browser -->|"SSR / REST / SSE"| ALB
    ALB --> EC2A
    ALB --> EC2B
    Browser -->|"아바타 이미지 GET"| CF
    CF -->|"OAC 서명 Fetch"| S3
    EC2A -->|"S3 PutObject"| S3
    EC2B -->|"S3 PutObject"| S3
    EC2A --> RDS
    EC2B --> RDS
    EC2A <-->|"캐시 · 채팅 Pub/Sub · 단일 세션"| VALKEY
    EC2B <-->|"캐시 · 채팅 Pub/Sub · 단일 세션"| VALKEY
    EC2A -.->|"stdout 로그"| CW
    EC2B -.->|"stdout 로그"| CW
```
