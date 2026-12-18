# syntax=docker/dockerfile:1
FROM --platform=$BUILDPLATFORM amazoncorretto:21-jdk AS builder
WORKDIR /build
ENV GRADLE_USER_HOME=/gradle
COPY gradlew build.gradle settings.gradle gradle.properties ./
COPY gradle/wrapper/ gradle/wrapper/
RUN yum install -y findutils && yum clean all && chmod +x gradlew
RUN --mount=type=cache,target=/gradle,sharing=locked \
    ./gradlew --no-daemon -Dorg.gradle.jvmargs=-Xmx1024m --max-workers=2 dependencies

COPY src/ src/
ARG APP_VERSION=1.0.0
ARG SKIP_TESTS=false
RUN --mount=type=cache,target=/gradle,sharing=locked \
    case "$SKIP_TESTS" in \
      false) set -- check bootJar ;; \
      true) set -- bootJar ;; \
      *) exit 2 ;; \
    esac && \
    ./gradlew --no-daemon -Dorg.gradle.jvmargs=-Xmx1024m --max-workers=2 \
      -Pversion="$APP_VERSION" "$@" && \
    cp "build/libs/spring4aws-${APP_VERSION}.jar" /app.jar

FROM amazoncorretto:21-headless
RUN yum install -y shadow-utils curl-minimal && yum clean all && \
    groupadd --gid 10001 appuser && \
    useradd --uid 10001 --gid appuser --no-create-home appuser
WORKDIR /app
COPY --from=builder /app.jar /app/app.jar
USER appuser
ENV SERVER_PORT=8080
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=4s --start-period=60s --retries=3 \
    CMD curl --fail --silent --max-time 3 "http://127.0.0.1:${SERVER_PORT}/actuator/health" >/dev/null || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70.0", "-XX:+UseG1GC", "-jar", "/app/app.jar"]
