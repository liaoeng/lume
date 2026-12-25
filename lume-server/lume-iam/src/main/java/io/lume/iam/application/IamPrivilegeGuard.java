package io.lume.iam.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.security.DataScopePolicy;
import io.lume.framework.security.LoginUser;
import io.lume.framework.security.SecurityContext;
import io.lume.iam.infrastructure.persistence.mapper.DeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.MenuMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleDeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMenuMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserRoleMapper;
import io.lume.iam.infrastructure.persistence.po.DeptPO;
import io.lume.iam.infrastructure.persistence.po.MenuPO;
import io.lume.iam.infrastructure.persistence.po.RoleDeptPO;
import io.lume.iam.infrastructure.persistence.po.RoleMenuPO;
import io.lume.iam.infrastructure.persistence.po.RolePO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import io.lume.iam.infrastructure.persistence.po.UserRolePO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Centralized RBAC privilege-ceiling and super-admin protection guard for IAM write operations.
 * Prevents delegated sub-administrators from escalating privileges via role, menu, user, or session mutations.
 */
@Component
@RequiredArgsConstructor
public class IamPrivilegeGuard {

    private final RoleMapper roleMapper;
    private final RoleMenuMapper roleMenuMapper;
    private final RoleDeptMapper roleDeptMapper;
    private final MenuMapper menuMapper;
    private final UserRoleMapper userRoleMapper;
    private final DeptMapper deptMapper;

    public boolean roleExists(Long roleId) {
        return roleId != null && roleMapper.selectById(roleId) != null;
    }

    public boolean isSuperAdminRole(RolePO role) {
        if (role == null) {
            return false;
        }
        return Objects.equals(role.getId(), DefaultAdminBootstrap.SUPER_ADMIN_ROLE_ID)
            || LoginUser.SUPER_ADMIN_ROLE.equals(role.getCode());
    }

    public boolean isSuperAdminUser(Long userId) {
        if (userId == null) {
            return false;
        }
        if (Objects.equals(userId, DefaultAdminBootstrap.SUPER_ADMIN_USER_ID)) {
            return true;
        }
        Long superBinding = userRoleMapper.selectCount(new LambdaQueryWrapper<UserRolePO>()
            .eq(UserRolePO::getUserId, userId)
            .eq(UserRolePO::getRoleId, DefaultAdminBootstrap.SUPER_ADMIN_ROLE_ID));
        if (superBinding != null && superBinding > 0) {
            return true;
        }
        List<RolePO> activeRoles = roleMapper.selectActiveByUserId(userId);
        return activeRoles != null && activeRoles.stream().anyMatch(this::isSuperAdminRole);
    }

    public void assertCanMutateUser(Long targetUserId, Long targetDeptId, DataScopePolicy callerPolicy) {
        if (SecurityContext.isSuperAdmin()) {
            return;
        }
        if (isSuperAdminUser(targetUserId)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "仅超级管理员可操作超级管理员账号");
        }
        if (targetUserId == null) {
            return;
        }
        LoginUser caller = requireCaller();
        if (Objects.equals(caller.userId(), targetUserId)) {
            return;
        }
        List<RolePO> targetRoles = roleMapper.selectAllByUserId(targetUserId);
        if (targetRoles != null) {
            for (RolePO role : targetRoles) {
                assertCanManageRole(role, callerPolicy);
                if ("DEPT_AND_CHILD".equals(role.getDataScope())) {
                    assertTargetDeptSubtreeWithinCaller(targetDeptId, callerPolicy);
                }
            }
        }
    }

    public boolean canMutateUser(Long targetUserId, Long targetDeptId, DataScopePolicy callerPolicy) {
        try {
            assertCanMutateUser(targetUserId, targetDeptId, callerPolicy);
            return true;
        } catch (BizException ex) {
            return false;
        }
    }

    public void assertCanManageRole(RolePO role, DataScopePolicy callerPolicy) {
        if (role == null || SecurityContext.isSuperAdmin()) {
            return;
        }
        if (isSuperAdminRole(role)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "仅超级管理员可变更超级管理员角色");
        }
        LoginUser caller = requireCaller();
        List<Long> menuIds = roleMenuMapper.selectList(new LambdaQueryWrapper<RoleMenuPO>()
                .eq(RoleMenuPO::getRoleId, role.getId()))
            .stream()
            .map(RoleMenuPO::getMenuId)
            .toList();
        List<Long> deptIds = roleDeptMapper.selectList(new LambdaQueryWrapper<RoleDeptPO>()
                .eq(RoleDeptPO::getRoleId, role.getId()))
            .stream()
            .map(RoleDeptPO::getDeptId)
            .toList();
        assertRoleDefinitionWithinCaller(caller, callerPolicy, role.getDataScope(), menuIds, deptIds);
    }

    public void assertRoleDefinitionAllowed(
        DataScopePolicy callerPolicy,
        String targetDataScope,
        Collection<Long> targetMenuIds,
        Collection<Long> targetDeptIds
    ) {
        if (SecurityContext.isSuperAdmin()) {
            return;
        }
        LoginUser caller = requireCaller();
        assertRoleDefinitionWithinCaller(caller, callerPolicy, targetDataScope, targetMenuIds, targetDeptIds);
    }

    public void assertCanAssignRoles(
        Long targetUserId,
        Long targetDeptId,
        Collection<Long> requestedRoleIds,
        Collection<Long> currentRoleIds,
        DataScopePolicy callerPolicy
    ) {
        if (SecurityContext.isSuperAdmin()) {
            return;
        }
        if (requestedRoleIds != null && requestedRoleIds.contains(DefaultAdminBootstrap.SUPER_ADMIN_ROLE_ID)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "仅超级管理员可分配超级管理员角色");
        }
        LoginUser caller = requireCaller();
        if (targetUserId != null && Objects.equals(caller.userId(), targetUserId)) {
            Set<Long> reqSet = toCleanSet(requestedRoleIds);
            Set<Long> curSet = toCleanSet(currentRoleIds);
            if (!reqSet.equals(curSet)) {
                throw new BizException(CommonErrorCode.FORBIDDEN, "不允许修改自身绑定的角色");
            }
            assertTargetDeptMoveSafeForExistingRoles(targetUserId, targetDeptId, callerPolicy);
            return;
        }
        Set<Long> cleanRoleIds = toCleanSet(requestedRoleIds);
        if (cleanRoleIds.isEmpty()) {
            return;
        }
        List<RolePO> roles = roleMapper.selectList(new LambdaQueryWrapper<RolePO>().in(RolePO::getId, cleanRoleIds));
        for (RolePO role : roles) {
            assertCanManageRole(role, callerPolicy);
            if ("DEPT_AND_CHILD".equals(role.getDataScope())) {
                assertTargetDeptSubtreeWithinCaller(targetDeptId, callerPolicy);
            }
        }
    }

    public void assertCanAssignRoleToUsers(String roleDataScope, Collection<UserPO> targets, DataScopePolicy callerPolicy) {
        if (targets == null || targets.isEmpty() || SecurityContext.isSuperAdmin()) {
            return;
        }
        if ("DEPT_AND_CHILD".equals(roleDataScope)) {
            for (UserPO target : targets) {
                assertTargetDeptSubtreeWithinCaller(target.getDeptId(), callerPolicy);
            }
        }
    }

    public void assertCanAssignRoleToUsers(RolePO role, Collection<UserPO> targets, DataScopePolicy callerPolicy) {
        if (role == null) {
            return;
        }
        assertCanAssignRoleToUsers(role.getDataScope(), targets, callerPolicy);
    }

    public void assertTargetDeptMoveSafeForExistingRoles(Long targetUserId, Long newDeptId, DataScopePolicy callerPolicy) {
        if (targetUserId == null || SecurityContext.isSuperAdmin() || (callerPolicy != null && callerPolicy.isUnrestricted())) {
            return;
        }
        List<RolePO> boundRoles = roleMapper.selectAllByUserId(targetUserId);
        if (boundRoles != null && boundRoles.stream().anyMatch(r -> "DEPT_AND_CHILD".equals(r.getDataScope()))) {
            assertTargetDeptSubtreeWithinCaller(newDeptId, callerPolicy);
        }
    }

    private void assertTargetDeptSubtreeWithinCaller(Long targetDeptId, DataScopePolicy callerPolicy) {
        if (targetDeptId == null || (callerPolicy != null && callerPolicy.isUnrestricted())) {
            return;
        }
        if (callerPolicy == null || !callerPolicy.allowsDept(targetDeptId)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "无权在当前数据范围之外授予部门及子部门权限");
        }
        String token = String.valueOf(targetDeptId);
        List<DeptPO> allDepts = deptMapper.selectList(null);
        if (allDepts == null) {
            return;
        }
        for (DeptPO dept : allDepts) {
            String ancestors = dept.getAncestors();
            if (ancestors == null || ancestors.isBlank()) {
                continue;
            }
            for (String part : ancestors.split(",")) {
                if (token.equals(part)) {
                    if (!callerPolicy.allowsDept(dept.getId())) {
                        throw new BizException(CommonErrorCode.FORBIDDEN, "目标成员所属部门包含超出您数据范围的子部门，无法授予 DEPT_AND_CHILD 角色");
                    }
                    break;
                }
            }
        }
    }

    public void assertCanChangeSelfRoleMembership(Collection<Long> targetUserIds) {
        if (SecurityContext.isSuperAdmin() || targetUserIds == null || targetUserIds.isEmpty()) {
            return;
        }
        LoginUser caller = requireCaller();
        if (targetUserIds.contains(caller.userId())) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "不允许修改自身绑定的角色");
        }
    }

    public void assertMenuPermissionWithinCaller(String permission) {
        if (permission == null || permission.isBlank() || SecurityContext.isSuperAdmin()) {
            return;
        }
        LoginUser caller = requireCaller();
        Set<String> perms = caller.permissions() == null ? Set.of() : caller.permissions();
        if (!perms.contains(permission)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "无权操作超出自身权限范围的菜单权限: " + permission);
        }
    }

    private void assertRoleDefinitionWithinCaller(
        LoginUser caller,
        DataScopePolicy callerPolicy,
        String targetDataScope,
        Collection<Long> targetMenuIds,
        Collection<Long> targetDeptIds
    ) {
        assertDataScopeWithinCaller(caller, callerPolicy, targetDataScope, targetDeptIds);
        assertMenusWithinCaller(caller, targetMenuIds);
    }

    private void assertDataScopeWithinCaller(
        LoginUser caller,
        DataScopePolicy callerPolicy,
        String targetDataScope,
        Collection<Long> targetDeptIds
    ) {
        if (callerPolicy == null) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "无权配置超出自身数据范围的角色");
        }
        if (callerPolicy.isUnrestricted()) {
            return;
        }
        String normalized = targetDataScope == null || targetDataScope.isBlank() ? "SELF" : targetDataScope.trim();
        switch (normalized) {
            case "SELF" -> {
                // Always allowed as narrowest scope
            }
            case "ALL" -> throw new BizException(CommonErrorCode.FORBIDDEN, "无权授予全部数据权限（ALL）");
            case "CUSTOM" -> {
                if (targetDeptIds == null) {
                    throw new BizException(CommonErrorCode.FORBIDDEN, "自定义数据权限必须提供有效的部门列表");
                }
                for (Long deptId : targetDeptIds) {
                    if (deptId != null && !callerPolicy.allowsDept(deptId)) {
                        throw new BizException(CommonErrorCode.FORBIDDEN, "无权授予当前数据范围之外的自定义部门权限");
                    }
                }
            }
            case "DEPT" -> {
                List<RolePO> callerRoles = roleMapper.selectActiveByUserId(caller.userId());
                boolean hasDeptScope = callerRoles != null && callerRoles.stream()
                    .anyMatch(r -> "ALL".equals(r.getDataScope())
                        || "DEPT_AND_CHILD".equals(r.getDataScope())
                        || "DEPT".equals(r.getDataScope()));
                if (!hasDeptScope) {
                    throw new BizException(CommonErrorCode.FORBIDDEN, "无权授予超出自身数据范围的部门权限（DEPT）");
                }
            }
            case "DEPT_AND_CHILD" -> {
                List<RolePO> callerRoles = roleMapper.selectActiveByUserId(caller.userId());
                boolean hasDeptAndChild = callerRoles != null && callerRoles.stream()
                    .anyMatch(r -> "ALL".equals(r.getDataScope()) || "DEPT_AND_CHILD".equals(r.getDataScope()));
                if (!hasDeptAndChild) {
                    throw new BizException(CommonErrorCode.FORBIDDEN, "无权授予超出自身数据范围的部门及子部门权限（DEPT_AND_CHILD）");
                }
            }
            default -> throw new BizException(CommonErrorCode.FORBIDDEN, "不支持的数据权限范围: " + normalized);
        }
    }

    private void assertMenusWithinCaller(LoginUser caller, Collection<Long> targetMenuIds) {
        Set<Long> cleanMenuIds = toCleanSet(targetMenuIds);
        if (cleanMenuIds.isEmpty()) {
            return;
        }
        Set<String> callerPerms = caller.permissions() == null ? Set.of() : caller.permissions();
        List<MenuPO> menus = menuMapper.selectList(new LambdaQueryWrapper<MenuPO>().in(MenuPO::getId, cleanMenuIds));
        for (MenuPO menu : menus) {
            String perm = menu.getPermission();
            if (perm != null && !perm.isBlank() && !callerPerms.contains(perm)) {
                throw new BizException(CommonErrorCode.FORBIDDEN, "无权授予超出自身权限范围的功能权限: " + perm);
            }
        }
    }

    private static LoginUser requireCaller() {
        return SecurityContext.currentUserOptional()
            .orElseThrow(() -> new BizException(CommonErrorCode.FORBIDDEN, "当前会话缺少权限上下文"));
    }

    private static Set<Long> toCleanSet(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        Set<Long> result = new HashSet<>();
        for (Long id : ids) {
            if (id != null) {
                result.add(id);
            }
        }
        return result;
    }
}
