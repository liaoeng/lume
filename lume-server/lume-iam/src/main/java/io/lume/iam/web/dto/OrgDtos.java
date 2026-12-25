package io.lume.iam.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Role, Menu, Department, and LoginLog DTO records.
 */
public final class OrgDtos {

    private OrgDtos() {
    }

    public record RoleResponse(
        Long id,
        String code,
        String name,
        String dataScope,
        int sortOrder,
        String status,
        String description,
        List<Long> menuIds,
        List<Long> deptIds,
        OffsetDateTime createdAt
    ) {
    }

    public record UpsertRoleRequest(
        @NotBlank(message = "角色编码不能为空") @Size(max = 64) String code,
        @NotBlank(message = "角色名称不能为空") @Size(max = 64) String name,
        @Pattern(regexp = "^(ALL|CUSTOM|DEPT|DEPT_AND_CHILD|SELF)?$", message = "数据权限范围不合法") String dataScope,
        Integer sortOrder,
        @Pattern(regexp = "^(ACTIVE|DISABLED)?$", message = "状态必须为 ACTIVE 或 DISABLED") String status,
        @Size(max = 255) String description,
        List<@NotNull Long> menuIds,
        List<@NotNull Long> deptIds
    ) {
    }

    public record RoleMembersRequest(
        List<@NotNull Long> userIds
    ) {
    }

    public record RoleMemberResponse(
        Long id,
        String username,
        String nickname,
        String email,
        String status
    ) {
    }

    public record UpsertMenuRequest(
        Long parentId,
        @NotBlank(message = "菜单类型不能为空")
        @Pattern(regexp = "^(DIRECTORY|MENU|BUTTON)$", message = "菜单类型必须为 DIRECTORY / MENU / BUTTON") String type,
        @NotBlank(message = "菜单标题不能为空") @Size(max = 64) String title,
        @Size(max = 200) String path,
        @Size(max = 200) String component,
        @Size(max = 128) String permission,
        @Size(max = 64) String icon,
        Integer sortOrder,
        Boolean visible,
        @Pattern(regexp = "^(ACTIVE|DISABLED)?$", message = "状态必须为 ACTIVE 或 DISABLED") String status
    ) {
    }

    public record DeptNodeResponse(
        Long id,
        Long parentId,
        String name,
        int sortOrder,
        String leader,
        String status,
        OffsetDateTime createdAt,
        List<DeptNodeResponse> children
    ) {
    }

    public record UpsertDeptRequest(
        Long parentId,
        @NotBlank(message = "部门名称不能为空") @Size(max = 64) String name,
        Integer sortOrder,
        @Size(max = 64) String leader,
        @Pattern(regexp = "^(ACTIVE|DISABLED)?$", message = "状态必须为 ACTIVE 或 DISABLED") String status
    ) {
    }

    public record LoginLogResponse(
        Long id,
        String username,
        String clientIp,
        String userAgent,
        boolean success,
        String message,
        OffsetDateTime loginAt
    ) {
    }
}
