package io.lume.platform.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.lume.framework.audit.AuditLog;
import io.lume.framework.core.ApiResponse;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.platform.application.ConfigApplicationService;
import io.lume.platform.web.dto.PlatformDtos.ConfigResponse;
import io.lume.platform.web.dto.PlatformDtos.UpsertConfigRequest;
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

@Tag(name = "Platform - Configs", description = "系统参数配置")
@RestController
@RequestMapping("/api/v1/platform/configs")
@RequiredArgsConstructor
public class ConfigController {

    private final ConfigApplicationService configApplicationService;

    @Operation(summary = "分页查询系统参数")
    @SaCheckPermission("platform:config:list")
    @GetMapping
    public ApiResponse<PageResult<ConfigResponse>> page(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) String keyword
    ) {
        return ApiResponse.ok(configApplicationService.page(new PageQuery(page, pageSize), keyword));
    }

    @Operation(summary = "按键名读取系统参数")
    @SaCheckPermission("platform:config:list")
    @GetMapping("/by-key/{key}")
    public ApiResponse<ConfigResponse> getByKey(@PathVariable String key) {
        return ApiResponse.ok(configApplicationService.getByKey(key));
    }

    @Operation(summary = "新增系统参数")
    @SaCheckPermission("platform:config:create")
    @AuditLog(module = "platform", action = "create_config")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ApiResponse<Long> create(@Valid @RequestBody UpsertConfigRequest request) {
        return ApiResponse.ok(configApplicationService.create(request));
    }

    @Operation(summary = "更新系统参数")
    @SaCheckPermission("platform:config:update")
    @AuditLog(module = "platform", action = "update_config")
    @PutMapping("/{id}")
    public ApiResponse<Void> update(@PathVariable Long id, @Valid @RequestBody UpsertConfigRequest request) {
        configApplicationService.update(id, request);
        return ApiResponse.ok();
    }

    @Operation(summary = "删除系统参数")
    @SaCheckPermission("platform:config:delete")
    @AuditLog(module = "platform", action = "delete_config")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        configApplicationService.delete(id);
        return ApiResponse.ok();
    }
}
