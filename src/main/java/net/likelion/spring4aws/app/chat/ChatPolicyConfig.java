package net.likelion.spring4aws.app.chat;

public interface ChatPolicyConfig {

    int maxMessageLength();

    int defaultPageSize();

    int maxPageSize();

    long sseTimeoutMillis();

    long heartbeatIntervalMillis();
}
