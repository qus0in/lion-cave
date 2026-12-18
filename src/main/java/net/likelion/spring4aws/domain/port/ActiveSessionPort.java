package net.likelion.spring4aws.domain.port;

import java.time.Duration;
import java.util.Optional;

public interface ActiveSessionPort {

    /**
     * Atomically registers a single active session for the member, overwriting any previous session.
     *
     * @return previous active sessionId if one existed and had not expired
     */
    Optional<String> register(Long memberId, String sessionId, Duration ttl);

    /**
     * Returns the member's current active sessionId, or empty when none is registered or it has expired.
     * Callers compare it with a token's sessionId to tell a superseded session (another login took over)
     * from an absent one (logout or TTL expiry).
     */
    Optional<String> findActiveSessionId(Long memberId);

    /**
     * Atomically clears the active session only if the stored sessionId matches the given sessionId.
     * Prevents a stale device logout from invalidating a newer login session.
     */
    boolean clearIfMatches(Long memberId, String sessionId);
}
