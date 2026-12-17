package net.likelion.spring4aws.ui.advice;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

@Tag("regression")
@DisplayName("ApiExceptionHandler 단위·회귀 테스트")
class ApiExceptionHandlerTest {

    private ApiExceptionHandler handler;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);
        handler = new ApiExceptionHandler(new ProblemDetailFactory(messageSource));
        LocaleContextHolder.setLocale(Locale.KOREAN);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("BusinessException 발생 시 application/problem+json과 도메인 상태 코드를 반환한다")
    void returnsProblemDetailForBusinessException() {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/signup");
        BusinessException exception = new BusinessException(ErrorCode.CONFLICT);

        // when
        ResponseEntity<ProblemDetail> response = handler.handleBusinessException(exception, request);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getProperties()).containsEntry("code", "CONFLICT");
    }

    @Test
    @DisplayName("처리되지 않은 예외 발생 시 내부 민감 메시지를 노출하지 않고 500 ProblemDetail을 반환한다")
    void masksInternalExceptionMessage() {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/members/me");
        RuntimeException sensitive = new RuntimeException("jdbc:mysql://secret-host/db failed");

        // when
        ResponseEntity<ProblemDetail> response = handler.handleUnexpected(sensitive, request);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDetail()).doesNotContain("secret-host");
        assertThat(response.getBody().getProperties()).containsEntry("code", "INTERNAL_ERROR");
    }
}
