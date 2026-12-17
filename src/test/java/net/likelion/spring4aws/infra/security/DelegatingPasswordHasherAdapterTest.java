package net.likelion.spring4aws.infra.security;

import static org.assertj.core.api.Assertions.assertThat;

import net.likelion.spring4aws.infra.config.properties.AppPasswordProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@Tag("regression")
@DisplayName("DelegatingPasswordHasherAdapter BCrypt ↔ Argon2id 전환 회귀 테스트")
class DelegatingPasswordHasherAdapterTest {

    private static final AppPasswordProperties.Argon2 FAST_TEST_ARGON2 =
            new AppPasswordProperties.Argon2(16, 32, 1, 4096, 1);

    @Nested
    @DisplayName("BCrypt 활성 모드")
    class BcryptMode {

        private final DelegatingPasswordHasherAdapter bcryptAdapter = new DelegatingPasswordHasherAdapter(
                new AppPasswordProperties(AppPasswordProperties.Algorithm.BCRYPT, 4, true, FAST_TEST_ARGON2)
        );

        @Test
        @DisplayName("{bcrypt} 프리픽스로 인코딩하고 레거시 무프리픽스 BCrypt 해시도 하위 호환 검증한다")
        void encodesWithPrefixAndMatchesLegacyUnprefixedBcrypt() {
            String prefixed = bcryptAdapter.encode("secret123");
            String legacyUnprefixed = new BCryptPasswordEncoder(4).encode("secret123");

            assertThat(prefixed).startsWith("{bcrypt}$2a$");
            assertThat(bcryptAdapter.matches("secret123", prefixed)).isTrue();
            assertThat(bcryptAdapter.matches("secret123", legacyUnprefixed)).isTrue();
            assertThat(bcryptAdapter.upgradeEncoding(prefixed)).isFalse();
            assertThat(bcryptAdapter.upgradeEncoding(legacyUnprefixed)).isTrue();
        }
    }

    @Nested
    @DisplayName("Argon2id 전환 모드 (bcprov-jdk18on)")
    class Argon2Mode {

        private final DelegatingPasswordHasherAdapter bcryptAdapter = new DelegatingPasswordHasherAdapter(
                new AppPasswordProperties(AppPasswordProperties.Algorithm.BCRYPT, 4, true, FAST_TEST_ARGON2)
        );
        private final DelegatingPasswordHasherAdapter argon2Adapter = new DelegatingPasswordHasherAdapter(
                new AppPasswordProperties(AppPasswordProperties.Algorithm.ARGON2, 4, true, FAST_TEST_ARGON2)
        );

        @Test
        @DisplayName("Argon2id로 인코딩하고 기존 {bcrypt} 해시를 무중단 검증하며 업그레이드 대상으로 판별한다")
        void encodesArgon2AndFlagsBcryptForTransparentUpgrade() {
            String existingBcryptHash = bcryptAdapter.encode("secret123");
            String newArgon2Hash = argon2Adapter.encode("secret123");

            assertThat(newArgon2Hash).startsWith("{argon2}$argon2id$");
            assertThat(argon2Adapter.matches("secret123", newArgon2Hash)).isTrue();
            assertThat(argon2Adapter.matches("wrong", newArgon2Hash)).isFalse();
            assertThat(argon2Adapter.upgradeEncoding(newArgon2Hash)).isFalse();

            // Cross-algorithm compatibility & upgrade detection
            assertThat(argon2Adapter.matches("secret123", existingBcryptHash)).isTrue();
            assertThat(argon2Adapter.upgradeEncoding(existingBcryptHash)).isTrue();
        }

        @Test
        @DisplayName("upgradeOnLogin=false이면 구 알고리즘 해시도 업그레이드하지 않는다")
        void respectsUpgradeOnLoginFlag() {
            DelegatingPasswordHasherAdapter noUpgradeAdapter = new DelegatingPasswordHasherAdapter(
                    new AppPasswordProperties(AppPasswordProperties.Algorithm.ARGON2, 4, false, FAST_TEST_ARGON2)
            );
            String existingBcryptHash = bcryptAdapter.encode("secret123");

            assertThat(noUpgradeAdapter.matches("secret123", existingBcryptHash)).isTrue();
            assertThat(noUpgradeAdapter.upgradeEncoding(existingBcryptHash)).isFalse();
        }
    }
}
