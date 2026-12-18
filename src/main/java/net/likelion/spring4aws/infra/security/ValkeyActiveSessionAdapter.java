package net.likelion.spring4aws.infra.security;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.domain.port.ActiveSessionPort;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
@Profile("prod")
@RequiredArgsConstructor
public class ValkeyActiveSessionAdapter implements ActiveSessionPort {

    private static final String KEY_PREFIX = "auth:active-session:";

    private static final DefaultRedisScript<String> REGISTER_AND_GET_PREVIOUS_SCRIPT = new DefaultRedisScript<>(
            "local prev = redis.call('GET', KEYS[1]); "
                    + "redis.call('SET', KEYS[1], ARGV[1], 'EX', tonumber(ARGV[2])); "
                    + "return prev;",
            String.class
    );

    private static final DefaultRedisScript<Long> CLEAR_IF_MATCHES_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then "
                    + "return redis.call('DEL', KEYS[1]); "
                    + "else return 0; end",
            Long.class
    );

    private final StringRedisTemplate redisTemplate;

    @Override
    public Optional<String> register(Long memberId, String sessionId, Duration ttl) {
        String key = buildKey(memberId);
        long ttlSeconds = Math.max(1L, ttl.toSeconds());
        String previous = redisTemplate.execute(
                REGISTER_AND_GET_PREVIOUS_SCRIPT,
                List.of(key),
                sessionId,
                String.valueOf(ttlSeconds)
        );
        return Optional.ofNullable(previous).filter(s -> !s.isBlank());
    }

    @Override
    public Optional<String> findActiveSessionId(Long memberId) {
        if (memberId == null) {
            return Optional.empty();
        }
        String current = redisTemplate.opsForValue().get(buildKey(memberId));
        return Optional.ofNullable(current).filter(s -> !s.isBlank());
    }

    @Override
    public boolean clearIfMatches(Long memberId, String sessionId) {
        if (memberId == null || sessionId == null) {
            return false;
        }
        Long deleted = redisTemplate.execute(
                CLEAR_IF_MATCHES_SCRIPT,
                List.of(buildKey(memberId)),
                sessionId
        );
        return deleted != null && deleted > 0L;
    }

    private String buildKey(Long memberId) {
        return KEY_PREFIX + memberId;
    }
}
