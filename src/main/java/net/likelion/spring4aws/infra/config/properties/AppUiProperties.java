package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.ui")
public record AppUiProperties(
        @NotBlank String zeroBuildVersion,
        @NotBlank String zeroBuildCdnBaseUrl
) {

    public String zeroBuildDistBaseUrl() {
        return zeroBuildCdnBaseUrl + "@" + zeroBuildVersion + "/dist";
    }
}
