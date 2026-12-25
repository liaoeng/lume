package io.lume.platform.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.lume.framework.core.ApiResponse;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.platform.application.AuditLogApplicationService;
import io.lume.platform.web.dto.PlatformDtos.AuditLogResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@Tag(name = "Platform - Audit Logs", description = "操作审计日志")
@RestController
@RequestMapping("/api/v1/platform/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private static final MediaType TEXT_CSV = MediaType.parseMediaType("text/csv; charset=utf-8");

    private final AuditLogApplicationService auditLogApplicationService;

    @Operation(summary = "分页检索操作审计日志")
    @SaCheckPermission("platform:audit:list")
    @GetMapping
    public ApiResponse<PageResult<AuditLogResponse>> page(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) String module,
        @RequestParam(required = false) String operatorName,
        @RequestParam(required = false) Boolean success
    ) {
        return ApiResponse.ok(auditLogApplicationService.page(new PageQuery(page, pageSize), module, operatorName, success));
    }

    @Operation(summary = "导出操作审计日志 CSV")
    @SaCheckPermission("platform:audit:list")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
        @RequestParam(required = false) String module,
        @RequestParam(required = false) String operatorName,
        @RequestParam(required = false) Boolean success
    ) {
        byte[] csv = auditLogApplicationService.exportCsv(module, operatorName, success);
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename("lume-audit-logs.csv", StandardCharsets.UTF_8)
            .build();
        return ResponseEntity.ok()
            .contentType(TEXT_CSV)
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .body(csv);
    }
}
