package io.lume.iam.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import io.lume.framework.audit.AuditLog;
import io.lume.framework.core.ApiResponse;
import io.lume.iam.application.MenuApplicationService;
import io.lume.iam.web.dto.AuthDtos.MenuNodeResponse;
import io.lume.iam.web.dto.OrgDtos.UpsertMenuRequest;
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
 * Menu & navigation tree management endpoints.
 */
@Tag(name = "IAM - Menus", description = "菜单管理")
@RestController
@RequestMapping("/api/v1/iam/menus")
@RequiredArgsConstructor
public class MenuController {

    private final MenuApplicationService menuApplicationService;

    @Operation(summary = "查询完整菜单树")
    @SaCheckPermission(value = {"iam:menu:list", "iam:role:create", "iam:role:update"}, mode = SaMode.OR)
    @GetMapping("/tree")
    public ApiResponse<List<MenuNodeResponse>> tree() {
        return ApiResponse.ok(menuApplicationService.listTree());
    }

    @Operation(summary = "新增菜单或权限节点")
    @SaCheckPermission("iam:menu:create")
    @AuditLog(module = "iam", action = "create_menu")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ApiResponse<Long> create(@Valid @RequestBody UpsertMenuRequest request) {
        return ApiResponse.ok(menuApplicationService.create(request));
    }

    @Operation(summary = "更新菜单或权限节点")
    @SaCheckPermission("iam:menu:update")
    @AuditLog(module = "iam", action = "update_menu")
    @PutMapping("/{id}")
    public ApiResponse<Void> update(@PathVariable Long id, @Valid @RequestBody UpsertMenuRequest request) {
        menuApplicationService.update(id, request);
        return ApiResponse.ok();
    }

    @Operation(summary = "删除菜单节点")
    @SaCheckPermission("iam:menu:delete")
    @AuditLog(module = "iam", action = "delete_menu")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        menuApplicationService.delete(id);
        return ApiResponse.ok();
    }
}
