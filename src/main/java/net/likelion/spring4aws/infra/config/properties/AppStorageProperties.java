package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.storage")
public record AppStorageProperties(
        @NotNull StorageType type,
        String bucket,
        String cloudFrontBaseUrl,
        @NotBlank String localServePath
) {

    public enum StorageType {
        MEMORY,
        S3
    }

    @AssertTrue(message = "bucket and cloudFrontBaseUrl are required when storage type is S3")
    public boolean isS3ConfigurationValid() {
        if (type != StorageType.S3) {
            return true;
        }
        return StringUtils.hasText(bucket) && StringUtils.hasText(cloudFrontBaseUrl);
    }
}
