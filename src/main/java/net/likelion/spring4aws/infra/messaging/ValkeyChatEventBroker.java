package net.likelion.spring4aws.infra.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.port.ChatEventBrokerPort;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;
import net.likelion.spring4aws.infra.config.properties.AppChatProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class ValkeyChatEventBroker implements ChatEventBrokerPort {

    private final StringRedisTemplate redisTemplate;
    private final AppChatProperties chatProperties;
    private final ObjectMapper objectMapper;

    @Override
    public void publishMessage(ChatMessageEvent event) {
        String payload = objectMapper.writeValueAsString(event);
        redisTemplate.convertAndSend(chatProperties.loungeChannel(), payload);
        log.debug("Published chat event to Valkey channel={} id={}",
                chatProperties.loungeChannel(), event.id());
    }
}
