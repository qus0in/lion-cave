package net.likelion.spring4aws.smoke;

import static org.hamcrest.Matchers.containsString;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@Tag("smoke")
@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("0.1.1 기반 웹·Actuator·보안·커스텀 에러 스모크 테스트")
class FoundationWebSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Nested
    @DisplayName("Actuator 헬스체크 및 접근 제한")
    class ActuatorHealth {

        @Test
        @DisplayName("GET /actuator/health는 200 UP 상태와 X-Request-Id 헤더를 반환한다")
        void healthIsUp() throws Exception {
            mockMvc.perform(get("/actuator/health"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(header().exists("X-Request-Id"));
        }

        @Test
        @WithMockUser
        @DisplayName("허용하지 않은 Actuator 엔드포인트(/actuator/env)는 인증 사용자에게도 403 ProblemDetail로 차단된다")
        void envEndpointIsDeniedWith403ProblemDetail() throws Exception {
            mockMvc.perform(get("/actuator/env").accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }

    @Nested
    @DisplayName("SSR 기본 화면, 보안 헤더 및 커스텀 404 에러 페이지")
    class BaseUiAndErrorPages {

        @Test
        @DisplayName("GET /는 사자굴 타이틀, Thymeleaf i18n 문구, 0build CDN, CSP/Referrer 헤더를 포함한다")
        void rendersHomePageWithZeroBuildAndSecurityHeaders() throws Exception {
            mockMvc.perform(get("/"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", containsString("cdn.jsdelivr.net")))
                    .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                    .andExpect(content().string(containsString("<title>사자굴 - 트렌드를 잡으려면 사자굴로!</title>")))
                    .andExpect(content().string(containsString("property=\"og:title\" content=\"사자굴 - 트렌드를 잡으려면 사자굴로!\"")))
                    .andExpect(content().string(containsString("property=\"og:description\"")))
                    .andExpect(content().string(containsString("함께 모여 가볍게 이야기하는 공간")))
                    .andExpect(content().string(containsString("/dist/css/kit.min.css")))
                    .andExpect(content().string(containsString("/dist/js/pack/icon.iife.js")))
                    .andExpect(content().string(containsString("<z-icon")))
                    .andExpect(content().string(containsString("/favicon.svg")));
        }

        @Test
        @DisplayName("GET /login 및 /signup은 데드링크 없이 200 HTML을 렌더링한다")
        void rendersLoginAndSignupPages() throws Exception {
            mockMvc.perform(get("/login"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("로그인")));
            mockMvc.perform(get("/signup"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("간편 회원가입")));
        }

        @Test
        @WithMockUser(roles = "USER")
        @DisplayName("인증 사용자가 존재하지 않는 웹 경로에 HTML Accept 요청 시 커스텀 404 에러 페이지(0build 포함)를 렌더링한다")
        void rendersCustom404HtmlPage() throws Exception {
            mockMvc.perform(get("/non-existent-page").accept(MediaType.TEXT_HTML))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                    .andExpect(content().string(containsString("페이지를 찾을 수 없습니다")))
                    .andExpect(content().string(containsString("/dist/css/kit.min.css")));
        }

        @Test
        @WithMockUser(roles = "USER")
        @DisplayName("인증 사용자가 존재하지 않는 경로에 JSON Accept 요청 시 404 ProblemDetail을 반환한다")
        void returns404ProblemDetailForJsonAccept() throws Exception {
            mockMvc.perform(get("/non-existent-resource").accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"));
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
