package net.likelion.spring4aws.infra.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.infra.messaging.SseEmitterRegistry;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("!prod")
@RequiredArgsConstructor
public class InMemorySessionEvictionListener {

    private final SseEmitterRegistry sseEmitterRegistry;

    @EventListener
    public void onSessionEvicted(SessionEvictedEvent event) {
        int evicted = sseEmitterRegistry.evictSession(event.memberId(), event.evictedSessionId(), event.reason());
        log.info("Session eviction consumed (in-memory) memberId={} reason={} evictedSseCount={}",
                event.memberId(), event.reason().code(), evicted);
    }
}
