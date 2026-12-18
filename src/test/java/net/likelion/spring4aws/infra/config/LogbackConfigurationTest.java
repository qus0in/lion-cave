package net.likelion.spring4aws.infra.config;

import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.logging.LoggingInitializationContext;
import org.springframework.boot.logging.logback.LogbackLoggingSystem;
import org.springframework.mock.env.MockEnvironment;

@Tag("regression")
@DisplayName("logback-spring.xml 프로필별 설정 회귀 테스트")
class LogbackConfigurationTest {

    private static final String CONFIG_LOCATION = "classpath:logback-spring.xml";

    private final LogbackLoggingSystem loggingSystem = new LogbackLoggingSystem(getClass().getClassLoader());

    @AfterEach
    void restoreLocalLogging() {
        initialize("local");
    }

    /**
     * Spring Boot aborts startup on any Logback configuration error, so a pattern that only one profile
     * uses (the prod single-line layout) can break that profile without any other test noticing.
     */
    @ParameterizedTest
    @ValueSource(strings = {"local", "prod"})
    @DisplayName("각 프로필의 로그 설정이 오류 없이 초기화된다")
    void initializesWithoutConfigurationError(String profile) {
        assertThatCode(() -> initialize(profile)).doesNotThrowAnyException();
    }

    private void initialize(String profile) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        loggingSystem.cleanUp();
        loggingSystem.beforeInitialize();
        loggingSystem.initialize(new LoggingInitializationContext(environment), CONFIG_LOCATION, null);
    }
}
