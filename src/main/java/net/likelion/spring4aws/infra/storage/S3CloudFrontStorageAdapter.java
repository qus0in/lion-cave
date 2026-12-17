package net.likelion.spring4aws.infra.storage;

import io.awspring.cloud.s3.ObjectMetadata;
import io.awspring.cloud.s3.S3Template;
import java.io.ByteArrayInputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.port.ObjectStoragePort;
import net.likelion.spring4aws.infra.config.properties.AppStorageProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class S3CloudFrontStorageAdapter implements ObjectStoragePort {

    private static final String IMMUTABLE_CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final S3Template s3Template;
    private final AppStorageProperties storageProperties;

    @Override
    public void upload(String key, byte[] content, String contentType) {
        ObjectMetadata metadata = ObjectMetadata.builder()
                .contentType(contentType)
                .contentLength((long) content.length)
                .cacheControl(IMMUTABLE_CACHE_CONTROL)
                .build();
        s3Template.upload(
                storageProperties.bucket(),
                key,
                new ByteArrayInputStream(content),
                metadata
        );
        log.info("Uploaded object to S3 bucket={} key={} size={}",
                storageProperties.bucket(), key, content.length);
    }

    @Override
    public void deleteQuietly(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        try {
            s3Template.deleteObject(storageProperties.bucket(), key);
            log.info("Deleted old S3 object bucket={} key={}", storageProperties.bucket(), key);
        } catch (Exception ex) {
            log.warn("Failed to delete old S3 object key={} reason={}", key, ex.getClass().getSimpleName());
        }
    }

    @Override
    public String resolvePublicUrl(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String base = storageProperties.cloudFrontBaseUrl();
        String normalizedBase = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        String normalizedKey = key.startsWith("/") ? key.substring(1) : key;
        return normalizedBase + "/" + normalizedKey;
    }
}
