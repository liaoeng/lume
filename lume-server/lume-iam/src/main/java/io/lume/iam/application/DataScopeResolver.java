package io.lume.iam.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.security.DataScopePolicy;
import io.lume.framework.security.LoginUser;
import io.lume.framework.security.SecurityContext;
import io.lume.iam.domain.enums.ResourceStatus;
import io.lume.iam.infrastructure.persistence.mapper.DeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleDeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.po.DeptPO;
import io.lume.iam.infrastructure.persistence.po.RoleDeptPO;
import io.lume.iam.infrastructure.persistence.po.RolePO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Resolves the effective {@link DataScopePolicy} for the current authenticated user
 * from live database roles and department membership (broadest-wins union, fail-closed).
 */
@Service
@RequiredArgsConstructor
public class DataScopeResolver {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final RoleDeptMapper roleDeptMapper;
    private final DeptMapper deptMapper;

    public DataScopePolicy resolveCurrentPolicy() {
        Optional<LoginUser> current = SecurityContext.currentUserOptional();
        if (current.isEmpty()) {
            return DataScopePolicy.denyAll();
        }
        return resolveForUser(current.get());
    }

    public DataScopePolicy resolveForUser(LoginUser user) {
        if (user == null || user.userId() == null) {
            return DataScopePolicy.denyAll();
        }
        UserPO liveUser = userMapper.selectById(user.userId());
        if (liveUser == null || !ResourceStatus.ACTIVE.name().equals(liveUser.getStatus())) {
            return DataScopePolicy.denyAll();
        }
        List<RolePO> roles = roleMapper.selectActiveByUserId(user.userId());
        if (roles == null || roles.isEmpty()) {
            return DataScopePolicy.self(user.userId());
        }
        boolean liveSuperAdmin = roles.stream().anyMatch(r -> LoginUser.SUPER_ADMIN_ROLE.equals(r.getCode()));
        if (liveSuperAdmin) {
            return DataScopePolicy.all();
        }

        Long currentDeptId = liveUser.getDeptId();

        Set<Long> allowedDepts = new LinkedHashSet<>();
        boolean includeSelf = false;

        for (RolePO role : roles) {
            String scope = role.getDataScope() == null ? "SELF" : role.getDataScope();
            switch (scope) {
                case "ALL" -> {
                    return DataScopePolicy.all();
                }
                case "CUSTOM" -> {
                    roleDeptMapper.selectList(new LambdaQueryWrapper<RoleDeptPO>().eq(RoleDeptPO::getRoleId, role.getId()))
                        .forEach(rd -> allowedDepts.add(rd.getDeptId()));
                }
                case "DEPT" -> {
                    if (currentDeptId != null) {
                        allowedDepts.add(currentDeptId);
                    }
                }
                case "DEPT_AND_CHILD" -> {
                    if (currentDeptId != null) {
                        allowedDepts.add(currentDeptId);
                        allowedDepts.addAll(findDescendantDeptIds(currentDeptId));
                    }
                }
                default -> includeSelf = true;
            }
        }

        if (allowedDepts.isEmpty()) {
            return DataScopePolicy.self(user.userId());
        }
        return DataScopePolicy.depts(allowedDepts, includeSelf ? user.userId() : null);
    }

    private Set<Long> findDescendantDeptIds(Long rootDeptId) {
        String token = String.valueOf(rootDeptId);
        Set<Long> result = new LinkedHashSet<>();
        List<DeptPO> all = deptMapper.selectList(null);
        for (DeptPO dept : all) {
            if (dept.getAncestors() == null) {
                continue;
            }
            for (String part : dept.getAncestors().split(",")) {
                if (token.equals(part)) {
                    result.add(dept.getId());
                    break;
                }
            }
        }
        return result;
    }
}
