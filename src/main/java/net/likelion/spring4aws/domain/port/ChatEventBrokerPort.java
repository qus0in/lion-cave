package net.likelion.spring4aws.domain.port;

public interface ChatEventBrokerPort {

    void publishMessage(ChatMessageEvent event);
}
