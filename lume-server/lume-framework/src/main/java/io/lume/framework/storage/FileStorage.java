package io.lume.framework.storage;

import java.io.InputStream;
import java.time.Duration;

/**
 * Unified abstraction for local filesystem and S3-compatible object storage.
 */
public interface FileStorage {

    String providerName();

    StoredObject upload(String originalName, String contentType, InputStream inputStream, long size);

    default StoredObject upload(String folderPrefix, String originalName, String contentType, InputStream inputStream, long size) {
        return upload(originalName, contentType, inputStream, size);
    }

    InputStream download(String storageKey);

    void delete(String storageKey);

    String resolveUrl(String storageKey);

    default String resolveSignedUrl(String storageKey, Duration ttl) {
        return resolveUrl(storageKey);
    }

    default boolean verifySignedUrl(String storageKey, Long expiresEpochSeconds, String signature) {
        return StorageUrlSigner.isPublicKey(storageKey);
    }
}
