package net.likelion.spring4aws.domain.port;

import java.time.Instant;

public record TokenClaims(
        Long memberId,
        String username,
        String sessionId,
        Instant expiresAt
) {
}
