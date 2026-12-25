package io.lume.iam.application;

import io.lume.framework.security.DataScopePolicy;
import io.lume.framework.security.LoginUser;
import io.lume.iam.infrastructure.persistence.mapper.DeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleDeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.po.DeptPO;
import io.lume.iam.infrastructure.persistence.po.RolePO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataScopeResolverTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private RoleMapper roleMapper;

    @Mock
    private RoleDeptMapper roleDeptMapper;

    @Mock
    private DeptMapper deptMapper;

    @Test
    void failsClosedWhenUserMissingOrDisabled() {
        DataScopeResolver resolver = new DataScopeResolver(userMapper, roleMapper, roleDeptMapper, deptMapper);
        DataScopePolicy policy = resolver.resolveForUser(null);

        assertThat(policy.isUnrestricted()).isFalse();
        assertThat(policy.allowsUser(1L, 1L)).isFalse();
        assertThat(policy.allowsDept(1L)).isFalse();

        LoginUser deletedSessionUser = new LoginUser(99L, "ghost", "Ghost", 1L, Set.of("MEMBER"), Set.of(), "ALL");
        when(userMapper.selectById(99L)).thenReturn(null);
        DataScopePolicy deletedPolicy = resolver.resolveForUser(deletedSessionUser);
        assertThat(deletedPolicy.isUnrestricted()).isFalse();
        assertThat(deletedPolicy.allowsUser(99L, 1L)).isFalse();

        UserPO disabledUser = new UserPO();
        disabledUser.setId(98L);
        disabledUser.setDeptId(1L);
        disabledUser.setStatus("DISABLED");
        when(userMapper.selectById(98L)).thenReturn(disabledUser);
        LoginUser disabledSessionUser = new LoginUser(98L, "banned", "Banned", 1L, Set.of("SUPER_ADMIN"), Set.of("*:*:*"), "ALL");
        DataScopePolicy disabledPolicy = resolver.resolveForUser(disabledSessionUser);
        assertThat(disabledPolicy.isUnrestricted()).isFalse();
        assertThat(disabledPolicy.allowsUser(98L, 1L)).isFalse();
    }

    @Test
    void superAdminRoleFromDbGetsUnrestrictedScope() {
        DataScopeResolver resolver = new DataScopeResolver(userMapper, roleMapper, roleDeptMapper, deptMapper);
        LoginUser admin = new LoginUser(1L, "admin", "Admin", 1L, Set.of("SUPER_ADMIN"), Set.of("*:*:*"), "ALL");

        UserPO liveAdmin = new UserPO();
        liveAdmin.setId(1L);
        liveAdmin.setDeptId(1L);
        liveAdmin.setStatus("ACTIVE");
        when(userMapper.selectById(1L)).thenReturn(liveAdmin);

        RolePO superRole = new RolePO();
        superRole.setId(1L);
        superRole.setCode("SUPER_ADMIN");
        superRole.setDataScope("ALL");
        when(roleMapper.selectActiveByUserId(1L)).thenReturn(List.of(superRole));

        assertThat(resolver.resolveForUser(admin).isUnrestricted()).isTrue();
    }

    @Test
    void deptAndChildUsesLiveUserDeptAndIncludesDescendants() {
        DataScopeResolver resolver = new DataScopeResolver(userMapper, roleMapper, roleDeptMapper, deptMapper);
        LoginUser lead = new LoginUser(10L, "lead", "Lead", 99L, Set.of("LEAD"), Set.of("iam:user:list"), "DEPT_AND_CHILD");

        UserPO liveUser = new UserPO();
        liveUser.setId(10L);
        liveUser.setDeptId(2L);
        liveUser.setStatus("ACTIVE");
        when(userMapper.selectById(10L)).thenReturn(liveUser);

        RolePO role = new RolePO();
        role.setId(5L);
        role.setCode("LEAD");
        role.setDataScope("DEPT_AND_CHILD");
        when(roleMapper.selectActiveByUserId(10L)).thenReturn(List.of(role));

        DeptPO root = dept(1L, "0");
        DeptPO parent = dept(2L, "0,1");
        DeptPO child = dept(3L, "0,1,2");
        DeptPO other = dept(4L, "0,1");
        when(deptMapper.selectList(null)).thenReturn(List.of(root, parent, child, other));

        DataScopePolicy policy = resolver.resolveForUser(lead);
        assertThat(policy.type()).isEqualTo(DataScopePolicy.ScopeType.DEPT_SET);
        assertThat(policy.allowedDeptIds()).containsExactlyInAnyOrder(2L, 3L);
    }

    private static DeptPO dept(Long id, String ancestors) {
        DeptPO d = new DeptPO();
        d.setId(id);
        d.setAncestors(ancestors);
        return d;
    }
}
