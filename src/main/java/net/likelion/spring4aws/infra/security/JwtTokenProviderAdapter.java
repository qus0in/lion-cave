package net.likelion.spring4aws.infra.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.port.TokenClaims;
import net.likelion.spring4aws.domain.port.TokenProviderPort;
import net.likelion.spring4aws.infra.config.properties.AppJwtProperties;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class JwtTokenProviderAdapter implements TokenProviderPort {

    private static final String CLAIM_USERNAME = "username";

    private final AppJwtProperties jwtProperties;
    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;

    public JwtTokenProviderAdapter(AppJwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
        SecretKey secretKey = new SecretKeySpec(
                jwtProperties.secret().getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        this.jwtEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(secretKey));
        this.jwtDecoder = NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }

    @Override
    public String issueAccessToken(Long memberId, String username, String sessionId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(jwtProperties.accessExpirationSeconds());
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .subject(String.valueOf(memberId))
                .id(sessionId)
                .claim(CLAIM_USERNAME, username)
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    @Override
    public Optional<TokenClaims> parseAndVerify(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Jwt jwt = jwtDecoder.decode(token);
            String subject = jwt.getSubject();
            String sessionId = jwt.getId();
            String username = jwt.getClaimAsString(CLAIM_USERNAME);
            Instant expiresAt = jwt.getExpiresAt();
            if (subject == null || sessionId == null || username == null || expiresAt == null) {
                return Optional.empty();
            }
            if (!jwtProperties.issuer().equals(jwt.getClaimAsString("iss"))) {
                return Optional.empty();
            }
            return Optional.of(new TokenClaims(Long.parseLong(subject), username, sessionId, expiresAt));
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Invalid JWT presented: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @Override
    public long accessExpirationSeconds() {
        return jwtProperties.accessExpirationSeconds();
    }
}
