package io.lume.platform.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.lume.framework.core.ApiResponse;
import io.lume.platform.application.DashboardApplicationService;
import io.lume.platform.web.dto.PlatformDtos.DashboardOverviewResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Platform - Dashboard", description = "工作台概览")
@RestController
@RequestMapping("/api/v1/platform/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardApplicationService dashboardApplicationService;

    @Operation(summary = "获取工作台概览指标与动态")
    @SaCheckPermission("dashboard:view")
    @GetMapping("/overview")
    public ApiResponse<DashboardOverviewResponse> overview() {
        return ApiResponse.ok(dashboardApplicationService.overview());
    }
}
