package io.lume.platform.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.audit.AuditEvent;
import io.lume.framework.core.CsvUtils;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.platform.infrastructure.persistence.mapper.AuditLogMapper;
import io.lume.platform.infrastructure.persistence.po.AuditLogPO;
import io.lume.platform.web.dto.PlatformDtos.AuditLogResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Asynchronous {@link AuditEvent} listener, query, and CSV export service.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogApplicationService {

    private static final int MAX_EXPORT_ROWS = 5_000;
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final AuditLogMapper auditLogMapper;

    public PageResult<AuditLogResponse> page(
        PageQuery pageQuery,
        String module,
        String operatorName,
        Boolean success
    ) {
        var page = auditLogMapper.selectPage(pageQuery.toMybatisPage(), buildWrapper(module, operatorName, success));
        return PageResult.from(page, AuditLogApplicationService::toResponse);
    }

    public byte[] exportCsv(String module, String operatorName, Boolean success) {
        List<AuditLogPO> records = auditLogMapper.selectList(
            buildWrapper(module, operatorName, success).last("LIMIT " + MAX_EXPORT_ROWS)
        );
        List<String> headers = List.of("模块", "动作", "HTTP方法", "请求路径", "操作人", "来源IP", "结果", "耗时(ms)", "TraceId", "时间");
        List<List<String>> rows = records.stream().map(po -> List.of(
            po.getModule() == null ? "" : po.getModule(),
            po.getAction() == null ? "" : po.getAction(),
            po.getHttpMethod() == null ? "" : po.getHttpMethod(),
            po.getRequestUri() == null ? "" : po.getRequestUri(),
            po.getOperatorName() == null ? "" : po.getOperatorName(),
            po.getClientIp() == null ? "" : po.getClientIp(),
            Boolean.TRUE.equals(po.getSuccess()) ? "成功" : "失败",
            String.valueOf(po.getDurationMs() == null ? 0L : po.getDurationMs()),
            po.getTraceId() == null ? "" : po.getTraceId(),
            po.getOccurredAt() == null ? "" : TS_FMT.format(po.getOccurredAt())
        )).toList();
        return CsvUtils.writeCsv(headers, rows);
    }

    public List<AuditLogResponse> listRecent(int limit) {
        return page(new PageQuery(1, limit), null, null, null).items();
    }

    public long countToday() {
        OffsetDateTime startOfDay = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime();
        Long count = auditLogMapper.selectCount(new LambdaQueryWrapper<AuditLogPO>()
            .ge(AuditLogPO::getOccurredAt, startOfDay));
        return count == null ? 0L : count;
    }

    @Async
    @EventListener
    public void onAuditEvent(AuditEvent event) {
        try {
            AuditLogPO po = new AuditLogPO();
            po.setModule(truncate(event.module(), 64));
            po.setAction(truncate(event.action(), 64));
            po.setHttpMethod(truncate(event.httpMethod(), 16));
            po.setRequestUri(truncate(event.requestUri(), 255));
            po.setClientIp(truncate(event.clientIp(), 64));
            po.setOperatorId(event.operatorId());
            po.setOperatorName(truncate(event.operatorName(), 64));
            po.setSuccess(event.success());
            po.setErrorMessage(truncate(event.errorMessage(), 500));
            po.setDurationMs(event.durationMs());
            po.setTraceId(truncate(event.traceId(), 64));
            po.setOccurredAt(event.occurredAt() != null ? event.occurredAt() : OffsetDateTime.now());
            auditLogMapper.insert(po);
        } catch (Exception ex) {
            log.warn("Failed to persist audit log {}.{}: {}", event.module(), event.action(), ex.getMessage());
        }
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private static LambdaQueryWrapper<AuditLogPO> buildWrapper(String module, String operatorName, Boolean success) {
        return new LambdaQueryWrapper<AuditLogPO>()
            .eq(module != null && !module.isBlank(), AuditLogPO::getModule, module)
            .like(operatorName != null && !operatorName.isBlank(), AuditLogPO::getOperatorName, operatorName)
            .eq(success != null, AuditLogPO::getSuccess, success)
            .orderByDesc(AuditLogPO::getOccurredAt);
    }

    private static AuditLogResponse toResponse(AuditLogPO po) {
        return new AuditLogResponse(
            po.getId(),
            po.getModule(),
            po.getAction(),
            po.getHttpMethod(),
            po.getRequestUri(),
            po.getClientIp(),
            po.getOperatorId(),
            po.getOperatorName(),
            Boolean.TRUE.equals(po.getSuccess()),
            po.getErrorMessage(),
            po.getDurationMs() == null ? 0L : po.getDurationMs(),
            po.getTraceId(),
            po.getOccurredAt()
        );
    }
}
