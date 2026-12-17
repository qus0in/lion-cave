package net.likelion.spring4aws.domain.port;

import java.time.Instant;

public record ChatMessageEvent(
        Long id,
        Long senderId,
        String senderUsername,
        String senderAvatarUrl,
        String content,
        Instant createdAt
) {
}
