package io.lume.framework.audit;

import java.time.OffsetDateTime;

/**
 * Decoupled application event emitted when an audited action completes.
 */
public record AuditEvent(
    String module,
    String action,
    String httpMethod,
    String requestUri,
    String clientIp,
    Long operatorId,
    String operatorName,
    boolean success,
    String errorMessage,
    long durationMs,
    String traceId,
    OffsetDateTime occurredAt
) {
}
