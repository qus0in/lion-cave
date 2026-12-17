package net.likelion.spring4aws.infra.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.likelion.spring4aws.domain.port.ActiveSessionPort;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!prod")
public class InMemoryActiveSessionAdapter implements ActiveSessionPort {

    private final ConcurrentHashMap<Long, SessionEntry> activeSessions = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryActiveSessionAdapter() {
        this(Clock.systemUTC());
    }

    InMemoryActiveSessionAdapter(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Optional<String> register(Long memberId, String sessionId, Duration ttl) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(ttl);
        AtomicReference<String> previousRef = new AtomicReference<>();

        activeSessions.compute(memberId, (key, existing) -> {
            if (existing != null && existing.expiresAt().isAfter(now)) {
                previousRef.set(existing.sessionId());
            }
            return new SessionEntry(sessionId, expiresAt);
        });

        return Optional.ofNullable(previousRef.get());
    }

    @Override
    public boolean isActive(Long memberId, String sessionId) {
        if (memberId == null || sessionId == null) {
            return false;
        }
        Instant now = clock.instant();
        SessionEntry entry = activeSessions.get(memberId);
        if (entry == null) {
            return false;
        }
        if (!entry.expiresAt().isAfter(now)) {
            activeSessions.remove(memberId, entry);
            return false;
        }
        return entry.sessionId().equals(sessionId);
    }

    @Override
    public boolean clearIfMatches(Long memberId, String sessionId) {
        if (memberId == null || sessionId == null) {
            return false;
        }
        AtomicBoolean cleared = new AtomicBoolean(false);
        activeSessions.computeIfPresent(memberId, (key, existing) -> {
            if (existing.sessionId().equals(sessionId)) {
                cleared.set(true);
                return null;
            }
            return existing;
        });
        return cleared.get();
    }

    private record SessionEntry(String sessionId, Instant expiresAt) {
    }
}
