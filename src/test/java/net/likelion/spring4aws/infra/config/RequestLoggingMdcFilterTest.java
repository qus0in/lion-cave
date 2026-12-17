package net.likelion.spring4aws.infra.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@Tag("regression")
@DisplayName("RequestLoggingMdcFilter 회귀 테스트")
class RequestLoggingMdcFilterTest {

    private final RequestLoggingMdcFilter filter = new RequestLoggingMdcFilter();

    @Nested
    @DisplayName("X-Request-Id 헤더 처리 및 MDC 정리 시")
    class RequestIdHandling {

        @Test
        @DisplayName("안전한 X-Request-Id 헤더를 MDC와 응답 헤더에 유지하고 종료 후 MDC를 비운다")
        void preservesSafeRequestIdAndClearsMdc() throws Exception {
            // given
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
            request.addHeader(RequestLoggingMdcFilter.REQUEST_ID_HEADER, "req-2026_01.ok");
            MockHttpServletResponse response = new MockHttpServletResponse();
            AtomicReference<String> capturedInChain = new AtomicReference<>();

            FilterChain chain = (req, res) -> capturedInChain.set(MDC.get(RequestLoggingMdcFilter.MDC_REQUEST_ID_KEY));

            // when
            filter.doFilter(request, response, chain);

            // then
            assertThat(capturedInChain.get()).isEqualTo("req-2026_01.ok");
            assertThat(response.getHeader(RequestLoggingMdcFilter.REQUEST_ID_HEADER)).isEqualTo("req-2026_01.ok");
            assertThat(MDC.get(RequestLoggingMdcFilter.MDC_REQUEST_ID_KEY)).isNull();
        }

        @Test
        @DisplayName("CRLF 로그 인젝션 문자열이 들어오면 무시하고 안전한 전체 UUID를 발급한다")
        void rejectsLogInjectionHeaderAndGeneratesUuid() throws Exception {
            // given
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
            request.addHeader(RequestLoggingMdcFilter.REQUEST_ID_HEADER, "evil\r\nlevel=ERROR forged");
            MockHttpServletResponse response = new MockHttpServletResponse();
            AtomicReference<String> capturedInChain = new AtomicReference<>();

            FilterChain chain = (req, res) -> capturedInChain.set(MDC.get(RequestLoggingMdcFilter.MDC_REQUEST_ID_KEY));

            // when
            filter.doFilter(request, response, chain);

            // then
            assertThat(capturedInChain.get())
                    .matches("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");
            assertThat(response.getHeader(RequestLoggingMdcFilter.REQUEST_ID_HEADER))
                    .isEqualTo(capturedInChain.get());
            assertThat(MDC.get(RequestLoggingMdcFilter.MDC_REQUEST_ID_KEY)).isNull();
        }
    }
}
