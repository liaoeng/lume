package io.lume.iam.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.lume.framework.audit.AuditLog;
import io.lume.framework.core.ApiResponse;
import io.lume.iam.application.OnlineSessionApplicationService;
import io.lume.iam.application.OnlineSessionApplicationService.OnlineSessionView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "IAM - Online Sessions", description = "在线会话监控与强退")
@RestController
@RequestMapping("/api/v1/iam/online-sessions")
@RequiredArgsConstructor
public class OnlineSessionController {

    private final OnlineSessionApplicationService onlineSessionApplicationService;

    @Operation(summary = "查询全站活跃在线会话")
    @SaCheckPermission("iam:online:list")
    @GetMapping
    public ApiResponse<List<OnlineSessionView>> list(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(onlineSessionApplicationService.listAll(keyword));
    }

    @Operation(summary = "强制踢下线指定会话")
    @SaCheckPermission("iam:online:kick")
    @AuditLog(module = "iam", action = "kickout_session")
    @DeleteMapping("/{sessionId}")
    public ApiResponse<Void> kickout(@PathVariable String sessionId) {
        onlineSessionApplicationService.kickoutBySessionId(sessionId);
        return ApiResponse.ok();
    }
}
