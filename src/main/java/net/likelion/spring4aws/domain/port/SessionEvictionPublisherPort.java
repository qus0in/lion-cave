package net.likelion.spring4aws.domain.port;

public interface SessionEvictionPublisherPort {

    /**
     * Notifies every node that the session ended so its still-open SSE streams are closed immediately.
     */
    void publishSessionEvicted(Long memberId, String evictedSessionId, SessionEndReason reason);
}
