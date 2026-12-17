package net.likelion.spring4aws.infra.security;

public record SessionEvictedEvent(Long memberId, String evictedSessionId) {
}
