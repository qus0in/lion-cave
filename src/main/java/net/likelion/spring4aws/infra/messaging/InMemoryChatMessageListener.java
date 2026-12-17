package net.likelion.spring4aws.infra.messaging;

import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@Profile("!prod")
@RequiredArgsConstructor
public class InMemoryChatMessageListener {

    private final SseEmitterRegistry sseEmitterRegistry;

    @EventListener
    public void onChatMessage(ChatMessageEvent event) {
        sseEmitterRegistry.broadcastMessage(event);
    }
}
