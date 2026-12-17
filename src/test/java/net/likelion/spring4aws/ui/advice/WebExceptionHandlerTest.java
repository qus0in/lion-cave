package net.likelion.spring4aws.ui.advice;

import static org.assertj.core.api.Assertions.assertThat;

import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;

@Tag("regression")
@DisplayName("WebExceptionHandler 회귀 테스트")
class WebExceptionHandlerTest {

    private static final String DIST_URL = "https://cdn.jsdelivr.net/gh/0builddotdev/0build@0.8.14/dist";

    private final WebExceptionHandler handler = new WebExceptionHandler(() -> DIST_URL);

    @Test
    @DisplayName("404 BusinessException 처리 시 error/404 뷰와 zeroBuildDistBaseUrl 모델을 채운다")
    void renders404ViewWithUiAssetUrl() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/missing");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Model model = new ConcurrentModel();

        String viewName = handler.handleBusinessException(new BusinessException(ErrorCode.NOT_FOUND), request, response, model);

        assertThat(viewName).isEqualTo("error/404");
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(model.getAttribute("zeroBuildDistBaseUrl")).isEqualTo(DIST_URL);
    }

    @Test
    @DisplayName("예기치 않은 웹 예외 발생 시 500 상태와 error/500 뷰, zeroBuildDistBaseUrl을 반환한다")
    void renders500ViewWithUiAssetUrl() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/boom");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Model model = new ConcurrentModel();

        String viewName = handler.handleUnexpected(new IllegalStateException("internal"), request, response, model);

        assertThat(viewName).isEqualTo("error/500");
        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(model.getAttribute("zeroBuildDistBaseUrl")).isEqualTo(DIST_URL);
    }
}
