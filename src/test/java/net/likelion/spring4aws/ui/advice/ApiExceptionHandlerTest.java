package net.likelion.spring4aws.ui.advice;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import net.likelion.spring4aws.infra.web.MessageSourceErrorDescriptorResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;
import org.springframework.web.server.ResponseStatusException;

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
        handler = new ApiExceptionHandler(new MessageSourceErrorDescriptorResolver(messageSource));
        LocaleContextHolder.setLocale(Locale.KOREAN);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("BusinessException 발생 시 application/problem+json과 도메인 상태 코드를 반환한다")
    void returnsProblemDetailForBusinessException() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/signup");
        BusinessException exception = new BusinessException(ErrorCode.CONFLICT);

        ResponseEntity<ProblemDetail> response = handler.handleBusinessException(exception, request);

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getProperties()).containsEntry("code", "CONFLICT");
    }

    @Test
    @DisplayName("클라이언트가 먼저 끊은 비동기 응답은 미처리 예외(500)가 아닌 전용 핸들러가 본문 없이 처리한다")
    void routesClientDisconnectAwayFromUnexpectedHandler() {
        ExceptionHandlerMethodResolver resolver = new ExceptionHandlerMethodResolver(ApiExceptionHandler.class);

        assertThat(resolver.resolveMethod(new AsyncRequestNotUsableException("client disconnected")))
                .isNotNull()
                .satisfies(method -> {
                    assertThat(method.getName()).isEqualTo("handleClientDisconnect");
                    assertThat(method.getReturnType()).isEqualTo(void.class);
                });
        assertThat(resolver.resolveMethod(new IllegalStateException("bug")))
                .isNotNull()
                .satisfies(method -> assertThat(method.getName()).isEqualTo("handleUnexpected"));
    }

    @Test
    @DisplayName("지원하지 않는 HTTP 메서드는 500이 아닌 405 ProblemDetail을 반환한다")
    void returns405ForUnsupportedMethod() {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/chat/messages");
        HttpRequestMethodNotSupportedException exception = new HttpRequestMethodNotSupportedException("PATCH");

        ResponseEntity<ProblemDetail> response = handler.handleMethodNotAllowed(exception, request);

        assertThat(response.getStatusCode().value()).isEqualTo(405);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getProperties()).containsEntry("code", "METHOD_NOT_ALLOWED");
    }

    @Test
    @DisplayName("지원하지 않는 Content-Type은 415 ProblemDetail을 반환한다")
    void returns415ForUnsupportedMediaType() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        HttpMediaTypeNotSupportedException exception = new HttpMediaTypeNotSupportedException("text/plain");

        ResponseEntity<ProblemDetail> response = handler.handleUnsupportedMediaType(exception, request);

        assertThat(response.getStatusCode().value()).isEqualTo(415);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getProperties()).containsEntry("code", "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    @DisplayName("ResponseStatusException은 매핑된 상태 코드의 ProblemDetail을 반환한다")
    void mapsResponseStatusException() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items/1");
        ResponseStatusException exception = new ResponseStatusException(HttpStatus.NOT_FOUND);

        ResponseEntity<ProblemDetail> response = handler.handleResponseStatus(exception, request);

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getProperties()).containsEntry("code", "NOT_FOUND");
    }

    @Test
    @DisplayName("처리되지 않은 예외 발생 시 내부 민감 메시지를 노출하지 않고 500 ProblemDetail을 반환한다")
    void masksInternalExceptionMessage() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/members/me");
        RuntimeException sensitive = new RuntimeException("jdbc:mysql://secret-host/db failed");

        ResponseEntity<ProblemDetail> response = handler.handleUnexpected(sensitive, request);

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDetail()).doesNotContain("secret-host");
        assertThat(response.getBody().getProperties()).containsEntry("code", "INTERNAL_ERROR");
    }
}
