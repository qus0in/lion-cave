package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.storage")
public record AppStorageProperties(
        @NotNull StorageType type,
        String bucket,
        String cloudFrontBaseUrl,
        // Single source for the local object URL, the serving route and its security matcher, so it must be
        // a plain absolute path: leading slash, no trailing slash, no wildcard or placeholder characters.
        @NotBlank
        @Pattern(regexp = "^(/[A-Za-z0-9._~-]+)+$", message = "must be an absolute path without a trailing slash")
        String localServePath
) {

    public enum StorageType {
        MEMORY,
        S3
    }

    @AssertTrue(message = "S3 requires a bucket and an HTTPS CDN base URL")
    public boolean isS3ConfigurationValid() {
        if (type != StorageType.S3) {
            return true;
        }
        if (!StringUtils.hasText(bucket) || !StringUtils.hasText(cloudFrontBaseUrl)) {
            return false;
        }
        try {
            URI uri = URI.create(cloudFrontBaseUrl);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null && uri.getQuery() == null && uri.getFragment() == null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
