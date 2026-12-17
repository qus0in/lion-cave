package net.likelion.spring4aws.infra.storage;

import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.port.ObjectStoragePort;
import net.likelion.spring4aws.infra.config.properties.AppStorageProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("!prod")
@RequiredArgsConstructor
public class InMemoryObjectStorageAdapter implements ObjectStoragePort {

    private final AppStorageProperties storageProperties;
    private final ConcurrentHashMap<String, StoredObject> store = new ConcurrentHashMap<>();

    @Override
    public void upload(String key, byte[] content, String contentType) {
        store.put(key, new StoredObject(Arrays.copyOf(content, content.length), contentType));
        log.debug("Stored object in memory key={} size={} contentType={}", key, content.length, contentType);
    }

    @Override
    public void deleteQuietly(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        store.remove(key);
        log.debug("Removed object from memory key={}", key);
    }

    @Override
    public String resolvePublicUrl(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String base = storageProperties.localServePath();
        String normalizedBase = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        String normalizedKey = key.startsWith("/") ? key.substring(1) : key;
        return normalizedBase + "/" + normalizedKey;
    }

    public Optional<StoredObject> find(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(store.get(key));
    }

    public record StoredObject(byte[] content, String contentType) {
    }
}
