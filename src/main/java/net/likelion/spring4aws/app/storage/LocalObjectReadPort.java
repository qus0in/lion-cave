package net.likelion.spring4aws.app.storage;

import java.util.Optional;

/**
 * Read side of the local (non-prod) object storage, so the {@code ui} layer can serve stored objects
 * without depending on the {@code infra} adapter. In prod, objects are served by CloudFront instead.
 */
public interface LocalObjectReadPort {

    Optional<StoredObject> find(String key);

    record StoredObject(byte[] content, String contentType) {
    }
}
