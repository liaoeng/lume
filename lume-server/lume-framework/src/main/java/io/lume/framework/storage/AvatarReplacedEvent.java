package io.lume.framework.storage;

/**
 * Domain-neutral storage cleanup event published when a user replaces or clears their avatar URL.
 */
public record AvatarReplacedEvent(
    Long userId,
    String oldAvatarUrl,
    String newAvatarUrl
) {
}
