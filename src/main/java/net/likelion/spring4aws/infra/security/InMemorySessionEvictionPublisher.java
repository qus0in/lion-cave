package net.likelion.spring4aws.infra.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.port.SessionEndReason;
import net.likelion.spring4aws.domain.port.SessionEvictionPublisherPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("!prod")
@RequiredArgsConstructor
public class InMemorySessionEvictionPublisher implements SessionEvictionPublisherPort {

    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void publishSessionEvicted(Long memberId, String evictedSessionId, SessionEndReason reason) {
        log.info("Publishing in-memory session eviction event memberId={} reason={}", memberId, reason.code());
        eventPublisher.publishEvent(new SessionEvictedEvent(memberId, evictedSessionId, reason));
    }
}
