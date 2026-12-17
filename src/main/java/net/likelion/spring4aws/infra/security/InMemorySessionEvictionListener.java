package net.likelion.spring4aws.infra.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Consumes in-memory session eviction events.
 * Closing live SSE emitters is wired in 0.4.0 (SseEmitterRegistry); until then this only logs.
 */
@Slf4j
@Component
@Profile("!prod")
public class InMemorySessionEvictionListener {

    @EventListener
    public void onSessionEvicted(SessionEvictedEvent event) {
        log.info("Session eviction consumed (in-memory) memberId={} sessionId={}",
                event.memberId(), event.evictedSessionId());
    }
}
