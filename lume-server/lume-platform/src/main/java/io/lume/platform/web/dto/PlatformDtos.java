package io.lume.platform.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Platform domain DTO records (configs, dicts, notices, messages, files, audit logs, dashboard).
 */
public final class PlatformDtos {

    private PlatformDtos() {
    }

    // ---- Config ----

    public record ConfigResponse(
        Long id,
        String configKey,
        String configValue,
        String name,
        boolean builtIn,
        String description,
        OffsetDateTime updatedAt
    ) {
    }

    public record UpsertConfigRequest(
        @NotBlank(message = "参数键名不能为空") @Size(max = 128) String configKey,
        @NotBlank(message = "参数值不能为空") @Size(max = 65535, message = "参数值长度不能超过 65535 字符") String configValue,
        @NotBlank(message = "参数名称不能为空") @Size(max = 128) String name,
        Boolean builtIn,
        @Size(max = 255) String description
    ) {
    }

    // ---- Dict ----

    public record DictTypeResponse(
        Long id,
        String code,
        String name,
        String status,
        String description,
        OffsetDateTime createdAt
    ) {
    }

    public record UpsertDictTypeRequest(
        @NotBlank(message = "字典编码不能为空") @Size(max = 64) String code,
        @NotBlank(message = "字典名称不能为空") @Size(max = 64) String name,
        @Pattern(regexp = "^(ACTIVE|DISABLED)?$", message = "状态必须为 ACTIVE 或 DISABLED") String status,
        @Size(max = 255) String description
    ) {
    }

    public record DictItemResponse(
        Long id,
        String dictCode,
        String label,
        String value,
        String tone,
        int sortOrder,
        String status
    ) {
    }

    public record UpsertDictItemRequest(
        @NotBlank(message = "所属字典编码不能为空") @Size(max = 64) String dictCode,
        @NotBlank(message = "展示标签不能为空") @Size(max = 64) String label,
        @NotBlank(message = "字典键值不能为空") @Size(max = 64) String value,
        @Size(max = 32) String tone,
        Integer sortOrder,
        @Pattern(regexp = "^(ACTIVE|DISABLED)?$", message = "状态必须为 ACTIVE 或 DISABLED") String status
    ) {
    }

    // ---- Notice ----

    public record NoticeResponse(
        Long id,
        String title,
        String category,
        String content,
        boolean pinned,
        String status,
        OffsetDateTime publishedAt,
        OffsetDateTime createdAt
    ) {
    }

    public record UpsertNoticeRequest(
        @NotBlank(message = "公告标题不能为空") @Size(max = 128) String title,
        @Pattern(regexp = "^(ANNOUNCEMENT|RELEASE|MAINTENANCE)?$", message = "公告分类不合法") String category,
        @NotBlank(message = "公告正文不能为空") @Size(max = 20000, message = "公告正文长度不能超过 20000 字符") String content,
        Boolean pinned,
        @Pattern(regexp = "^(DRAFT|PUBLISHED|ARCHIVED)?$", message = "公告状态必须为 DRAFT / PUBLISHED / ARCHIVED") String status
    ) {
    }

    // ---- Message ----

    public record MessageResponse(
        Long id,
        Long recipientId,
        String title,
        String content,
        String category,
        boolean read,
        OffsetDateTime readAt,
        OffsetDateTime createdAt
    ) {
    }

    public record UnreadCountResponse(long count) {
    }

    // ---- File ----

    public record FileRecordResponse(
        Long id,
        String storageKey,
        String provider,
        String originalName,
        String contentType,
        long fileSize,
        String url,
        OffsetDateTime createdAt
    ) {
    }

    public record PresignedUrlResponse(
        String url,
        OffsetDateTime expiresAt
    ) {
    }

    // ---- Audit Log ----

    public record AuditLogResponse(
        Long id,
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

    // ---- Dashboard Overview ----

    public record DashboardOverviewResponse(
        long activeUsers,
        long activeRoles,
        long publishedNotices,
        long todayAuditEvents,
        List<NoticeResponse> recentNotices,
        List<AuditLogResponse> recentAudits
    ) {
    }

    // ---- Runtime & Cache Monitor ----

    public record JvmMetrics(
        String javaVersion,
        int availableProcessors,
        long uptimeSeconds,
        long heapUsedMb,
        long heapMaxMb,
        int threadCount
    ) {
    }

    public record RedisCommandStat(
        String command,
        long calls,
        double usecPerCall
    ) {
    }

    public record RedisMetrics(
        boolean connected,
        String version,
        String mode,
        String usedMemoryHuman,
        long connectedClients,
        long keyCount,
        long uptimeSeconds,
        List<RedisCommandStat> topCommands
    ) {
    }

    public record RuntimeOverviewResponse(
        JvmMetrics jvm,
        RedisMetrics redis,
        int activeSseConnections
    ) {
    }
}
