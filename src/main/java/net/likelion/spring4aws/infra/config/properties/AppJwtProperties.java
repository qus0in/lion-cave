package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.jwt")
public record AppJwtProperties(
        @NotBlank String issuer,
        @NotBlank @Size(min = 32) String secret,
        @Min(60) long accessExpirationSeconds
) {
}
