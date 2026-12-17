package net.likelion.spring4aws.infra.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Map;
import net.likelion.spring4aws.domain.error.ErrorCode;
import net.likelion.spring4aws.domain.error.ErrorDescriptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.ProblemDetail;

@DisplayName("ErrorDescriptorResolver 및 ProblemDetailConverter 단위 테스트")
class MessageSourceErrorDescriptorResolverTest {

    private MessageSourceErrorDescriptorResolver resolver;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);
        resolver = new MessageSourceErrorDescriptorResolver(messageSource);
        LocaleContextHolder.setLocale(Locale.KOREAN);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Nested
    @DisplayName("RFC 9457 ProblemDetail 변환 시")
    class ResolveAndConvert {

        @Test
        @DisplayName("ErrorCode의 하이픈 URN, 한국어 메시지 및 확장 속성을 생성한다")
        void resolvesLocalizedMessagesAndHyphenatedUrn() {
            // when
            ErrorDescriptor descriptor = resolver.resolve(ErrorCode.DUPLICATE_LOGIN, "/api/chat/messages");
            ProblemDetail problem = ProblemDetailConverter.toProblemDetail(descriptor);

            // then
            assertThat(problem.getStatus()).isEqualTo(401);
            assertThat(problem.getType().toString()).isEqualTo("urn:spring4aws:error:duplicate-login");
            assertThat(problem.getTitle()).isEqualTo("중복 로그인으로 세션이 만료되었습니다");
            assertThat(problem.getDetail()).contains("다른 기기에서 로그인");
            assertThat(problem.getInstance().toString()).isEqualTo("/api/chat/messages");
            assertThat(problem.getProperties())
                    .containsEntry("code", "DUPLICATE_LOGIN")
                    .containsKey("timestamp")
                    .doesNotContainKey("fieldErrors");
        }

        @Test
        @DisplayName("필드 검증 오류가 있으면 fieldErrors 확장 속성을 포함한다")
        void includesFieldErrorsWhenPresent() {
            // given
            Map<String, String> fieldErrors = Map.of("username", "아이디는 필수입니다.");

            // when
            ErrorDescriptor descriptor = resolver.resolve(
                    ErrorCode.VALIDATION_FAILED,
                    ErrorCode.VALIDATION_FAILED.getDetailKey(),
                    new Object[0],
                    "/api/auth/signup",
                    fieldErrors
            );
            ProblemDetail problem = ProblemDetailConverter.toProblemDetail(descriptor);

            // then
            assertThat(problem.getStatus()).isEqualTo(400);
            assertThat(problem.getProperties()).containsEntry("fieldErrors", fieldErrors);
        }

        @Test
        @DisplayName("요청 URI에 잘못된 문자가 포함되어도 예외를 던지지 않고 instance를 생략한다")
        void ignoresMalformedRequestUriSafely() {
            // when
            ErrorDescriptor descriptor = resolver.resolve(ErrorCode.BAD_REQUEST, "/api/invalid path with spaces");
            ProblemDetail problem = ProblemDetailConverter.toProblemDetail(descriptor);

            // then
            assertThat(problem.getStatus()).isEqualTo(400);
            assertThat(problem.getInstance()).isNull();
        }
    }
}
