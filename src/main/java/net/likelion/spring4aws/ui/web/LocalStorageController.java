package net.likelion.spring4aws.ui.web;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.storage.LocalObjectReadPort;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Serves objects kept by the local in-memory storage (non-prod only; prod serves them through CloudFront).
 * The route comes from the same {@code app.storage.local-serve-path} setting that builds the public URLs.
 */
@RestController
@Profile("!prod")
@RequiredArgsConstructor
public class LocalStorageController {

    private final LocalObjectReadPort localObjectReadPort;

    @GetMapping("${app.storage.local-serve-path}/{*key}")
    public ResponseEntity<byte[]> serveLocalObject(@PathVariable("key") String rawKey) {
        String normalizedKey = rawKey != null && rawKey.startsWith("/") ? rawKey.substring(1) : rawKey;
        return localObjectReadPort.find(normalizedKey)
                .map(stored -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(stored.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(stored.content()))
                .orElseGet(() -> ResponseEntity.<byte[]>notFound().build());
    }
}
