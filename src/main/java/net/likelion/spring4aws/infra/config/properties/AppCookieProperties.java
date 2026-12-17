package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.cookie")
public record AppCookieProperties(
        @NotBlank String name,
        boolean httpOnly,
        boolean secure,
        @NotBlank String sameSite,
        @NotBlank String path
) {
}
