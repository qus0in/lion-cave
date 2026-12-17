package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.chat")
public record AppChatProperties(
        @Min(1) int maxMessageLength,
        @Min(1) int defaultPageSize,
        @Min(1) int maxPageSize,
        @Min(1000) long sseTimeoutMillis,
        @Min(1000) long heartbeatIntervalMillis,
        @NotBlank String loungeChannel,
        @NotBlank String sessionEvictedChannel
) {

    @AssertTrue(message = "defaultPageSize must be less than or equal to maxPageSize")
    public boolean isPageSizeRangeValid() {
        return defaultPageSize <= maxPageSize;
    }
}
