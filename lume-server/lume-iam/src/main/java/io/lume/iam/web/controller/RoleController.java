package io.lume.iam.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import io.lume.framework.audit.AuditLog;
import io.lume.framework.core.ApiResponse;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.iam.application.RoleApplicationService;
import io.lume.iam.web.dto.OrgDtos.RoleMemberResponse;
import io.lume.iam.web.dto.OrgDtos.RoleMembersRequest;
import io.lume.iam.web.dto.OrgDtos.RoleResponse;
import io.lume.iam.web.dto.OrgDtos.UpsertRoleRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "IAM - Roles", description = "角色权限管理")
@RestController
@RequestMapping("/api/v1/iam/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleApplicationService roleApplicationService;

    @Operation(summary = "分页查询角色")
    @SaCheckPermission("iam:role:list")
    @GetMapping
    public ApiResponse<PageResult<RoleResponse>> page(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String status
    ) {
        return ApiResponse.ok(roleApplicationService.page(new PageQuery(page, pageSize), keyword, status));
    }

    @Operation(summary = "查询全部启用角色（下拉选项）")
    @SaCheckPermission(
        value = {"iam:role:list", "iam:user:list", "iam:user:create", "iam:user:update"},
        mode = SaMode.OR
    )
    @GetMapping("/all")
    public ApiResponse<List<RoleResponse>> listAll() {
        return ApiResponse.ok(roleApplicationService.listAllActive());
    }

    @Operation(summary = "新增角色")
    @SaCheckPermission("iam:role:create")
    @AuditLog(module = "iam", action = "create_role")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ApiResponse<Long> create(@Valid @RequestBody UpsertRoleRequest request) {
        return ApiResponse.ok(roleApplicationService.create(request));
    }

    @Operation(summary = "更新角色与菜单/数据权限")
    @SaCheckPermission("iam:role:update")
    @AuditLog(module = "iam", action = "update_role")
    @PutMapping("/{id}")
    public ApiResponse<Void> update(@PathVariable Long id, @Valid @RequestBody UpsertRoleRequest request) {
        roleApplicationService.update(id, request);
        return ApiResponse.ok();
    }

    @Operation(summary = "删除角色")
    @SaCheckPermission("iam:role:delete")
    @AuditLog(module = "iam", action = "delete_role")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        roleApplicationService.delete(id);
        return ApiResponse.ok();
    }

    @Operation(summary = "查询角色已分配成员")
    @SaCheckPermission("iam:role:list")
    @GetMapping("/{id}/users")
    public ApiResponse<PageResult<RoleMemberResponse>> assignedUsers(
        @PathVariable Long id,
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) String keyword
    ) {
        return ApiResponse.ok(roleApplicationService.pageAssignedUsers(id, new PageQuery(page, pageSize), keyword));
    }

    @Operation(summary = "查询角色未分配成员")
    @SaCheckPermission("iam:role:update")
    @GetMapping("/{id}/unassigned-users")
    public ApiResponse<PageResult<RoleMemberResponse>> unassignedUsers(
        @PathVariable Long id,
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) String keyword
    ) {
        return ApiResponse.ok(roleApplicationService.pageUnassignedUsers(id, new PageQuery(page, pageSize), keyword));
    }

    @Operation(summary = "批量为角色分配成员")
    @SaCheckPermission("iam:role:update")
    @AuditLog(module = "iam", action = "assign_role_users")
    @PostMapping("/{id}/users")
    public ApiResponse<Void> assignUsers(@PathVariable Long id, @Valid @RequestBody RoleMembersRequest request) {
        roleApplicationService.assignUsers(id, request.userIds());
        return ApiResponse.ok();
    }

    @Operation(summary = "批量取消角色成员授权")
    @SaCheckPermission("iam:role:update")
    @AuditLog(module = "iam", action = "unassign_role_users")
    @DeleteMapping("/{id}/users")
    public ApiResponse<Void> unassignUsers(@PathVariable Long id, @Valid @RequestBody RoleMembersRequest request) {
        roleApplicationService.unassignUsers(id, request.userIds());
        return ApiResponse.ok();
    }
}
