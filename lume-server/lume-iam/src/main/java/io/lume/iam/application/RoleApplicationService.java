package io.lume.iam.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.framework.persistence.DataScopeQueryHelper;
import io.lume.framework.security.DataScopePolicy;
import io.lume.framework.security.LoginUser;
import io.lume.framework.security.SecurityContext;
import io.lume.iam.api.IamErrorCode;
import io.lume.iam.domain.enums.ResourceStatus;
import io.lume.iam.infrastructure.persistence.mapper.RoleDeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMenuMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserRoleMapper;
import io.lume.iam.infrastructure.persistence.po.RoleDeptPO;
import io.lume.iam.infrastructure.persistence.po.RoleMenuPO;
import io.lume.iam.infrastructure.persistence.po.RolePO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import io.lume.iam.infrastructure.persistence.po.UserRolePO;
import io.lume.iam.web.dto.OrgDtos.RoleMemberResponse;
import io.lume.iam.web.dto.OrgDtos.RoleResponse;
import io.lume.iam.web.dto.OrgDtos.UpsertRoleRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RBAC role management, custom data-scope department mapping, and bidirectional role-member assignment service.
 */
@Service
@RequiredArgsConstructor
public class RoleApplicationService {

    private static final Set<String> ALLOWED_DATA_SCOPES = Set.of("ALL", "CUSTOM", "DEPT", "DEPT_AND_CHILD", "SELF");

    private final RoleMapper roleMapper;
    private final RoleMenuMapper roleMenuMapper;
    private final RoleDeptMapper roleDeptMapper;
    private final UserRoleMapper userRoleMapper;
    private final UserMapper userMapper;
    private final UserSessionSynchronizer sessionSynchronizer;
    private final DataScopeResolver dataScopeResolver;
    private final IamPrivilegeGuard privilegeGuard;

    public PageResult<RoleResponse> page(PageQuery pageQuery, String keyword, String status) {
        LambdaQueryWrapper<RolePO> wrapper = new LambdaQueryWrapper<RolePO>()
            .eq(status != null && !status.isBlank(), RolePO::getStatus, status)
            .and(keyword != null && !keyword.isBlank(), w -> w
                .like(RolePO::getName, keyword)
                .or().like(RolePO::getCode, keyword))
            .orderByAsc(RolePO::getSortOrder, RolePO::getId);

        var page = roleMapper.selectPage(pageQuery.toMybatisPage(), wrapper);
        List<Long> roleIds = page.getRecords().stream().map(RolePO::getId).toList();
        Map<Long, List<Long>> menuIdsByRole = roleIds.isEmpty()
            ? Map.of()
            : roleMenuMapper.selectList(new LambdaQueryWrapper<RoleMenuPO>().in(RoleMenuPO::getRoleId, roleIds))
                .stream()
                .collect(Collectors.groupingBy(RoleMenuPO::getRoleId,
                    Collectors.mapping(RoleMenuPO::getMenuId, Collectors.toList())));
        Map<Long, List<Long>> deptIdsByRole = roleIds.isEmpty()
            ? Map.of()
            : roleDeptMapper.selectList(new LambdaQueryWrapper<RoleDeptPO>().in(RoleDeptPO::getRoleId, roleIds))
                .stream()
                .collect(Collectors.groupingBy(RoleDeptPO::getRoleId,
                    Collectors.mapping(RoleDeptPO::getDeptId, Collectors.toList())));

        return PageResult.from(page, po -> toResponse(
            po,
            menuIdsByRole.getOrDefault(po.getId(), List.of()),
            deptIdsByRole.getOrDefault(po.getId(), List.of())
        ));
    }

    public List<RoleResponse> listAllActive() {
        return roleMapper.selectList(new LambdaQueryWrapper<RolePO>()
                .eq(RolePO::getStatus, ResourceStatus.ACTIVE.name())
                .orderByAsc(RolePO::getSortOrder))
            .stream()
            .map(po -> toResponse(po, List.of(), List.of()))
            .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(UpsertRoleRequest req) {
        String code = req.code().trim().toUpperCase();
        if (LoginUser.SUPER_ADMIN_ROLE.equals(code)) {
            throw new BizException(IamErrorCode.PROTECTED_RESOURCE);
        }
        Long exists = roleMapper.selectCount(new LambdaQueryWrapper<RolePO>().eq(RolePO::getCode, code));
        if (exists != null && exists > 0) {
            throw new BizException(IamErrorCode.ROLE_CODE_EXISTS);
        }
        String dataScope = resolveDataScope(req.dataScope(), "SELF");
        List<Long> effectiveDeptIds = "CUSTOM".equals(dataScope)
            ? (req.deptIds() == null ? List.of() : req.deptIds())
            : List.of();
        DataScopePolicy callerPolicy = dataScopeResolver.resolveCurrentPolicy();
        privilegeGuard.assertRoleDefinitionAllowed(callerPolicy, dataScope, req.menuIds(), effectiveDeptIds);

        RolePO po = new RolePO();
        po.setCode(code);
        po.setName(req.name().trim());
        po.setDataScope(dataScope);
        po.setSortOrder(req.sortOrder() == null ? 0 : req.sortOrder());
        po.setStatus(resolveStatus(req.status(), ResourceStatus.ACTIVE));
        po.setDescription(trimToNull(req.description()));
        roleMapper.insert(po);

        replaceRoleMenus(po.getId(), req.menuIds());
        replaceRoleDepts(po.getId(), effectiveDeptIds);
        return po.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, UpsertRoleRequest req) {
        RolePO existing = roleMapper.selectById(id);
        if (existing == null) {
            throw new BizException(IamErrorCode.ROLE_NOT_FOUND);
        }
        DataScopePolicy callerPolicy = dataScopeResolver.resolveCurrentPolicy();
        privilegeGuard.assertCanManageRole(existing, callerPolicy);

        String nextStatus = resolveStatus(req.status(), ResourceStatus.valueOf(existing.getStatus()));
        if (privilegeGuard.isSuperAdminRole(existing) && !ResourceStatus.ACTIVE.name().equals(nextStatus)) {
            throw new BizException(IamErrorCode.PROTECTED_RESOURCE);
        }

        String nextDataScope = resolveDataScope(req.dataScope(), existing.getDataScope());
        List<Long> effectiveMenuIds = req.menuIds() != null
            ? req.menuIds()
            : roleMenuMapper.selectList(new LambdaQueryWrapper<RoleMenuPO>().eq(RoleMenuPO::getRoleId, id))
                .stream()
                .map(RoleMenuPO::getMenuId)
                .toList();
        List<Long> effectiveDeptIds;
        if ("CUSTOM".equals(nextDataScope)) {
            effectiveDeptIds = req.deptIds() != null
                ? req.deptIds()
                : roleDeptMapper.selectList(new LambdaQueryWrapper<RoleDeptPO>().eq(RoleDeptPO::getRoleId, id))
                    .stream()
                    .map(RoleDeptPO::getDeptId)
                    .toList();
        } else {
            effectiveDeptIds = List.of();
        }

        privilegeGuard.assertRoleDefinitionAllowed(callerPolicy, nextDataScope, effectiveMenuIds, effectiveDeptIds);
        assertBoundUsersMutableForRoleChange(id, nextDataScope, callerPolicy);

        existing.setName(req.name().trim());
        existing.setDataScope(nextDataScope);
        if (req.sortOrder() != null) {
            existing.setSortOrder(req.sortOrder());
        }
        existing.setStatus(nextStatus);
        existing.setDescription(trimToNull(req.description()));
        roleMapper.updateById(existing);

        if (req.menuIds() != null) {
            replaceRoleMenus(id, req.menuIds());
        }
        if (!"CUSTOM".equals(nextDataScope)) {
            replaceRoleDepts(id, List.of());
        } else if (req.deptIds() != null) {
            replaceRoleDepts(id, req.deptIds());
        }
        sessionSynchronizer.refreshRoleSessions(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (id == DefaultAdminBootstrap.SUPER_ADMIN_ROLE_ID) {
            throw new BizException(IamErrorCode.PROTECTED_RESOURCE);
        }
        RolePO existing = roleMapper.selectById(id);
        if (existing != null) {
            if (privilegeGuard.isSuperAdminRole(existing)) {
                throw new BizException(IamErrorCode.PROTECTED_RESOURCE);
            }
            DataScopePolicy callerPolicy = dataScopeResolver.resolveCurrentPolicy();
            privilegeGuard.assertCanManageRole(existing, callerPolicy);
            assertBoundUsersMutableForRoleChange(id, null, callerPolicy);
        }
        List<Long> affectedUserIds = userRoleMapper.selectList(
                new LambdaQueryWrapper<UserRolePO>().eq(UserRolePO::getRoleId, id))
            .stream()
            .map(UserRolePO::getUserId)
            .distinct()
            .toList();

        roleMenuMapper.delete(new LambdaQueryWrapper<RoleMenuPO>().eq(RoleMenuPO::getRoleId, id));
        roleDeptMapper.delete(new LambdaQueryWrapper<RoleDeptPO>().eq(RoleDeptPO::getRoleId, id));
        userRoleMapper.delete(new LambdaQueryWrapper<UserRolePO>().eq(UserRolePO::getRoleId, id));
        roleMapper.deleteById(id);

        for (Long userId : affectedUserIds) {
            sessionSynchronizer.refreshUserSession(userId);
        }
    }

    public PageResult<RoleMemberResponse> pageAssignedUsers(Long roleId, PageQuery pageQuery, String keyword) {
        requireRole(roleId);
        LambdaQueryWrapper<UserPO> wrapper = new LambdaQueryWrapper<UserPO>()
            .exists("SELECT 1 FROM iam_user_role ur WHERE ur.user_id = iam_user.id AND ur.role_id = {0}", roleId)
            .and(keyword != null && !keyword.isBlank(), w -> w
                .like(UserPO::getUsername, keyword)
                .or().like(UserPO::getNickname, keyword))
            .orderByDesc(UserPO::getCreatedAt);
        DataScopeQueryHelper.apply(wrapper, dataScopeResolver.resolveCurrentPolicy(), UserPO::getDeptId, UserPO::getId);
        var page = userMapper.selectPage(pageQuery.toMybatisPage(), wrapper);
        return PageResult.from(page, RoleApplicationService::toMemberResponse);
    }

    public PageResult<RoleMemberResponse> pageUnassignedUsers(Long roleId, PageQuery pageQuery, String keyword) {
        requireRole(roleId);
        LambdaQueryWrapper<UserPO> wrapper = new LambdaQueryWrapper<UserPO>()
            .notExists("SELECT 1 FROM iam_user_role ur WHERE ur.user_id = iam_user.id AND ur.role_id = {0}", roleId)
            .and(keyword != null && !keyword.isBlank(), w -> w
                .like(UserPO::getUsername, keyword)
                .or().like(UserPO::getNickname, keyword))
            .orderByDesc(UserPO::getCreatedAt);
        DataScopeQueryHelper.apply(wrapper, dataScopeResolver.resolveCurrentPolicy(), UserPO::getDeptId, UserPO::getId);
        var page = userMapper.selectPage(pageQuery.toMybatisPage(), wrapper);
        return PageResult.from(page, RoleApplicationService::toMemberResponse);
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignUsers(Long roleId, List<Long> userIds) {
        RolePO role = requireRole(roleId);
        DataScopePolicy callerPolicy = dataScopeResolver.resolveCurrentPolicy();
        privilegeGuard.assertCanManageRole(role, callerPolicy);
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        List<Long> cleanIds = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (cleanIds.isEmpty()) {
            return;
        }
        privilegeGuard.assertCanChangeSelfRoleMembership(cleanIds);
        List<UserPO> targets = assertTargetUsersMutableWithinPolicy(cleanIds, callerPolicy);
        privilegeGuard.assertCanAssignRoleToUsers(role, targets, callerPolicy);

        Set<Long> existing = new HashSet<>();
        for (int i = 0; i < cleanIds.size(); i += 1000) {
            List<Long> batch = cleanIds.subList(i, Math.min(i + 1000, cleanIds.size()));
            userRoleMapper.selectList(new LambdaQueryWrapper<UserRolePO>()
                    .eq(UserRolePO::getRoleId, roleId)
                    .in(UserRolePO::getUserId, batch))
                .stream()
                .map(UserRolePO::getUserId)
                .forEach(existing::add);
        }
        List<Long> newlyAssigned = cleanIds.stream()
            .filter(uid -> !existing.contains(uid))
            .toList();
        for (Long uid : newlyAssigned) {
            userRoleMapper.insert(new UserRolePO(uid, roleId));
            sessionSynchronizer.refreshUserSession(uid);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void unassignUsers(Long roleId, List<Long> userIds) {
        RolePO role = requireRole(roleId);
        DataScopePolicy callerPolicy = dataScopeResolver.resolveCurrentPolicy();
        privilegeGuard.assertCanManageRole(role, callerPolicy);
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        List<Long> cleanIds = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (cleanIds.isEmpty()) {
            return;
        }
        if (privilegeGuard.isSuperAdminRole(role) && cleanIds.contains(DefaultAdminBootstrap.SUPER_ADMIN_USER_ID)) {
            throw new BizException(IamErrorCode.PROTECTED_RESOURCE);
        }
        privilegeGuard.assertCanChangeSelfRoleMembership(cleanIds);
        assertTargetUsersMutableWithinPolicy(cleanIds, callerPolicy);

        userRoleMapper.delete(new LambdaQueryWrapper<UserRolePO>()
            .eq(UserRolePO::getRoleId, roleId)
            .in(UserRolePO::getUserId, cleanIds));
        for (Long uid : cleanIds) {
            sessionSynchronizer.refreshUserSession(uid);
        }
    }

    private void assertBoundUsersMutableForRoleChange(Long roleId, String nextDataScope, DataScopePolicy callerPolicy) {
        if (SecurityContext.isSuperAdmin()) {
            return;
        }
        List<Long> boundUserIds = userRoleMapper.selectList(
                new LambdaQueryWrapper<UserRolePO>().eq(UserRolePO::getRoleId, roleId))
            .stream()
            .map(UserRolePO::getUserId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        if (boundUserIds.isEmpty()) {
            return;
        }
        for (int i = 0; i < boundUserIds.size(); i += 1000) {
            List<Long> batchIds = boundUserIds.subList(i, Math.min(i + 1000, boundUserIds.size()));
            List<UserPO> boundUsers = userMapper.selectList(new LambdaQueryWrapper<UserPO>().in(UserPO::getId, batchIds));
            if (boundUsers == null || boundUsers.isEmpty()) {
                continue;
            }
            for (UserPO user : boundUsers) {
                if (callerPolicy == null || !callerPolicy.allowsUser(user.getId(), user.getDeptId())) {
                    throw new BizException(CommonErrorCode.FORBIDDEN, "该角色已绑定超出您数据权限范围的成员，无权修改或删除");
                }
                privilegeGuard.assertCanMutateUser(user.getId(), user.getDeptId(), callerPolicy);
            }
            if ("DEPT_AND_CHILD".equals(nextDataScope)) {
                privilegeGuard.assertCanAssignRoleToUsers(nextDataScope, boundUsers, callerPolicy);
            }
        }
    }

    private List<UserPO> assertTargetUsersMutableWithinPolicy(List<Long> userIds, DataScopePolicy callerPolicy) {
        List<UserPO> targets = userMapper.selectList(new LambdaQueryWrapper<UserPO>().in(UserPO::getId, userIds));
        if (targets.size() != userIds.size()) {
            throw new BizException(IamErrorCode.USER_NOT_FOUND);
        }
        for (UserPO target : targets) {
            if (callerPolicy == null || !callerPolicy.allowsUser(target.getId(), target.getDeptId())) {
                throw new BizException(CommonErrorCode.FORBIDDEN, "无权操作当前数据范围之外的成员");
            }
            privilegeGuard.assertCanMutateUser(target.getId(), target.getDeptId(), callerPolicy);
        }
        return targets;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String resolveStatus(String raw, ResourceStatus fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback.name();
        }
        try {
            return ResourceStatus.valueOf(raw.trim()).name();
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "状态值必须为 ACTIVE 或 DISABLED");
        }
    }

    private static String resolveDataScope(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String normalized = raw.trim();
        if (!ALLOWED_DATA_SCOPES.contains(normalized)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "不支持的数据权限范围: " + normalized);
        }
        return normalized;
    }

    private RolePO requireRole(Long roleId) {
        RolePO role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BizException(IamErrorCode.ROLE_NOT_FOUND);
        }
        return role;
    }

    private void replaceRoleMenus(Long roleId, List<Long> menuIds) {
        roleMenuMapper.delete(new LambdaQueryWrapper<RoleMenuPO>().eq(RoleMenuPO::getRoleId, roleId));
        if (menuIds == null || menuIds.isEmpty()) {
            return;
        }
        menuIds.stream()
            .filter(Objects::nonNull)
            .distinct()
            .forEach(menuId -> roleMenuMapper.insert(new RoleMenuPO(roleId, menuId)));
    }

    private void replaceRoleDepts(Long roleId, List<Long> deptIds) {
        roleDeptMapper.delete(new LambdaQueryWrapper<RoleDeptPO>().eq(RoleDeptPO::getRoleId, roleId));
        if (deptIds == null || deptIds.isEmpty()) {
            return;
        }
        deptIds.stream()
            .filter(Objects::nonNull)
            .distinct()
            .forEach(deptId -> roleDeptMapper.insert(new RoleDeptPO(roleId, deptId)));
    }

    private static RoleResponse toResponse(RolePO po, List<Long> menuIds, List<Long> deptIds) {
        return new RoleResponse(
            po.getId(),
            po.getCode(),
            po.getName(),
            po.getDataScope(),
            po.getSortOrder() == null ? 0 : po.getSortOrder(),
            po.getStatus(),
            po.getDescription(),
            menuIds,
            deptIds,
            po.getCreatedAt()
        );
    }

    private static RoleMemberResponse toMemberResponse(UserPO po) {
        return new RoleMemberResponse(po.getId(), po.getUsername(), po.getNickname(), po.getEmail(), po.getStatus());
    }
}
