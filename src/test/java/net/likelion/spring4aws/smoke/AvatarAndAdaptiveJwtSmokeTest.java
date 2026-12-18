package net.likelion.spring4aws.smoke;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Tag("smoke")
@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("0.3.0 아바타 업로드 · 로컬 서빙 · 다크모드 · 유동 Bearer JWT 스모크 테스트")
class AvatarAndAdaptiveJwtSmokeTest {

    private static final byte[] VALID_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Nested
    @DisplayName("쿠키 허용 모드 아바타 업로드·서빙·초기화 및 테마 스크립트")
    class CookieModeAvatarFlow {

        @Test
        @DisplayName("쿠키 모드 가입 시 JSON에 accessToken을 노출하지 않고 아바타 업로드·서빙·초기화가 동작한다")
        void uploadsServesAndResetsAvatarInCookieMode() throws Exception {
            MvcResult signupPage = mockMvc.perform(get("/signup").accept(MediaType.TEXT_HTML))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("/js/theme-init.js")))
                    .andExpect(content().string(containsString("data-theme-toggle")))
                    .andReturn();
            Cookie xsrf = signupPage.getResponse().getCookie("XSRF-TOKEN");
            assertThat(xsrf).isNotNull();

            // Signup in default cookie mode -> accessToken MUST NOT be present in JSON body
            MvcResult signupResult = mockMvc.perform(post("/api/auth/signup")
                            .cookie(xsrf)
                            .header("X-XSRF-TOKEN", xsrf.getValue())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"avatar_lion\",\"password\":\"password123\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.accessToken").doesNotExist())
                    .andReturn();
            Cookie authCookie = signupResult.getResponse().getCookie("ACCESS_TOKEN");
            assertThat(authCookie).isNotNull();

            mockMvc.perform(get("/lounge").cookie(authCookie).accept(MediaType.TEXT_HTML))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("href=\"/profile\"")));

            // Upload valid PNG avatar
            MockMultipartFile pngFile = new MockMultipartFile("file", "lion.png", "image/png", VALID_PNG);
            MvcResult uploadResult = mockMvc.perform(multipart("/api/members/me/avatar")
                            .file(pngFile)
                            .cookie(xsrf, authCookie)
                            .header("X-XSRF-TOKEN", xsrf.getValue()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.avatarUrl").value(containsString("/local-storage/avatars/")))
                    .andReturn();

            JsonNode uploadedJson = objectMapper.readTree(uploadResult.getResponse().getContentAsString());
            String avatarUrl = uploadedJson.get("avatarUrl").asString();

            // Serve uploaded image from local in-memory storage
            mockMvc.perform(get(avatarUrl))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.IMAGE_PNG))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("immutable")));

            // Profile SSR page renders the updated avatar URL
            mockMvc.perform(get("/profile").cookie(authCookie).accept(MediaType.TEXT_HTML))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(avatarUrl)))
                    .andExpect(content().string(containsString("aria-current=\"page\"")))
                    .andExpect(content().string(containsString("href=\"/lounge\"")))
                    .andExpect(content().string(containsString("data-upload-endpoint=\"/api/members/me/avatar\"")));

            // Reject spoofed file
            MockMultipartFile fakePng = new MockMultipartFile(
                    "file", "fake.png", "image/png", "not-a-png".getBytes(StandardCharsets.UTF_8));
            mockMvc.perform(multipart("/api/members/me/avatar")
                            .file(fakePng)
                            .cookie(xsrf, authCookie)
                            .header("X-XSRF-TOKEN", xsrf.getValue()))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

            // Reset avatar -> clears DB and deletes old in-memory object
            mockMvc.perform(delete("/api/members/me/avatar")
                            .cookie(xsrf, authCookie)
                            .header("X-XSRF-TOKEN", xsrf.getValue()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.avatarUrl").value(nullValue()));

            mockMvc.perform(get(avatarUrl)).andExpect(status().isNotFound());
            mockMvc.perform(get("/profile").cookie(authCookie).accept(MediaType.TEXT_HTML))
                    .andExpect(status().isOk())
                    .andExpect(content().string(not(containsString(avatarUrl))));
        }
    }

    @Nested
    @DisplayName("쿠키 차단 환경 유동 Bearer JWT 폴백 모드")
    class BearerFallbackMode {

        @Test
        @DisplayName("X-Auth-Transport: bearer 요청 시 쿠키/CSRF 없이도 JWT Bearer로 아바타 업로드 및 다중 로그인 차단이 동작한다")
        void supportsBearerFallbackAndSingleSessionEviction() throws Exception {
            // Signup in bearer fallback mode (no cookies, no XSRF cookie)
            MvcResult signupResult = mockMvc.perform(post("/api/auth/signup")
                            .header("X-Auth-Transport", "bearer")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"bearer_lion\",\"password\":\"password123\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.accessToken").isNotEmpty())
                    .andReturn();

            String token1 = objectMapper.readTree(signupResult.getResponse().getContentAsString())
                    .get("accessToken").asString();

            // Upload avatar with Authorization: Bearer only (no Cookie, no XSRF)
            MockMultipartFile pngFile = new MockMultipartFile("file", "b.png", "image/png", VALID_PNG);
            mockMvc.perform(multipart("/api/members/me/avatar")
                            .file(pngFile)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.avatarUrl").value(containsString("/local-storage/avatars/")));

            // Second login in bearer mode evicts token1
            MvcResult login2Result = mockMvc.perform(post("/api/auth/login")
                            .header("X-Auth-Transport", "bearer")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"bearer_lion\",\"password\":\"password123\"}"))
                    .andExpect(status().isOk())
                    .andReturn();
            String token2 = objectMapper.readTree(login2Result.getResponse().getContentAsString())
                    .get("accessToken").asString();

            mockMvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token1))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("DUPLICATE_LOGIN"));

            mockMvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token2))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.username").value("bearer_lion"));
        }
    }
}
