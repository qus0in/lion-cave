package net.likelion.spring4aws.ui.advice;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Map;
import net.likelion.spring4aws.domain.error.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.ProblemDetail;

@DisplayName("ProblemDetailFactory 단위 테스트")
class ProblemDetailFactoryTest {

    private ProblemDetailFactory factory;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);
        factory = new ProblemDetailFactory(messageSource);
        LocaleContextHolder.setLocale(Locale.KOREAN);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Nested
    @DisplayName("RFC 9457 ProblemDetail 생성 시")
    class CreateProblemDetail {

        @Test
        @DisplayName("ErrorCode에 대응하는 한국어 메시지 번들과 확장 필드를 채운다")
        void resolvesLocalizedMessagesAndProperties() {
            // when
            ProblemDetail problem = factory.create(ErrorCode.DUPLICATE_LOGIN, "/api/chat/messages");

            // then
            assertThat(problem.getStatus()).isEqualTo(401);
            assertThat(problem.getType().toString()).isEqualTo("urn:spring4aws:error:duplicate_login");
            assertThat(problem.getTitle()).isEqualTo("중복 로그인으로 세션이 만료되었습니다");
            assertThat(problem.getDetail()).contains("다른 기기에서 로그인");
            assertThat(problem.getInstance().toString()).isEqualTo("/api/chat/messages");
            assertThat(problem.getProperties())
                    .containsEntry("code", "DUPLICATE_LOGIN")
                    .containsKey("timestamp")
                    .doesNotContainKey("fieldErrors");
        }

        @Test
        @DisplayName("필드 검증 오류가 전달되면 fieldErrors 확장 속성을 포함한다")
        void includesFieldErrorsWhenPresent() {
            // given
            Map<String, String> fieldErrors = Map.of("username", "아이디는 필수입니다.");

            // when
            ProblemDetail problem = factory.create(
                    ErrorCode.VALIDATION_FAILED,
                    ErrorCode.VALIDATION_FAILED.getDetailKey(),
                    new Object[0],
                    "/api/auth/signup",
                    fieldErrors
            );

            // then
            assertThat(problem.getStatus()).isEqualTo(400);
            assertThat(problem.getProperties()).containsEntry("fieldErrors", fieldErrors);
        }
    }
}
