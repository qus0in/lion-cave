package net.likelion.spring4aws.app.chat;

import java.util.List;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;

public record ChatHistoryView(
        List<ChatMessageEvent> messages,
        boolean hasMore,
        Long nextBeforeId
) {
}
