package net.likelion.spring4aws.infra.security;

import net.likelion.spring4aws.domain.port.SessionEndReason;

public record SessionEvictedEvent(Long memberId, String evictedSessionId, SessionEndReason reason) {

    public SessionEvictedEvent {
        // A payload without a reason can only be a duplicate-login eviction published by an older node.
        reason = reason != null ? reason : SessionEndReason.DUPLICATE_LOGIN;
    }
}
