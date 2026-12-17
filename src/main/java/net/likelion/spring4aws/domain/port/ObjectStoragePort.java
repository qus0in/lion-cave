package net.likelion.spring4aws.domain.port;

public interface ObjectStoragePort {

    void upload(String key, byte[] content, String contentType);

    void deleteQuietly(String key);

    String resolvePublicUrl(String key);
}
