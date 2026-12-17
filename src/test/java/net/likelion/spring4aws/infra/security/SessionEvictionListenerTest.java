package net.likelion.spring4aws.infra.security;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import net.likelion.spring4aws.infra.messaging.SseEmitterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@Tag("regression")
@DisplayName("세션 퇴출 구독자 회귀 테스트")
class SessionEvictionListenerTest {

    @Test
    @DisplayName("인메모리 리스너가 퇴출 이벤트를 소비해 SseEmitterRegistry.evictSession을 호출한다")
    void inMemoryListenerEvictsSseSession() {
        SseEmitterRegistry registry = mock(SseEmitterRegistry.class);
        InMemorySessionEvictionListener listener = new InMemorySessionEvictionListener(registry);

        listener.onSessionEvicted(new SessionEvictedEvent(1L, "sid-1"));

        verify(registry).evictSession(1L, "sid-1");
    }

    @Test
    @DisplayName("Valkey 리스너가 Pub/Sub 페이로드를 소비해 SseEmitterRegistry.evictSession을 호출한다")
    void valkeyListenerEvictsSseSession() {
        SseEmitterRegistry registry = mock(SseEmitterRegistry.class);
        ValkeySessionEvictionListener listener = new ValkeySessionEvictionListener(new JsonMapper(), registry);

        listener.handleMessage("{\"memberId\":1,\"evictedSessionId\":\"sid-1\"}");

        verify(registry).evictSession(1L, "sid-1");
    }
}
