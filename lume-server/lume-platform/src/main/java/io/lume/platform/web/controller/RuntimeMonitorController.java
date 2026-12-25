package io.lume.platform.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.lume.framework.core.ApiResponse;
import io.lume.platform.application.RuntimeMonitorApplicationService;
import io.lume.platform.web.dto.PlatformDtos.RuntimeOverviewResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Platform - Monitor", description = "运行与缓存概览")
@RestController
@RequestMapping("/api/v1/platform/monitor")
@RequiredArgsConstructor
public class RuntimeMonitorController {

    private final RuntimeMonitorApplicationService runtimeMonitorApplicationService;

    @Operation(summary = "获取 JVM、SSE 与 Redis 运行状态概览")
    @SaCheckPermission("platform:monitor:view")
    @GetMapping("/overview")
    public ApiResponse<RuntimeOverviewResponse> overview() {
        return ApiResponse.ok(runtimeMonitorApplicationService.overview());
    }
}
