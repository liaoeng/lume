package io.lume.iam.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.lume.framework.core.ApiResponse;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.iam.application.LoginLogApplicationService;
import io.lume.iam.web.dto.OrgDtos.LoginLogResponse;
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

@Tag(name = "IAM - Login Logs", description = "登录审计记录")
@RestController
@RequestMapping("/api/v1/iam/login-logs")
@RequiredArgsConstructor
public class LoginLogController {

    private static final MediaType TEXT_CSV = MediaType.parseMediaType("text/csv; charset=utf-8");

    private final LoginLogApplicationService loginLogApplicationService;

    @Operation(summary = "分页检索登录日志")
    @SaCheckPermission("iam:loginlog:list")
    @GetMapping
    public ApiResponse<PageResult<LoginLogResponse>> page(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) String username,
        @RequestParam(required = false) Boolean success
    ) {
        return ApiResponse.ok(loginLogApplicationService.page(new PageQuery(page, pageSize), username, success));
    }

    @Operation(summary = "导出登录日志 CSV")
    @SaCheckPermission("iam:loginlog:list")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
        @RequestParam(required = false) String username,
        @RequestParam(required = false) Boolean success
    ) {
        byte[] csv = loginLogApplicationService.exportCsv(username, success);
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename("lume-login-logs.csv", StandardCharsets.UTF_8)
            .build();
        return ResponseEntity.ok()
            .contentType(TEXT_CSV)
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .body(csv);
    }
}
