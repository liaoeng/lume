package io.lume.framework.security;

import java.io.Serializable;
import java.time.OffsetDateTime;

/**
 * Per-token device/session metadata stored inside Sa-Token's token session.
 * Uses an opaque {@code sessionId} so raw Bearer tokens are never exposed in monitoring APIs.
 */
public record TokenSessionMetadata(
    String sessionId,
    Long userId,
    String username,
    String nickname,
    String clientIp,
    String userAgent,
    OffsetDateTime loginAt
) implements Serializable {
}
