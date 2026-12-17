package net.likelion.spring4aws.infra.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.infra.messaging.SseEmitterRegistry;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.listener.adapter.MessageListenerAdapter;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class ValkeySessionEvictionListener {

    private final ObjectMapper objectMapper;
    private final SseEmitterRegistry sseEmitterRegistry;

    public void handleMessage(String payload) {
        try {
            SessionEvictedEvent event = objectMapper.readValue(payload, SessionEvictedEvent.class);
            int evicted = sseEmitterRegistry.evictSession(event.memberId(), event.evictedSessionId());
            log.info("Session eviction consumed (Valkey) memberId={} evictedSseCount={}",
                    event.memberId(), evicted);
        } catch (Exception ex) {
            log.warn("Failed to consume session eviction message: {}", ex.getClass().getSimpleName());
        }
    }

    public MessageListenerAdapter listenerAdapter() {
        return new MessageListenerAdapter(this, "handleMessage");
    }
}
