package net.likelion.spring4aws.smoke;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

@Tag("smoke")
@SpringBootTest(properties = {"app.chat.default-page-size=2", "app.chat.max-page-size=2"})
@AutoConfigureMockMvc
@DisplayName("SSE 재연결 리플레이 · 재동기화 스모크 테스트 (페이지 크기 2)")
class ChatStreamResumeSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("재개 지점 이후 메시지를 리플레이하고, 헤더를 쿼리보다 우선하며, 한 페이지를 넘는 공백은 resync로 알린다")
    void replaysMissedMessagesAndSignalsResyncOnOverflow() throws Exception {
        MvcResult signupPage = mockMvc.perform(get("/signup").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrf = signupPage.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();

        MvcResult signupResult = mockMvc.perform(post("/api/auth/signup")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"resume_lion\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie session = signupResult.getResponse().getCookie("ACCESS_TOKEN");
        assertThat(session).isNotNull();

        long first = send(xsrf, session, "resume-1");
        long second = send(xsrf, session, "resume-2");
        long third = send(xsrf, session, "resume-3");
        long fourth = send(xsrf, session, "resume-4");

        // A new EventSource cannot send Last-Event-ID, so the resume point arrives as a query parameter.
        String replayed = openStream(get("/api/chat/stream").param("lastEventId", String.valueOf(second)), session);
        assertThat(replayed)
                .contains("event:connected")
                .contains("id:" + third + "\n")
                .contains("id:" + fourth + "\n")
                .doesNotContain("id:" + second + "\n")
                .doesNotContain("event:resync");
        assertThat(replayed.indexOf("id:" + third + "\n")).isLessThan(replayed.indexOf("id:" + fourth + "\n"));

        // The browser's own retry sends the header, which is newer than the URL the EventSource was created with.
        String headerWins = openStream(get("/api/chat/stream")
                .param("lastEventId", String.valueOf(second))
                .header("Last-Event-ID", String.valueOf(third)), session);
        assertThat(headerWins)
                .contains("id:" + fourth + "\n")
                .doesNotContain("id:" + third + "\n");

        // Three messages behind with a page size of two: a partial replay would leave a silent gap.
        String overflow = openStream(get("/api/chat/stream").param("lastEventId", String.valueOf(first)), session);
        assertThat(overflow)
                .contains("event:connected")
                .contains("event:resync")
                .doesNotContain("event:message");
    }

    private long send(Cookie xsrf, Cookie session, String content) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/chat/messages")
                        .cookie(xsrf, session)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"" + content + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private String openStream(MockHttpServletRequestBuilder requestBuilder, Cookie session) throws Exception {
        MvcResult stream = mockMvc.perform(requestBuilder.cookie(session).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();
        return stream.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
