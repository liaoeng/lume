package io.lume.iam.web.controller;

import io.lume.framework.audit.AuditLog;
import io.lume.framework.core.ApiResponse;
import io.lume.framework.web.HttpRequestUtils;
import io.lume.iam.application.AuthApplicationService;
import io.lume.iam.application.CaptchaApplicationService;
import io.lume.iam.application.OnlineSessionApplicationService;
import io.lume.iam.application.OnlineSessionApplicationService.OnlineSessionView;
import io.lume.iam.web.dto.AuthDtos.AuthConfigResponse;
import io.lume.iam.web.dto.AuthDtos.CaptchaResponse;
import io.lume.iam.web.dto.AuthDtos.ChangePasswordRequest;
import io.lume.iam.web.dto.AuthDtos.LoginRequest;
import io.lume.iam.web.dto.AuthDtos.LoginResponse;
import io.lume.iam.web.dto.AuthDtos.RegisterRequest;
import io.lume.iam.web.dto.AuthDtos.UpdateProfileRequest;
import io.lume.iam.web.dto.AuthDtos.UserProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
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
 * Authentication and personal account endpoints.
 */
@Tag(name = "Auth", description = "身份认证与个人账号中心")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthApplicationService authApplicationService;
    private final CaptchaApplicationService captchaApplicationService;
    private final OnlineSessionApplicationService onlineSessionApplicationService;

    @Operation(summary = "获取登录页公开配置（验证码/自助注册开关）")
    @GetMapping("/config")
    public ApiResponse<AuthConfigResponse> config() {
        return ApiResponse.ok(authApplicationService.getAuthConfig());
    }

    @Operation(summary = "获取图形验证码")
    @GetMapping("/captcha")
    public ApiResponse<CaptchaResponse> captcha(HttpServletRequest httpRequest) {
        var payload = captchaApplicationService.generate(HttpRequestUtils.extractClientIp(httpRequest));
        return ApiResponse.ok(new CaptchaResponse(payload.enabled(), payload.captchaKey(), payload.imageDataUri()));
    }

    @Operation(summary = "账号密码登录")
    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return ApiResponse.ok(authApplicationService.login(request, HttpRequestUtils.extractClientIp(httpRequest), httpRequest.getHeader("User-Agent")));
    }

    @Operation(summary = "用户自助注册（受系统参数开关控制）")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/register")
    public ApiResponse<Long> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest) {
        return ApiResponse.ok(authApplicationService.register(request, HttpRequestUtils.extractClientIp(httpRequest), httpRequest.getHeader("User-Agent")));
    }

    @Operation(summary = "退出登录")
    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        authApplicationService.logout();
        return ApiResponse.ok();
    }

    @Operation(summary = "获取当前登录用户信息与导航菜单")
    @GetMapping("/me")
    public ApiResponse<UserProfileResponse> me() {
        return ApiResponse.ok(authApplicationService.currentProfile());
    }

    @Operation(summary = "修改个人资料")
    @AuditLog(module = "iam", action = "update_profile")
    @PutMapping("/profile")
    public ApiResponse<Void> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        authApplicationService.updateProfile(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "修改当前用户密码")
    @AuditLog(module = "iam", action = "change_password")
    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authApplicationService.changePassword(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "查询当前账号的活跃在线设备")
    @GetMapping("/sessions")
    public ApiResponse<List<OnlineSessionView>> mySessions() {
        return ApiResponse.ok(onlineSessionApplicationService.listMine());
    }

    @Operation(summary = "自助踢下线指定在线设备")
    @AuditLog(module = "iam", action = "kickout_own_session")
    @DeleteMapping("/sessions/{sessionId}")
    public ApiResponse<Void> kickoutMySession(@PathVariable String sessionId) {
        onlineSessionApplicationService.kickoutMine(sessionId);
        return ApiResponse.ok();
    }
}
