package net.likelion.spring4aws.infra.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.listener.adapter.MessageListenerAdapter;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Consumes Valkey Pub/Sub session eviction messages.
 * Closing live SSE emitters is wired in 0.4.0 (SseEmitterRegistry); until then this only logs.
 */
@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class ValkeySessionEvictionListener {

    private final ObjectMapper objectMapper;

    public void handleMessage(String payload) {
        try {
            SessionEvictedEvent event = objectMapper.readValue(payload, SessionEvictedEvent.class);
            log.info("Session eviction consumed (Valkey) memberId={} sessionId={}",
                    event.memberId(), event.evictedSessionId());
        } catch (Exception ex) {
            log.warn("Failed to consume session eviction message: {}", ex.getClass().getSimpleName());
        }
    }

    public MessageListenerAdapter listenerAdapter() {
        return new MessageListenerAdapter(this, "handleMessage");
    }
}
