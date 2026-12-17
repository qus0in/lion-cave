package net.likelion.spring4aws.infra.storage;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("!prod")
@RequiredArgsConstructor
public class LocalStorageController {

    private final InMemoryObjectStorageAdapter storageAdapter;

    @GetMapping("/local-storage/{*key}")
    public ResponseEntity<byte[]> serveLocalObject(@PathVariable("key") String rawKey) {
        String normalizedKey = rawKey != null && rawKey.startsWith("/") ? rawKey.substring(1) : rawKey;
        return storageAdapter.find(normalizedKey)
                .map(stored -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(stored.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(stored.content()))
                .orElseGet(() -> ResponseEntity.<byte[]>notFound().build());
    }
}
