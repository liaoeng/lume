package io.lume.platform.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.lume.framework.audit.AuditLog;
import io.lume.framework.core.ApiResponse;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.platform.application.DictApplicationService;
import io.lume.platform.web.dto.PlatformDtos.DictItemResponse;
import io.lume.platform.web.dto.PlatformDtos.DictTypeResponse;
import io.lume.platform.web.dto.PlatformDtos.UpsertDictItemRequest;
import io.lume.platform.web.dto.PlatformDtos.UpsertDictTypeRequest;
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

@Tag(name = "Platform - Dicts", description = "数据字典管理")
@RestController
@RequestMapping("/api/v1/platform/dicts")
@RequiredArgsConstructor
public class DictController {

    private final DictApplicationService dictApplicationService;

    @Operation(summary = "分页查询字典类型")
    @SaCheckPermission("platform:dict:list")
    @GetMapping("/types")
    public ApiResponse<PageResult<DictTypeResponse>> pageTypes(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String status
    ) {
        return ApiResponse.ok(dictApplicationService.pageTypes(new PageQuery(page, pageSize), keyword, status));
    }

    @Operation(summary = "新增字典类型")
    @SaCheckPermission("platform:dict:create")
    @AuditLog(module = "platform", action = "create_dict_type")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/types")
    public ApiResponse<Long> createType(@Valid @RequestBody UpsertDictTypeRequest request) {
        return ApiResponse.ok(dictApplicationService.createType(request));
    }

    @Operation(summary = "更新字典类型")
    @SaCheckPermission("platform:dict:update")
    @AuditLog(module = "platform", action = "update_dict_type")
    @PutMapping("/types/{id}")
    public ApiResponse<Void> updateType(@PathVariable Long id, @Valid @RequestBody UpsertDictTypeRequest request) {
        dictApplicationService.updateType(id, request);
        return ApiResponse.ok();
    }

    @Operation(summary = "删除字典类型及其字典项")
    @SaCheckPermission("platform:dict:delete")
    @AuditLog(module = "platform", action = "delete_dict_type")
    @DeleteMapping("/types/{id}")
    public ApiResponse<Void> deleteType(@PathVariable Long id) {
        dictApplicationService.deleteType(id);
        return ApiResponse.ok();
    }

    @Operation(summary = "按字典编码查询字典项（登录后可访问）")
    @GetMapping("/{code}/items")
    public ApiResponse<List<DictItemResponse>> listItems(@PathVariable String code) {
        return ApiResponse.ok(dictApplicationService.listItemsByCode(code));
    }

    @Operation(summary = "新增字典项")
    @SaCheckPermission("platform:dict:create")
    @AuditLog(module = "platform", action = "create_dict_item")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/items")
    public ApiResponse<Long> createItem(@Valid @RequestBody UpsertDictItemRequest request) {
        return ApiResponse.ok(dictApplicationService.createItem(request));
    }

    @Operation(summary = "更新字典项")
    @SaCheckPermission("platform:dict:update")
    @AuditLog(module = "platform", action = "update_dict_item")
    @PutMapping("/items/{id}")
    public ApiResponse<Void> updateItem(@PathVariable Long id, @Valid @RequestBody UpsertDictItemRequest request) {
        dictApplicationService.updateItem(id, request);
        return ApiResponse.ok();
    }

    @Operation(summary = "删除字典项")
    @SaCheckPermission("platform:dict:delete")
    @AuditLog(module = "platform", action = "delete_dict_item")
    @DeleteMapping("/items/{id}")
    public ApiResponse<Void> deleteItem(@PathVariable Long id) {
        dictApplicationService.deleteItem(id);
        return ApiResponse.ok();
    }
}
