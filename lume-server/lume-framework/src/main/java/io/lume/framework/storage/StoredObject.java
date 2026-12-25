package io.lume.framework.storage;

/**
 * Metadata of a stored file object.
 */
public record StoredObject(
    String storageKey,
    String originalName,
    String contentType,
    long size,
    String url
) {
}
