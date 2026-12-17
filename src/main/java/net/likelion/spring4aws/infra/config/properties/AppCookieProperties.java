package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.cookie")
public record AppCookieProperties(
        @NotBlank String name,
        boolean httpOnly,
        boolean secure,
        @NotNull SameSite sameSite,
        @NotBlank String path
) {

    public enum SameSite {
        STRICT("Strict"),
        LAX("Lax"),
        NONE("None");

        private final String headerValue;

        SameSite(String headerValue) {
            this.headerValue = headerValue;
        }

        public String headerValue() {
            return headerValue;
        }
    }

    @AssertTrue(message = "SameSite=None requires secure=true")
    public boolean isSameSiteSecureCombinationValid() {
        return sameSite != SameSite.NONE || secure;
    }
}
