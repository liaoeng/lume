package io.lume.iam.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.lume.framework.audit.AuditLog;
import io.lume.framework.core.ApiResponse;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.iam.application.UserApplicationService;
import io.lume.iam.web.dto.UserDtos.CreateUserRequest;
import io.lume.iam.web.dto.UserDtos.CsvImportResult;
import io.lume.iam.web.dto.UserDtos.ResetPasswordRequest;
import io.lume.iam.web.dto.UserDtos.UpdateUserRequest;
import io.lume.iam.web.dto.UserDtos.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

@Tag(name = "IAM - Users", description = "成员管理")
@RestController
@RequestMapping("/api/v1/iam/users")
@RequiredArgsConstructor
public class UserController {

    private static final MediaType TEXT_CSV = MediaType.parseMediaType("text/csv; charset=utf-8");

    private final UserApplicationService userApplicationService;

    @Operation(summary = "分页检索成员（自动应用数据权限范围）")
    @SaCheckPermission("iam:user:list")
    @GetMapping
    public ApiResponse<PageResult<UserResponse>> page(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) Long deptId
    ) {
        return ApiResponse.ok(userApplicationService.page(new PageQuery(page, pageSize), keyword, status, deptId));
    }

    @Operation(summary = "导出成员 CSV")
    @SaCheckPermission("iam:user:list")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) Long deptId
    ) {
        byte[] csv = userApplicationService.exportCsv(keyword, status, deptId);
        return csvResponse("lume-users.csv", csv);
    }

    @Operation(summary = "下载成员导入 CSV 模板")
    @SaCheckPermission("iam:user:create")
    @GetMapping("/import-template")
    public ResponseEntity<byte[]> importTemplate() {
        return csvResponse("lume-users-template.csv", userApplicationService.importTemplateCsv());
    }

    @Operation(summary = "批量导入成员 CSV")
    @SaCheckPermission("iam:user:create")
    @AuditLog(module = "iam", action = "import_users_csv")
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CsvImportResult> importCsv(
        @RequestParam("file") MultipartFile file,
        @RequestParam(defaultValue = "false") boolean updateExisting
    ) {
        return ApiResponse.ok(userApplicationService.importCsv(file, updateExisting));
    }

    @Operation(summary = "新增成员")
    @SaCheckPermission("iam:user:create")
    @AuditLog(module = "iam", action = "create_user")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ApiResponse<Long> create(@Valid @RequestBody CreateUserRequest request) {
        return ApiResponse.ok(userApplicationService.create(request));
    }

    @Operation(summary = "更新成员资料与角色")
    @SaCheckPermission("iam:user:update")
    @AuditLog(module = "iam", action = "update_user")
    @PutMapping("/{id}")
    public ApiResponse<Void> update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        userApplicationService.update(id, request);
        return ApiResponse.ok();
    }

    @Operation(summary = "重置成员密码")
    @SaCheckPermission("iam:user:update")
    @AuditLog(module = "iam", action = "reset_password")
    @PutMapping("/{id}/password")
    public ApiResponse<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        userApplicationService.resetPassword(id, request);
        return ApiResponse.ok();
    }

    @Operation(summary = "解除成员登录锁定")
    @SaCheckPermission("iam:user:update")
    @AuditLog(module = "iam", action = "unlock_user")
    @PutMapping("/{id}/unlock")
    public ApiResponse<Void> unlock(@PathVariable Long id) {
        userApplicationService.unlock(id);
        return ApiResponse.ok();
    }

    @Operation(summary = "删除成员")
    @SaCheckPermission("iam:user:delete")
    @AuditLog(module = "iam", action = "delete_user")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        userApplicationService.delete(id);
        return ApiResponse.ok();
    }

    private static ResponseEntity<byte[]> csvResponse(String filename, byte[] body) {
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename(filename, StandardCharsets.UTF_8)
            .build();
        return ResponseEntity.ok()
            .contentType(TEXT_CSV)
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .body(body);
    }
}
