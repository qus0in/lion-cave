package net.likelion.spring4aws.smoke;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@Tag("smoke")
@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("0.2.0 간편 가입 · HttpOnly JWT · 다중 로그인 제한 스모크 테스트")
class AuthFlowSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("가입 → 인증 접근 → 동일 계정 재로그인 시 기존 세션 즉시 만료 → 로그아웃 전 흐름이 동작한다")
    void fullAuthAndSingleSessionRestrictionFlow() throws Exception {
        // 0. Initial GET /signup issues stateless XSRF-TOKEN cookie
        MvcResult signupPageResult = mockMvc.perform(get("/signup").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = signupPageResult.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();

        // 1. Signup using real Double-Submit CSRF cookie + header -> 201 + HttpOnly ACCESS_TOKEN cookie
        MvcResult signupResult = mockMvc.perform(post("/api/auth/signup")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"smoke_lion\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("smoke_lion"))
                .andReturn();

        Cookie firstSessionCookie = signupResult.getResponse().getCookie("ACCESS_TOKEN");
        assertThat(firstSessionCookie).isNotNull();
        assertThat(firstSessionCookie.isHttpOnly()).isTrue();

        // 2. First session accesses protected API & SSR lounge
        mockMvc.perform(get("/api/members/me").cookie(firstSessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("smoke_lion"));

        mockMvc.perform(get("/lounge").cookie(firstSessionCookie).accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("smoke_lion")))
                .andExpect(content().string(containsString("단일 활성 세션 유지 중")));

        // 3. Duplicate login from second device -> issues second cookie and evicts first session
        MvcResult secondLoginResult = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"smoke_lion\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("smoke_lion"))
                .andReturn();

        Cookie secondSessionCookie = secondLoginResult.getResponse().getCookie("ACCESS_TOKEN");
        assertThat(secondSessionCookie).isNotNull();
        assertThat(secondSessionCookie.getValue()).isNotEqualTo(firstSessionCookie.getValue());

        // 4. First session is immediately rejected with DUPLICATE_LOGIN (API) & redirect (SSR)
        mockMvc.perform(get("/api/members/me").cookie(firstSessionCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("DUPLICATE_LOGIN"))
                .andExpect(jsonPath("$.type").value("urn:spring4aws:error:duplicate-login"));

        mockMvc.perform(get("/lounge").cookie(firstSessionCookie).accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?reason=duplicate_login"));

        // 5. Login page renders each session-end notice only for its own reason
        mockMvc.perform(get("/login").param("reason", "duplicate_login").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("다른 기기에서 로그인되어 현재 세션이 종료되었습니다")))
                .andExpect(content().string(not(containsString("로그인 유지 시간이 지나 세션이 종료되었습니다"))));

        mockMvc.perform(get("/login").param("reason", "session_expired").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("로그인 유지 시간이 지나 세션이 종료되었습니다")))
                .andExpect(content().string(not(containsString("다른 기기에서 로그인되어 현재 세션이 종료되었습니다"))));

        mockMvc.perform(get("/login").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("다른 기기에서 로그인되어 현재 세션이 종료되었습니다"))))
                .andExpect(content().string(not(containsString("로그인 유지 시간이 지나 세션이 종료되었습니다"))));

        // 6. Second session remains active, then logs out cleanly
        mockMvc.perform(get("/api/members/me").cookie(secondSessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("smoke_lion"));

        mockMvc.perform(post("/api/auth/logout")
                        .cookie(xsrfCookie, secondSessionCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isNoContent());

        // 7. A logged-out token is an ended session, not a duplicate login
        mockMvc.perform(get("/api/members/me").cookie(secondSessionCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/lounge").cookie(secondSessionCookie).accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?reason=session_expired"));

        // 8. A visitor without any token gets no session-end notice
        mockMvc.perform(get("/lounge").accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}
