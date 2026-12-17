package net.likelion.spring4aws.infra.security;

import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@Tag("regression")
@DisplayName("세션 퇴출 구독자 회귀 테스트")
class SessionEvictionListenerTest {

    @Test
    @DisplayName("인메모리 리스너가 퇴출 이벤트를 예외 없이 소비한다")
    void inMemoryListenerConsumesEvent() {
        InMemorySessionEvictionListener listener = new InMemorySessionEvictionListener();

        assertThatCode(() -> listener.onSessionEvicted(new SessionEvictedEvent(1L, "sid-1")))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Valkey 리스너가 Pub/Sub 페이로드를 예외 없이 소비한다")
    void valkeyListenerConsumesMessage() {
        ValkeySessionEvictionListener listener = new ValkeySessionEvictionListener(new JsonMapper());

        assertThatCode(() -> listener.handleMessage("{\"memberId\":1,\"evictedSessionId\":\"sid-1\"}"))
                .doesNotThrowAnyException();
    }
}
