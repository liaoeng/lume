package io.lume.iam.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * User management DTO records.
 */
public final class UserDtos {

    private UserDtos() {
    }

    public record UserResponse(
        Long id,
        Long deptId,
        String deptName,
        String username,
        String nickname,
        String email,
        String phone,
        String avatar,
        String status,
        List<Long> roleIds,
        OffsetDateTime lastLoginAt,
        OffsetDateTime createdAt
    ) {
    }

    public record CreateUserRequest(
        Long deptId,
        @NotBlank(message = "用户名不能为空") @Size(min = 3, max = 64) String username,
        @NotBlank(message = "初始密码不能为空") @Size(min = 8, max = 64) String password,
        @NotBlank(message = "昵称不能为空") @Size(max = 64) String nickname,
        @Email(message = "邮箱格式不正确") @Size(max = 128) String email,
        @Size(max = 32) String phone,
        @Pattern(regexp = "^(ACTIVE|DISABLED)?$", message = "状态必须为 ACTIVE 或 DISABLED") String status,
        List<@NotNull Long> roleIds
    ) {
    }

    public record UpdateUserRequest(
        Long deptId,
        @NotBlank(message = "昵称不能为空") @Size(max = 64) String nickname,
        @Email(message = "邮箱格式不正确") @Size(max = 128) String email,
        @Size(max = 32) String phone,
        @Pattern(regexp = "^(ACTIVE|DISABLED)?$", message = "状态必须为 ACTIVE 或 DISABLED") String status,
        List<@NotNull Long> roleIds
    ) {
    }

    public record ResetPasswordRequest(
        @NotBlank(message = "新密码不能为空") @Size(min = 8, max = 64) String newPassword
    ) {
    }

    public record CsvImportResult(
        int total,
        int created,
        int updated,
        int skipped,
        List<String> errors
    ) {
    }
}
