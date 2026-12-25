package io.lume.iam.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import io.lume.framework.audit.AuditLog;
import io.lume.framework.core.ApiResponse;
import io.lume.iam.application.DeptApplicationService;
import io.lume.iam.web.dto.OrgDtos.DeptNodeResponse;
import io.lume.iam.web.dto.OrgDtos.UpsertDeptRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Department hierarchy management endpoints.
 */
@Tag(name = "IAM - Depts", description = "部门架构管理")
@RestController
@RequestMapping("/api/v1/iam/depts")
@RequiredArgsConstructor
public class DeptController {

    private final DeptApplicationService deptApplicationService;

    @Operation(summary = "查询完整部门树")
    @SaCheckPermission(
        value = {"iam:dept:list", "iam:user:list", "iam:user:create", "iam:user:update", "iam:role:list", "iam:role:create", "iam:role:update"},
        mode = SaMode.OR
    )
    @GetMapping("/tree")
    public ApiResponse<List<DeptNodeResponse>> tree() {
        return ApiResponse.ok(deptApplicationService.listTree());
    }

    @Operation(summary = "新增部门")
    @SaCheckPermission("iam:dept:create")
    @AuditLog(module = "iam", action = "create_dept")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ApiResponse<Long> create(@Valid @RequestBody UpsertDeptRequest request) {
        return ApiResponse.ok(deptApplicationService.create(request));
    }

    @Operation(summary = "更新部门")
    @SaCheckPermission("iam:dept:update")
    @AuditLog(module = "iam", action = "update_dept")
    @PutMapping("/{id}")
    public ApiResponse<Void> update(@PathVariable Long id, @Valid @RequestBody UpsertDeptRequest request) {
        deptApplicationService.update(id, request);
        return ApiResponse.ok();
    }

    @Operation(summary = "删除部门")
    @SaCheckPermission("iam:dept:delete")
    @AuditLog(module = "iam", action = "delete_dept")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        deptApplicationService.delete(id);
        return ApiResponse.ok();
    }
}
