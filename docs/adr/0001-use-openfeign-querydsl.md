# ADR-0001: 동적 JPA 쿼리 처리를 위해 OpenFeign QueryDSL 도입 예정

- **상태**: Accepted (도입 예정)
- **작성일**: 2026-12-17
- **대상 영역**: 데이터 접근 계층 (JPA / 동적 검색·조회 쿼리)
- **대상 아티팩트**: `io.github.openfeign.querydsl:querydsl-jpa`, `io.github.openfeign.querydsl:querydsl-apt`

## 배경 (Context)

`spring4aws` 프로젝트는 Spring Boot `4.2.0` (`spring-boot-starter-data-jpa`, Amazon Corretto 21, Gradle) 기반으로 구성되어 있습니다.
향후 검색 필터, 정렬, 페이징, 복합 조건 조회 등 복잡한 동적 쿼리 요구사항이 발생할 예정입니다.

기존 공식 QueryDSL(`com.querydsl`)은 사실상 유지보수가 중단되어 최신 Jakarta EE / Hibernate / Spring Boot 4 환경 호환성과 보안 취약점(예: CVE-2024-49203) 대응에 한계가 있습니다.

## 결정 (Decision)

동적 JPA 쿼리 작성 도구로 OpenFeign 커뮤니티에서 활발히 유지보수하고 있는 포크인 **OpenFeign QueryDSL** (`io.github.openfeign.querydsl`)을 도입할 예정입니다.

- 기존 `com.querydsl` 대신 `io.github.openfeign.querydsl` 그룹 ID를 사용합니다.
- 별도의 서드파티 Gradle 플러그인 없이 Gradle 표준 `annotationProcessor` 설정으로 Q-Class를 생성합니다.
- 실제 도입 시점에 Spring Boot `4.2.0` 및 Hibernate 버전과 호환되는 최신 안정 버전(7.x 이상)을 선정하여 고정합니다.

## 고려한 대안 (Alternatives Considered)

1. **기존 QueryDSL (`com.querydsl`)**
   - 유지보수 중단 및 보안 이슈 대응 지연, 최신 Jakarta/Hibernate 호환성 리스크로 제외.
2. **Spring Data JPA `Specification` / JPA Criteria API**
   - 추가 의존성 없이 사용 가능하나, 코드 가독성이 낮고 동적 조인·프로젝션 작성 시 유지보수 비용이 커서 제외.
3. **JPQL / Native Query 문자열 직접 작성**
   - 컴파일 타임 타입 안전성이 없고 동적 조건 조합이 번거로워 제외.
4. **jOOQ**
   - SQL 중심 접근으로 강력하지만, 현재 프로젝트가 JPA 엔티티 중심으로 설계되어 있어 코드 생성 파이프라인 및 학습 비용 대비 과도하여 제외.

## 예상 적용 방식 (Planned Integration)

추후 `build.gradle` 반영 시 아래와 같은 형태로 구성할 예정입니다(버전은 도입 시 확정).

```groovy
dependencies {
    implementation 'io.github.openfeign.querydsl:querydsl-jpa:<version>'
    annotationProcessor 'io.github.openfeign.querydsl:querydsl-apt:<version>:jpa'
    annotationProcessor 'jakarta.persistence:jakarta.persistence-api'
    annotationProcessor 'jakarta.annotation:jakarta.annotation-api'
}
```

- `JPAQueryFactory` 빈을 설정 클래스로 등록하고, 커스텀 Repository 구현체에서 주입받아 사용합니다.
- 생성된 Q-Class 디렉터리(`build/generated/sources/annotationProcessor/...`)는 Git 추적에서 제외합니다.

## 결과 및 트레이드오프 (Consequences)

### 장점
- 컴파일 타임에 문법 오류 및 타입 불일치를 검증할 수 있습니다.
- 기존 QueryDSL DSL 문법을 그대로 유지하면서도 Jakarta EE 및 최신 Spring Boot/Hibernate 환경과 보안 패치를 지속적으로 지원받을 수 있습니다.
- 조건 재사용(`BooleanExpression`)을 통해 복잡한 검색 로직의 가독성과 테스트 용이성이 향상됩니다.

### 단점 / 주의사항
- 빌드 시 APT(Annotation Processing) 단계가 추가되어 컴파일 시간이 소폭 증가합니다.
- Lombok(`annotationProcessor 'org.projectlombok:lombok'`)과 함께 사용하므로 Gradle 어노테이션 프로세서 호환성 및 IDE 빌드 설정을 도입 시 검증해야 합니다.

## 참고 자료 (References)

- [OpenFeign QueryDSL GitHub Repository](https://github.com/OpenFeign/querydsl)
- [Maven Central - `io.github.openfeign.querydsl`](https://mvnrepository.com/artifact/io.github.openfeign.querydsl)
