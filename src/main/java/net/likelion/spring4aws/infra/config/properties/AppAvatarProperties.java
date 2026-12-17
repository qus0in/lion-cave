package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.avatar")
public record AppAvatarProperties(
        @Min(1024) long maxSizeBytes,
        @NotEmpty List<String> allowedContentTypes,
        @NotEmpty List<String> allowedExtensions
) {
}
