package net.likelion.spring4aws.smoke;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import net.likelion.spring4aws.infra.messaging.SseEmitterRegistry;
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
@DisplayName("0.4.0 공용 라운지 실시간 채팅 · 커서 조회 · XSS 이스케이프 · SSE 퇴출 스모크 테스트")
class ChatLoungeSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SseEmitterRegistry sseEmitterRegistry;

    @Test
    @DisplayName("채팅 송신·커서 페이징·SSR XSS 이스케이프·SSE 연결 및 중복 로그인 시 SSE 즉시 퇴출이 동작한다")
    void fullChatHistoryXssAndSseEvictionFlow() throws Exception {
        MvcResult signupPage = mockMvc.perform(get("/signup").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrf = signupPage.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();

        // 1. Signup
        MvcResult signupResult = mockMvc.perform(post("/api/auth/signup")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"lounge_lion\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie session1Cookie = signupResult.getResponse().getCookie("ACCESS_TOKEN");
        assertThat(session1Cookie).isNotNull();

        // 2. Send two messages (including XSS attempt)
        mockMvc.perform(post("/api/chat/messages")
                        .cookie(xsrf, session1Cookie)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"첫 번째 메시지\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderUsername").value("lounge_lion"))
                .andExpect(jsonPath("$.content").value("첫 번째 메시지"));

        mockMvc.perform(post("/api/chat/messages")
                        .cookie(xsrf, session1Cookie)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"<script>alert(1)</script>\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("<script>alert(1)</script>"));

        // 3. Cursor pagination query (size=1 -> hasMore=true)
        mockMvc.perform(get("/api/chat/messages").param("size", "1").cookie(session1Cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.nextBeforeId").isNumber())
                .andExpect(jsonPath("$.messages.length()").value(1));

        // 4. Lounge SSR escapes XSS script tag safely and loads chat-stream.js
        mockMvc.perform(get("/lounge").cookie(session1Cookie).accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-chat-lounge")))
                .andExpect(content().string(containsString("/js/chat-stream.js")))
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));

        // 5. Subscribe SSE stream on session1
        int beforeSubscribe = sseEmitterRegistry.activeConnectionCount();
        mockMvc.perform(get("/api/chat/stream")
                        .cookie(session1Cookie)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andExpect(header().string("X-Accel-Buffering", "no"));
        assertThat(sseEmitterRegistry.activeConnectionCount()).isEqualTo(beforeSubscribe + 1);

        // 6. Duplicate login on same account immediately evicts session1's live SSE emitter!
        mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"lounge_lion\",\"password\":\"password123\"}"))
                .andExpect(status().isOk());

        assertThat(sseEmitterRegistry.activeConnectionCount()).isEqualTo(beforeSubscribe);
    }
}
