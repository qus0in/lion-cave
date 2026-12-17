package net.likelion.spring4aws.infra.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import net.likelion.spring4aws.domain.port.TokenClaims;
import net.likelion.spring4aws.infra.config.properties.AppJwtProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("regression")
@DisplayName("JwtTokenProviderAdapter 회귀 테스트")
class JwtTokenProviderAdapterTest {

    private final AppJwtProperties props = new AppJwtProperties(
            "spring4aws",
            "0123456789abcdef0123456789abcdef",
            3600,
            true
    );

    private final JwtTokenProviderAdapter adapter = new JwtTokenProviderAdapter(props);

    @Test
    @DisplayName("발급한 JWT를 파싱하면 memberId, username, sessionId가 정확히 복원된다")
    void issuesAndVerifiesTokenRoundTrip() {
        String token = adapter.issueAccessToken(42L, "lion42", "sid-abc");

        Optional<TokenClaims> parsed = adapter.parseAndVerify(token);

        assertThat(parsed).isPresent();
        assertThat(parsed.get().memberId()).isEqualTo(42L);
        assertThat(parsed.get().username()).isEqualTo("lion42");
        assertThat(parsed.get().sessionId()).isEqualTo("sid-abc");
    }

    @Test
    @DisplayName("위변조되거나 다른 키로 서명된 토큰은 검증에 실패한다")
    void rejectsTamperedOrForeignSignedToken() {
        String valid = adapter.issueAccessToken(42L, "lion42", "sid-abc");
        String tampered = valid.substring(0, valid.length() - 2) + "xx";

        JwtTokenProviderAdapter otherKeyAdapter = new JwtTokenProviderAdapter(new AppJwtProperties(
                "spring4aws",
                "zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz",
                3600,
                true
        ));

        assertThat(adapter.parseAndVerify(tampered)).isEmpty();
        assertThat(otherKeyAdapter.parseAndVerify(valid)).isEmpty();
    }
}
