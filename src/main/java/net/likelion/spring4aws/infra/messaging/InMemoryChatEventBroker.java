package net.likelion.spring4aws.infra.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.port.ChatEventBrokerPort;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("!prod")
@RequiredArgsConstructor
public class InMemoryChatEventBroker implements ChatEventBrokerPort {

    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void publishMessage(ChatMessageEvent event) {
        log.debug("Publishing in-memory chat event id={}", event.id());
        eventPublisher.publishEvent(event);
    }
}
