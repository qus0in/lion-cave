package net.likelion.spring4aws.infra.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import net.likelion.spring4aws.app.chat.ChatUseCase;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;
import net.likelion.spring4aws.domain.port.SessionEndReason;
import net.likelion.spring4aws.infra.config.properties.AppChatProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.DefaultMessage;
import tools.jackson.databind.json.JsonMapper;

@Tag("regression")
@DisplayName("SseEmitterRegistry 및 ValkeyChatMessageListener 회귀 테스트")
class SseEmitterRegistryTest {

    private final AppChatProperties chatProperties = new AppChatProperties(
            1000, 30, 100, 60_000L, 25_000L, "chat:lounge", "auth:session-evicted"
    );

    @Nested
    @DisplayName("SseEmitterRegistry 세션 퇴출 및 정리")
    class RegistryLifecycle {

        @Test
        @DisplayName("중복 로그인 퇴출 시 해당 (memberId, sessionId)의 SSE 연결만 종료하고 타 세션·타 회원은 유지한다")
        void evictsOnlyMatchingMemberAndSession() {
            ChatUseCase chatUseCase = mock(ChatUseCase.class);
            SseEmitterRegistry registry = new SseEmitterRegistry(chatProperties, chatUseCase);

            registry.subscribe(1L, "sid-old", null);
            registry.subscribe(1L, "sid-new", null);
            registry.subscribe(2L, "sid-other", null);

            assertThat(registry.activeConnectionCount()).isEqualTo(3);
            assertThat(registry.countUniqueMembers()).isEqualTo(2);

            int evicted = registry.evictSession(1L, "sid-old", SessionEndReason.DUPLICATE_LOGIN);

            assertThat(evicted).isEqualTo(1);
            assertThat(registry.activeConnectionCount()).isEqualTo(2);

            registry.shutdownAll();
            assertThat(registry.activeConnectionCount()).isZero();
        }
    }

    @Nested
    @DisplayName("ValkeyChatMessageListener")
    class ValkeyListener {

        @Test
        @DisplayName("Pub/Sub 메시지 본문(UTF-8 JSON)을 역직렬화해 SseEmitterRegistry로 브로드캐스트한다")
        void broadcastsDeserializedChatEvent() {
            SseEmitterRegistry registry = mock(SseEmitterRegistry.class);
            JsonMapper jsonMapper = new JsonMapper();
            ValkeyChatMessageListener listener = new ValkeyChatMessageListener(jsonMapper, registry);
            ChatMessageEvent event = new ChatMessageEvent(
                    10L, 1L, "lion01", null, "안녕 valkey", Instant.parse("2026-12-18T00:00:00Z")
            );

            // Same entry point the RedisMessageListenerContainer calls
            listener.onMessage(new DefaultMessage(
                    "chat:lounge".getBytes(StandardCharsets.UTF_8),
                    jsonMapper.writeValueAsString(event).getBytes(StandardCharsets.UTF_8)
            ), null);

            verify(registry).broadcastMessage(event);
        }
    }
}
