package net.likelion.spring4aws.infra.config;

import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.chat.ChatPolicyConfig;
import net.likelion.spring4aws.infra.config.properties.AppChatProperties;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AppChatPolicyConfig implements ChatPolicyConfig {

    private final AppChatProperties chatProperties;

    @Override
    public int maxMessageLength() {
        return chatProperties.maxMessageLength();
    }

    @Override
    public int defaultPageSize() {
        return chatProperties.defaultPageSize();
    }

    @Override
    public int maxPageSize() {
        return chatProperties.maxPageSize();
    }

    @Override
    public long sseTimeoutMillis() {
        return chatProperties.sseTimeoutMillis();
    }

    @Override
    public long heartbeatIntervalMillis() {
        return chatProperties.heartbeatIntervalMillis();
    }
}
