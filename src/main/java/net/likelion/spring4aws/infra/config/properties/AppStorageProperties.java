package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.storage")
public record AppStorageProperties(
        @NotBlank String type,
        String bucket,
        String cloudFrontBaseUrl,
        @NotBlank String localServePath
) {
}
