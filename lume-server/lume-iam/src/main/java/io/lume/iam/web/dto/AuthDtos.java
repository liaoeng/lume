package io.lume.iam.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

/**
 * Auth &amp; account DTO records.
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
        @NotBlank(message = "请输入用户名") @Size(max = 64, message = "用户名长度不能超过 64 位") String username,
        @NotBlank(message = "请输入密码") @Size(max = 128, message = "密码长度不能超过 128 位") String password,
        @Size(max = 16) String captchaCode,
        @Size(max = 64) String captchaKey
    ) {
    }

    public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds
    ) {
    }

    public record AuthConfigResponse(
        boolean captchaEnabled,
        boolean registerEnabled,
        String siteName
    ) {
    }

    public record CaptchaResponse(
        boolean enabled,
        String captchaKey,
        String imageDataUri
    ) {
    }

    public record RegisterRequest(
        @NotBlank(message = "用户名不能为空") @Size(min = 3, max = 64, message = "用户名长度需在 3~64 位之间") String username,
        @NotBlank(message = "密码不能为空") @Size(min = 8, max = 64, message = "密码长度需在 8~64 位之间") String password,
        @NotBlank(message = "昵称不能为空") @Size(max = 64) String nickname,
        @Email(message = "邮箱格式不正确") @Size(max = 128) String email,
        String captchaCode,
        String captchaKey
    ) {
    }

    public record UserProfileResponse(
        Long id,
        String username,
        String nickname,
        String email,
        String phone,
        String avatar,
        Long deptId,
        Set<String> roles,
        Set<String> permissions,
        List<MenuNodeResponse> navigation,
        OffsetDateTime lastLoginAt
    ) {
    }

    public record UpdateProfileRequest(
        @NotBlank(message = "昵称不能为空") @Size(max = 64) String nickname,
        @Email(message = "邮箱格式不正确") @Size(max = 128) String email,
        @Size(max = 32) String phone,
        @Size(max = 512) @Pattern(regexp = "^$|^(https?://|/(?!/))\\S*$", message = "头像地址仅支持本站相对路径或 HTTP(S) 链接") String avatar
    ) {
    }

    public record ChangePasswordRequest(
        @NotBlank(message = "请输入原密码") String oldPassword,
        @NotBlank(message = "请输入新密码") @Size(min = 8, max = 64, message = "新密码长度需在 8~64 位之间") String newPassword
    ) {
    }

    public record MenuNodeResponse(
        Long id,
        Long parentId,
        String type,
        String title,
        String path,
        String component,
        String permission,
        String icon,
        int sortOrder,
        boolean visible,
        String status,
        List<MenuNodeResponse> children
    ) {
    }
}
