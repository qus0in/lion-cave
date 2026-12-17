package net.likelion.spring4aws.infra.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("regression")
@DisplayName("InMemoryActiveSessionAdapter 단일 세션 회귀 테스트")
class InMemoryActiveSessionAdapterTest {

    @Nested
    @DisplayName("다중 로그인 및 로그아웃 경합 조건")
    class ConcurrentLoginAndLogout {

        @Test
        @DisplayName("동일 회원으로 재로그인하면 기존 세션 ID를 반환하고 기존 세션은 즉시 비활성화된다")
        void overwritesPreviousSessionAndReturnsOldSid() {
            InMemoryActiveSessionAdapter adapter = new InMemoryActiveSessionAdapter();

            Optional<String> firstPrev = adapter.register(1L, "sid-1", Duration.ofMinutes(10));
            Optional<String> secondPrev = adapter.register(1L, "sid-2", Duration.ofMinutes(10));

            assertThat(firstPrev).isEmpty();
            assertThat(secondPrev).contains("sid-1");
            assertThat(adapter.isActive(1L, "sid-1")).isFalse();
            assertThat(adapter.isActive(1L, "sid-2")).isTrue();
        }

        @Test
        @DisplayName("구 기기의 뒤늦은 로그아웃은 신규 기기의 활성 세션을 삭제하지 않는다")
        void staleLogoutDoesNotClearNewerSession() {
            InMemoryActiveSessionAdapter adapter = new InMemoryActiveSessionAdapter();
            adapter.register(1L, "sid-old", Duration.ofMinutes(10));
            adapter.register(1L, "sid-new", Duration.ofMinutes(10));

            boolean staleCleared = adapter.clearIfMatches(1L, "sid-old");

            assertThat(staleCleared).isFalse();
            assertThat(adapter.isActive(1L, "sid-new")).isTrue();

            boolean activeCleared = adapter.clearIfMatches(1L, "sid-new");
            assertThat(activeCleared).isTrue();
            assertThat(adapter.isActive(1L, "sid-new")).isFalse();
        }

        @Test
        @DisplayName("TTL이 만료된 세션은 비활성으로 판정되며 후속 로그인 시 만료된 이전 세션을 반환하지 않는다")
        void expiresSessionAfterTtl() {
            AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-17T00:00:00Z"));
            Clock mutableClock = new Clock() {
                @Override
                public java.time.ZoneId getZone() {
                    return ZoneOffset.UTC;
                }

                @Override
                public Clock withZone(java.time.ZoneId zone) {
                    return this;
                }

                @Override
                public Instant instant() {
                    return now.get();
                }
            };

            InMemoryActiveSessionAdapter adapter = new InMemoryActiveSessionAdapter(mutableClock);
            adapter.register(1L, "sid-1", Duration.ofSeconds(60));
            assertThat(adapter.isActive(1L, "sid-1")).isTrue();

            now.set(now.get().plusSeconds(61));
            assertThat(adapter.isActive(1L, "sid-1")).isFalse();
            assertThat(adapter.register(1L, "sid-2", Duration.ofSeconds(60))).isEmpty();
        }
    }
}
