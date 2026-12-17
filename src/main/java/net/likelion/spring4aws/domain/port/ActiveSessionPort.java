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

    boolean isActive(Long memberId, String sessionId);

    /**
     * Atomically clears the active session only if the stored sessionId matches the given sessionId.
     * Prevents a stale device logout from invalidating a newer login session.
     */
    boolean clearIfMatches(Long memberId, String sessionId);
}
