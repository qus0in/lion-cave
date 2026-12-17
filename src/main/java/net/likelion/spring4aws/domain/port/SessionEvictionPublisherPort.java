package net.likelion.spring4aws.domain.port;

public interface SessionEvictionPublisherPort {

    void publishSessionEvicted(Long memberId, String evictedSessionId);
}
