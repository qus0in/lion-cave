package net.likelion.spring4aws.infra.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.port.SessionEndReason;
import net.likelion.spring4aws.domain.port.SessionEvictionPublisherPort;
import net.likelion.spring4aws.infra.config.properties.AppChatProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class ValkeySessionEvictionPublisher implements SessionEvictionPublisherPort {

    private final StringRedisTemplate redisTemplate;
    private final AppChatProperties chatProperties;
    private final ObjectMapper objectMapper;

    @Override
    public void publishSessionEvicted(Long memberId, String evictedSessionId, SessionEndReason reason) {
        String payload = objectMapper.writeValueAsString(new SessionEvictedEvent(memberId, evictedSessionId, reason));
        redisTemplate.convertAndSend(chatProperties.sessionEvictedChannel(), payload);
        log.info("Published Valkey session eviction event channel={} memberId={} reason={}",
                chatProperties.sessionEvictedChannel(), memberId, reason.code());
    }
}
