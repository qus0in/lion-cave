package net.likelion.spring4aws.infra.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.listener.adapter.MessageListenerAdapter;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class ValkeyChatMessageListener {

    private final ObjectMapper objectMapper;
    private final SseEmitterRegistry sseEmitterRegistry;

    public void handleMessage(String payload) {
        try {
            ChatMessageEvent event = objectMapper.readValue(payload, ChatMessageEvent.class);
            sseEmitterRegistry.broadcastMessage(event);
        } catch (Exception ex) {
            log.warn("Failed to consume Valkey chat message: {}", ex.getClass().getSimpleName());
        }
    }

    public MessageListenerAdapter listenerAdapter() {
        return new MessageListenerAdapter(this, "handleMessage");
    }
}
