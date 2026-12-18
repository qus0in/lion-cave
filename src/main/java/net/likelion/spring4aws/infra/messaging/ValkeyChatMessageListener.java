package net.likelion.spring4aws.infra.messaging;

import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class ValkeyChatMessageListener implements MessageListener {

    private final ObjectMapper objectMapper;
    private final SseEmitterRegistry sseEmitterRegistry;

    /**
     * The publisher sends the JSON through a StringRedisTemplate, so the body is its UTF-8 bytes.
     */
    @Override
    public void onMessage(Message message, byte[] pattern) {
        handleMessage(new String(message.getBody(), StandardCharsets.UTF_8));
    }

    public void handleMessage(String payload) {
        try {
            ChatMessageEvent event = objectMapper.readValue(payload, ChatMessageEvent.class);
            sseEmitterRegistry.broadcastMessage(event);
        } catch (Exception ex) {
            log.warn("Failed to consume Valkey chat message: {}", ex.getClass().getSimpleName());
        }
    }
}
