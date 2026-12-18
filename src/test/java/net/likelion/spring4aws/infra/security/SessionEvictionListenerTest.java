package net.likelion.spring4aws.infra.security;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import net.likelion.spring4aws.domain.port.SessionEndReason;
import net.likelion.spring4aws.infra.messaging.SseEmitterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.DefaultMessage;
import tools.jackson.databind.json.JsonMapper;

@Tag("regression")
@DisplayName("세션 퇴출 구독자 회귀 테스트")
class SessionEvictionListenerTest {

    @Test
    @DisplayName("인메모리 리스너가 퇴출 이벤트를 소비해 SseEmitterRegistry.evictSession을 호출한다")
    void inMemoryListenerEvictsSseSession() {
        SseEmitterRegistry registry = mock(SseEmitterRegistry.class);
        InMemorySessionEvictionListener listener = new InMemorySessionEvictionListener(registry);

        listener.onSessionEvicted(new SessionEvictedEvent(1L, "sid-1", SessionEndReason.LOGOUT));

        verify(registry).evictSession(1L, "sid-1", SessionEndReason.LOGOUT);
    }

    @Test
    @DisplayName("Valkey 리스너가 Pub/Sub 메시지 본문(UTF-8 JSON)을 소비해 SseEmitterRegistry.evictSession을 호출한다")
    void valkeyListenerEvictsSseSession() {
        SseEmitterRegistry registry = mock(SseEmitterRegistry.class);
        JsonMapper jsonMapper = new JsonMapper();
        ValkeySessionEvictionListener listener = new ValkeySessionEvictionListener(jsonMapper, registry);
        String payload = jsonMapper.writeValueAsString(new SessionEvictedEvent(1L, "sid-1", SessionEndReason.LOGOUT));

        // Same entry point the RedisMessageListenerContainer calls
        listener.onMessage(new DefaultMessage(
                "auth:session-evicted".getBytes(StandardCharsets.UTF_8),
                payload.getBytes(StandardCharsets.UTF_8)
        ), null);

        verify(registry).evictSession(1L, "sid-1", SessionEndReason.LOGOUT);
    }

    @Test
    @DisplayName("사유가 없는 이전 버전 페이로드는 중복 로그인 퇴출로 처리한다")
    void valkeyListenerTreatsPayloadWithoutReasonAsDuplicateLogin() {
        SseEmitterRegistry registry = mock(SseEmitterRegistry.class);
        ValkeySessionEvictionListener listener = new ValkeySessionEvictionListener(new JsonMapper(), registry);

        listener.handleMessage("{\"memberId\":1,\"evictedSessionId\":\"sid-1\"}");

        verify(registry).evictSession(1L, "sid-1", SessionEndReason.DUPLICATE_LOGIN);
    }
}
