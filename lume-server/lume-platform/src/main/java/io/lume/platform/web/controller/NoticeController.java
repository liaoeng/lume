package io.lume.platform.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.lume.framework.audit.AuditLog;
import io.lume.framework.core.ApiResponse;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.platform.application.NoticeApplicationService;
import io.lume.platform.web.dto.PlatformDtos.NoticeResponse;
import io.lume.platform.web.dto.PlatformDtos.UpsertNoticeRequest;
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

@Tag(name = "Platform - Notices", description = "平台公告管理")
@RestController
@RequestMapping("/api/v1/platform/notices")
@RequiredArgsConstructor
public class NoticeController {

    private final NoticeApplicationService noticeApplicationService;

    @Operation(summary = "分页查询公告")
    @SaCheckPermission("platform:notice:list")
    @GetMapping
    public ApiResponse<PageResult<NoticeResponse>> page(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String status
    ) {
        return ApiResponse.ok(noticeApplicationService.page(new PageQuery(page, pageSize), keyword, category, status));
    }

    @Operation(summary = "分页查询已发布公告（工作台卡片）")
    @GetMapping("/published")
    public ApiResponse<PageResult<NoticeResponse>> published(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize
    ) {
        return ApiResponse.ok(noticeApplicationService.pagePublished(new PageQuery(page, pageSize)));
    }

    @Operation(summary = "新增公告")
    @SaCheckPermission("platform:notice:create")
    @AuditLog(module = "platform", action = "create_notice")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ApiResponse<Long> create(@Valid @RequestBody UpsertNoticeRequest request) {
        return ApiResponse.ok(noticeApplicationService.create(request));
    }

    @Operation(summary = "更新公告")
    @SaCheckPermission("platform:notice:update")
    @AuditLog(module = "platform", action = "update_notice")
    @PutMapping("/{id}")
    public ApiResponse<Void> update(@PathVariable Long id, @Valid @RequestBody UpsertNoticeRequest request) {
        noticeApplicationService.update(id, request);
        return ApiResponse.ok();
    }

    @Operation(summary = "删除公告")
    @SaCheckPermission("platform:notice:delete")
    @AuditLog(module = "platform", action = "delete_notice")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        noticeApplicationService.delete(id);
        return ApiResponse.ok();
    }
}
