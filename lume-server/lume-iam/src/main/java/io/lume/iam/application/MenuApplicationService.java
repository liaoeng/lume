package io.lume.iam.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.iam.api.IamErrorCode;
import io.lume.iam.domain.enums.MenuType;
import io.lume.iam.domain.enums.ResourceStatus;
import io.lume.iam.infrastructure.persistence.mapper.MenuMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMenuMapper;
import io.lume.iam.infrastructure.persistence.po.MenuPO;
import io.lume.iam.infrastructure.persistence.po.RoleMenuPO;
import io.lume.iam.web.dto.AuthDtos.MenuNodeResponse;
import io.lume.iam.web.dto.OrgDtos.UpsertMenuRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Navigation menu and RBAC permission node management service with hierarchy cycle protection.
 */
@Service
@RequiredArgsConstructor
public class MenuApplicationService {

    private static final Pattern SAFE_PERMISSION_PATTERN = Pattern.compile("^[a-z0-9]+(?::[a-z0-9_-]+)+$");

    private final MenuMapper menuMapper;
    private final RoleMenuMapper roleMenuMapper;
    private final UserSessionSynchronizer sessionSynchronizer;
    private final IamPrivilegeGuard privilegeGuard;

    public List<MenuNodeResponse> listTree() {
        List<MenuPO> all = menuMapper.selectList(new LambdaQueryWrapper<MenuPO>()
            .orderByAsc(MenuPO::getSortOrder, MenuPO::getId));
        return buildTree(all);
    }

    public List<MenuNodeResponse> listNavigationForUser(Long userId, boolean superAdmin) {
        List<MenuPO> allActive = menuMapper.selectList(new LambdaQueryWrapper<MenuPO>()
            .eq(MenuPO::getStatus, ResourceStatus.ACTIVE.name())
            .orderByAsc(MenuPO::getSortOrder, MenuPO::getId));

        List<MenuPO> granted = superAdmin ? allActive : menuMapper.selectActiveByUserId(userId);
        List<MenuPO> navItems = includeAncestorDirectories(granted, allActive).stream()
            .filter(m -> !MenuType.BUTTON.name().equals(m.getType()))
            .filter(m -> Boolean.TRUE.equals(m.getVisible()))
            .toList();
        return buildTree(navItems);
    }

    /**
     * Ensures that if a role was granted a child MENU without explicitly selecting its parent DIRECTORY,
     * the ancestor DIRECTORY chain is still included so the navigation tree never drops granted pages.
     */
    private List<MenuPO> includeAncestorDirectories(List<MenuPO> granted, List<MenuPO> allActive) {
        Map<Long, MenuPO> byId = new LinkedHashMap<>();
        for (MenuPO menu : allActive) {
            byId.put(menu.getId(), menu);
        }
        Map<Long, MenuPO> resolved = new LinkedHashMap<>();
        for (MenuPO item : granted) {
            resolved.putIfAbsent(item.getId(), item);
            Long parentId = item.getParentId();
            Set<Long> guard = new HashSet<>();
            while (parentId != null && parentId != 0L && guard.add(parentId)) {
                MenuPO parent = byId.get(parentId);
                if (parent == null) {
                    break;
                }
                resolved.putIfAbsent(parent.getId(), parent);
                parentId = parent.getParentId();
            }
        }
        return new ArrayList<>(resolved.values());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(UpsertMenuRequest req) {
        String normalizedPermission = normalizeAndValidatePermission(req.permission());
        privilegeGuard.assertMenuPermissionWithinCaller(normalizedPermission);

        long parentId = req.parentId() == null ? 0L : req.parentId();
        if (parentId != 0L && menuMapper.selectById(parentId) == null) {
            throw new BizException(IamErrorCode.MENU_NOT_FOUND);
        }
        MenuPO po = new MenuPO();
        applyFields(po, req, normalizedPermission, true);
        menuMapper.insert(po);
        return po.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, UpsertMenuRequest req) {
        MenuPO existing = menuMapper.selectById(id);
        if (existing == null) {
            throw new BizException(IamErrorCode.MENU_NOT_FOUND);
        }
        String normalizedPermission = normalizeAndValidatePermission(req.permission());
        privilegeGuard.assertMenuPermissionWithinCaller(existing.getPermission());
        privilegeGuard.assertMenuPermissionWithinCaller(normalizedPermission);

        long parentId = req.parentId() == null ? 0L : req.parentId();
        if (parentId == id) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "上级菜单不能为当前菜单自身");
        }
        if (parentId != 0L && createsCycle(id, parentId)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "上级菜单不能为当前菜单的子节点");
        }
        long existingParentId = existing.getParentId() == null ? 0L : existing.getParentId();
        boolean parentChanged = !Objects.equals(existingParentId, parentId);
        boolean statusChanged = req.status() != null && !req.status().isBlank() && !Objects.equals(existing.getStatus(), req.status());
        boolean permissionImpact = !Objects.equals(existing.getPermission(), normalizedPermission)
            || parentChanged
            || statusChanged;

        if (parentChanged && parentId != 0L) {
            assertAncestorChainWithinCaller(parentId);
        }
        if (permissionImpact) {
            assertSubtreePermissionsWithinCaller(id);
        }

        applyFields(existing, req, normalizedPermission, false);
        menuMapper.updateById(existing);
        if (permissionImpact) {
            refreshBoundRoleSessions(id);
        }
    }

    private void assertAncestorChainWithinCaller(Long startParentId) {
        Set<Long> visited = new HashSet<>();
        Long cursor = startParentId;
        while (cursor != null && cursor != 0L && visited.add(cursor)) {
            MenuPO ancestor = menuMapper.selectById(cursor);
            if (ancestor == null) {
                throw new BizException(IamErrorCode.MENU_NOT_FOUND);
            }
            privilegeGuard.assertMenuPermissionWithinCaller(ancestor.getPermission());
            cursor = ancestor.getParentId();
        }
    }

    private void assertSubtreePermissionsWithinCaller(Long rootMenuId) {
        List<MenuPO> allMenus = menuMapper.selectList(null);
        if (allMenus == null || allMenus.isEmpty()) {
            return;
        }
        Map<Long, MenuPO> byId = new LinkedHashMap<>();
        for (MenuPO menu : allMenus) {
            if (menu.getId() != null) {
                byId.put(menu.getId(), menu);
            }
        }
        for (Long nodeId : collectSubtreeMenuIds(rootMenuId, allMenus)) {
            MenuPO node = byId.get(nodeId);
            if (node != null) {
                privilegeGuard.assertMenuPermissionWithinCaller(node.getPermission());
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        MenuPO existing = menuMapper.selectById(id);
        if (existing != null) {
            privilegeGuard.assertMenuPermissionWithinCaller(existing.getPermission());
        }
        Long childCount = menuMapper.selectCount(new LambdaQueryWrapper<MenuPO>().eq(MenuPO::getParentId, id));
        if (childCount != null && childCount > 0) {
            throw new BizException(IamErrorCode.MENU_HAS_CHILDREN);
        }
        List<Long> affectedRoleIds = roleMenuMapper.selectList(
                new LambdaQueryWrapper<RoleMenuPO>().eq(RoleMenuPO::getMenuId, id))
            .stream()
            .map(RoleMenuPO::getRoleId)
            .distinct()
            .toList();
        roleMenuMapper.delete(new LambdaQueryWrapper<RoleMenuPO>().eq(RoleMenuPO::getMenuId, id));
        menuMapper.deleteById(id);
        for (Long roleId : affectedRoleIds) {
            sessionSynchronizer.refreshRoleSessions(roleId);
        }
    }

    private void refreshBoundRoleSessions(Long menuId) {
        Set<Long> affectedMenuIds = collectSubtreeMenuIds(menuId);
        roleMenuMapper.selectList(new LambdaQueryWrapper<RoleMenuPO>().in(RoleMenuPO::getMenuId, affectedMenuIds))
            .stream()
            .map(RoleMenuPO::getRoleId)
            .distinct()
            .forEach(sessionSynchronizer::refreshRoleSessions);
    }

    private Set<Long> collectSubtreeMenuIds(Long rootMenuId) {
        return collectSubtreeMenuIds(rootMenuId, menuMapper.selectList(null));
    }

    private static Set<Long> collectSubtreeMenuIds(Long rootMenuId, List<MenuPO> allMenus) {
        Set<Long> result = new HashSet<>();
        result.add(rootMenuId);
        if (allMenus == null || allMenus.isEmpty()) {
            return result;
        }
        Map<Long, List<Long>> childrenByParent = new LinkedHashMap<>();
        for (MenuPO menu : allMenus) {
            if (menu.getId() != null && menu.getParentId() != null) {
                childrenByParent.computeIfAbsent(menu.getParentId(), ignored -> new ArrayList<>()).add(menu.getId());
            }
        }
        List<Long> queue = new ArrayList<>();
        queue.add(rootMenuId);
        for (int i = 0; i < queue.size(); i++) {
            Long current = queue.get(i);
            for (Long childId : childrenByParent.getOrDefault(current, List.of())) {
                if (result.add(childId)) {
                    queue.add(childId);
                }
            }
        }
        return result;
    }

    private boolean createsCycle(Long menuId, Long proposedParentId) {
        Set<Long> visited = new HashSet<>();
        Long cursor = proposedParentId;
        while (cursor != null && cursor != 0L) {
            if (cursor.equals(menuId)) {
                return true;
            }
            if (!visited.add(cursor)) {
                return true;
            }
            MenuPO parent = menuMapper.selectById(cursor);
            if (parent == null) {
                throw new BizException(IamErrorCode.MENU_NOT_FOUND);
            }
            cursor = parent.getParentId();
        }
        return false;
    }

    private static String normalizeAndValidatePermission(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim();
        if (!SAFE_PERMISSION_PATTERN.matcher(normalized).matches()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "权限标识格式无效，禁止包含通配符（示例：iam:user:list）");
        }
        return normalized;
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void applyFields(MenuPO po, UpsertMenuRequest req, String normalizedPermission, boolean creating) {
        po.setParentId(req.parentId() == null ? 0L : req.parentId());
        po.setType(req.type());
        po.setTitle(req.title().trim());
        po.setPath(trimToNull(req.path()));
        po.setComponent(trimToNull(req.component()));
        po.setPermission(normalizedPermission);
        po.setIcon(trimToNull(req.icon()));
        po.setSortOrder(req.sortOrder() == null ? 0 : req.sortOrder());
        if (req.visible() != null) {
            po.setVisible(req.visible());
        } else if (creating) {
            po.setVisible(true);
        }
        if (req.status() != null && !req.status().isBlank()) {
            po.setStatus(req.status());
        } else if (creating) {
            po.setStatus(ResourceStatus.ACTIVE.name());
        }
    }

    private List<MenuNodeResponse> buildTree(List<MenuPO> items) {
        Map<Long, List<MenuPO>> grouped = new LinkedHashMap<>();
        for (MenuPO item : items) {
            long parent = item.getParentId() == null ? 0L : item.getParentId();
            grouped.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(item);
        }
        return toNodes(0L, grouped, new HashSet<>());
    }

    private List<MenuNodeResponse> toNodes(Long parentId, Map<Long, List<MenuPO>> grouped, Set<Long> visited) {
        List<MenuPO> children = grouped.getOrDefault(parentId, List.of());
        return children.stream()
            .filter(m -> m.getId() != null && visited.add(m.getId()))
            .sorted(Comparator.comparingInt(m -> m.getSortOrder() == null ? 0 : m.getSortOrder()))
            .map(m -> new MenuNodeResponse(
                m.getId(),
                m.getParentId() == null ? 0L : m.getParentId(),
                m.getType(),
                m.getTitle(),
                m.getPath(),
                m.getComponent(),
                m.getPermission(),
                m.getIcon(),
                m.getSortOrder() == null ? 0 : m.getSortOrder(),
                Boolean.TRUE.equals(m.getVisible()),
                m.getStatus(),
                toNodes(m.getId(), grouped, visited)
            ))
            .toList();
    }
}
