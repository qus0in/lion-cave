package net.likelion.spring4aws.smoke;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@Tag("smoke")
@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("0.1.0 기반 웹·Actuator·보안 스모크 테스트")
class FoundationWebSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Nested
    @DisplayName("Actuator 헬스체크 엔드포인트")
    class ActuatorHealth {

        @Test
        @DisplayName("GET /actuator/health는 200 UP 상태를 반환한다")
        void healthIsUp() throws Exception {
            mockMvc.perform(get("/actuator/health"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(header().exists("X-Request-Id"));
        }

        @Test
        @DisplayName("허용하지 않은 Actuator 엔드포인트(/actuator/env)는 200으로 노출되지 않는다")
        void envEndpointIsNotExposed() throws Exception {
            mockMvc.perform(get("/actuator/env"))
                    .andExpect(status().is(not(200)));
        }
    }

    @Nested
    @DisplayName("SSR 기본 화면 및 정적 리소스")
    class BaseUi {

        @Test
        @DisplayName("GET /는 Thymeleaf i18n 문구, 0build CDN, favicon.svg를 포함해 렌더링한다")
        void rendersHomePageWithZeroBuildAndMessages() throws Exception {
            mockMvc.perform(get("/"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("함께 모여 가볍게 이야기하는 공간")))
                    .andExpect(content().string(containsString("/dist/css/kit.min.css")))
                    .andExpect(content().string(containsString("/favicon.svg")));
        }

        @Test
        @DisplayName("GET /favicon.svg는 SVG 파비콘을 반환한다")
        void servesSvgFavicon() throws Exception {
            mockMvc.perform(get("/favicon.svg"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("<svg")));
        }
    }

    @Nested
    @DisplayName("미인증 요청 보안 분기 (ProblemDetail vs 로그인 리다이렉트)")
    class UnauthorizedHandling {

        @Test
        @DisplayName("미인증 API 요청(/api/**)은 401 RFC 9457 ProblemDetail을 반환한다")
        void returnsProblemDetailForUnauthenticatedApiRequest() throws Exception {
            mockMvc.perform(get("/api/members/me"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }

        @Test
        @DisplayName("미인증 SSR 보호 경로(/lounge)는 /login으로 리다이렉트한다")
        void redirectsUnauthenticatedWebRequestToLogin() throws Exception {
            mockMvc.perform(get("/lounge").accept(MediaType.TEXT_HTML))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/login"));
        }
    }
}
