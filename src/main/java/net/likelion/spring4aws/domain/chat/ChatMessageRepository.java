package net.likelion.spring4aws.domain.chat;

import java.util.List;

public interface ChatMessageRepository {

    ChatMessage save(ChatMessage message);

    /**
     * Fetches up to {@code limit} messages older than {@code beforeId} (or the newest messages when null),
     * ordered descending by ID, with sender eagerly fetched.
     */
    List<ChatMessage> findRecentBefore(Long beforeId, int limit);

    /**
     * Fetches up to {@code limit} messages newer than {@code afterId}, ordered ascending by ID,
     * with sender eagerly fetched (used for SSE Last-Event-ID reconnection catch-up).
     */
    List<ChatMessage> findAfter(Long afterId, int limit);
}
