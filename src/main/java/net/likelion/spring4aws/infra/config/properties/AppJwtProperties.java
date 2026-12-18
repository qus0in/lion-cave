package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.jwt")
public record AppJwtProperties(
        @NotBlank String issuer,
        @NotBlank String secret,
        @Min(60) long accessExpirationSeconds,
        boolean allowBearerFallback
) {

    private static final int MIN_SECRET_BYTES = 32;

    @AssertTrue(message = "JWT secret must be at least 32 UTF-8 bytes long")
    public boolean isSecretByteLengthValid() {
        return secret != null && !secret.startsWith("REPLACE_WITH_")
                && secret.getBytes(StandardCharsets.UTF_8).length >= MIN_SECRET_BYTES;
    }
}
