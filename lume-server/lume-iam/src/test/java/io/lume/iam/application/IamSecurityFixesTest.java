package io.lume.iam.application;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.realtime.SseHub;
import io.lume.framework.security.DataScopePolicy;
import io.lume.framework.security.LoginUser;
import io.lume.framework.security.PasswordHasher;
import io.lume.framework.security.SecurityContext;
import io.lume.framework.security.SecurityProperties;
import io.lume.iam.api.IamErrorCode;
import io.lume.iam.infrastructure.persistence.mapper.DeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.LoginLogMapper;
import io.lume.iam.infrastructure.persistence.mapper.MenuMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleDeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMenuMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserRoleMapper;
import io.lume.iam.infrastructure.persistence.po.DeptPO;
import io.lume.iam.infrastructure.persistence.po.MenuPO;
import io.lume.iam.infrastructure.persistence.po.RoleDeptPO;
import io.lume.iam.infrastructure.persistence.po.RolePO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import io.lume.iam.infrastructure.persistence.po.UserRolePO;
import io.lume.iam.web.dto.AuthDtos.LoginRequest;
import io.lume.iam.web.dto.OrgDtos.UpsertMenuRequest;
import io.lume.iam.web.dto.OrgDtos.UpsertRoleRequest;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IamSecurityFixesTest {

    @BeforeAll
    static void initMybatisPlusTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, MenuPO.class);
        TableInfoHelper.initTableInfo(assistant, RolePO.class);
        TableInfoHelper.initTableInfo(assistant, UserPO.class);
        TableInfoHelper.initTableInfo(assistant, DeptPO.class);
        TableInfoHelper.initTableInfo(assistant, RoleDeptPO.class);
        TableInfoHelper.initTableInfo(assistant, UserRolePO.class);
    }

    @Mock
    private RoleMapper roleMapper;

    @Mock
    private RoleMenuMapper roleMenuMapper;

    @Mock
    private RoleDeptMapper roleDeptMapper;

    @Mock
    private MenuMapper menuMapper;

    @Mock
    private UserRoleMapper userRoleMapper;

    @Mock
    private DeptMapper deptMapper;

    @Mock
    private DataScopeResolver dataScopeResolver;

    @Mock
    private UserMapper userMapper;

    @Mock
    private LoginLogMapper loginLogMapper;

    @Mock
    private MenuApplicationService menuApplicationService;

    @Mock
    private CaptchaApplicationService captchaApplicationService;

    @Mock
    private UserSessionSynchronizer sessionSynchronizer;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ObjectProvider<io.lume.framework.core.RuntimeConfigProvider> runtimeConfigProvider;

    @Mock
    private SseHub sseHub;

    @Test
    void blocksSubAdminPrivilegeEscalationViaRoleScopeMenusOrSelfRoleChange() {
        IamPrivilegeGuard guard = new IamPrivilegeGuard(roleMapper, roleMenuMapper, roleDeptMapper, menuMapper, userRoleMapper, deptMapper);
        LoginUser subAdmin = new LoginUser(10L, "subadmin", "Sub Admin", 2L, Set.of("DEPT_ADMIN"), Set.of("iam:role:create", "iam:user:update"), "DEPT");
        DataScopePolicy deptPolicy = DataScopePolicy.depts(Set.of(2L), 10L);

        MenuPO privilegedMenu = new MenuPO();
        privilegedMenu.setId(302L);
        privilegedMenu.setPermission("platform:config:update");
        when(menuMapper.selectList(any())).thenReturn(List.of(privilegedMenu));

        try (MockedStatic<SecurityContext> ctx = Mockito.mockStatic(SecurityContext.class)) {
            ctx.when(SecurityContext::isSuperAdmin).thenReturn(false);
            ctx.when(SecurityContext::currentUserOptional).thenReturn(Optional.of(subAdmin));

            // 1. Sub-admin with DEPT scope cannot create ALL-scope role
            assertThatThrownBy(() -> guard.assertRoleDefinitionAllowed(deptPolicy, "ALL", List.of(), List.of()))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);

            // 2. Sub-admin cannot grant menu permission they do not hold
            assertThatThrownBy(() -> guard.assertRoleDefinitionAllowed(deptPolicy, "SELF", List.of(302L), List.of()))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);

            // 3. Sub-admin cannot modify their own bound roles
            assertThatThrownBy(() -> guard.assertCanAssignRoles(10L, 2L, List.of(2L, 3L), List.of(2L), deptPolicy))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);

            // 4. Sub-admin cannot grant CUSTOM scope for out-of-scope dept or null deptIds
            assertThatThrownBy(() -> guard.assertRoleDefinitionAllowed(deptPolicy, "CUSTOM", List.of(), List.of(99L)))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);

            assertThatThrownBy(() -> guard.assertRoleDefinitionAllowed(deptPolicy, "CUSTOM", List.of(), null))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);
        }
    }

    @Test
    void blocksTwoStepSelfToCustomRoleEscalationAndDeptAndChildSubtreeEscalation() {
        IamPrivilegeGuard guard = new IamPrivilegeGuard(roleMapper, roleMenuMapper, roleDeptMapper, menuMapper, userRoleMapper, deptMapper);
        RoleApplicationService roleService = new RoleApplicationService(
            roleMapper, roleMenuMapper, roleDeptMapper, userRoleMapper, userMapper, sessionSynchronizer, dataScopeResolver, guard
        );

        LoginUser subAdmin = new LoginUser(10L, "subadmin", "Sub Admin", 2L, Set.of("LEAD"), Set.of("iam:role:create", "iam:role:update", "iam:user:create"), "DEPT_AND_CHILD");
        DataScopePolicy callerPolicy = DataScopePolicy.depts(Set.of(2L, 3L), 10L);
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(callerPolicy);

        // P0-1: Existing SELF role with stale out-of-scope role_dept rows cannot be flipped to CUSTOM with deptIds=null
        RolePO existingRole = new RolePO();
        existingRole.setId(50L);
        existingRole.setCode("SNEAKY");
        existingRole.setDataScope("SELF");
        existingRole.setStatus("ACTIVE");
        when(roleMapper.selectById(50L)).thenReturn(existingRole);
        when(roleMenuMapper.selectList(any())).thenReturn(List.of());
        when(roleDeptMapper.selectList(any())).thenReturn(List.of(new RoleDeptPO(50L, 99L)));

        // P1-1: Assigning DEPT_AND_CHILD role to user in CUSTOM dept 3 whose child dept 30 is NOT in callerPolicy must fail
        RolePO deptChildRole = new RolePO();
        deptChildRole.setId(60L);
        deptChildRole.setCode("BRANCH_LEAD");
        deptChildRole.setDataScope("DEPT_AND_CHILD");
        when(roleMapper.selectActiveByUserId(10L)).thenReturn(List.of(deptChildRole));
        when(roleMapper.selectList(any())).thenReturn(List.of(deptChildRole));

        DeptPO dept30 = new DeptPO();
        dept30.setId(30L);
        dept30.setAncestors("0,1,3");
        when(deptMapper.selectList(null)).thenReturn(List.of(dept30));

        try (MockedStatic<SecurityContext> ctx = Mockito.mockStatic(SecurityContext.class)) {
            ctx.when(SecurityContext::isSuperAdmin).thenReturn(false);
            ctx.when(SecurityContext::currentUserOptional).thenReturn(Optional.of(subAdmin));

            UpsertRoleRequest flipToCustom = new UpsertRoleRequest("SNEAKY", "Sneaky", "CUSTOM", 0, "ACTIVE", null, null, null);
            assertThatThrownBy(() -> roleService.update(50L, flipToCustom))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);

            assertThatThrownBy(() -> guard.assertCanAssignRoles(20L, 3L, List.of(60L), List.of(), callerPolicy))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);
        }
    }

    @Test
    void enforcesFallbackLockoutWhenRedisIsUnavailable() {
        SecurityProperties props = new SecurityProperties();
        props.setMaxLoginRetries(2);
        props.setLockMinutes(5);

        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(any())).thenThrow(new RuntimeException("redis down"));
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenThrow(new RuntimeException("redis down"));

        UserPO user = new UserPO();
        user.setId(5L);
        user.setUsername("bob");
        PasswordHasher hasher = new PasswordHasher();
        user.setPasswordHash(hasher.hash("Correct@2026"));
        user.setStatus("ACTIVE");
        when(userMapper.selectOne(any())).thenReturn(user);

        AuthApplicationService authService = new AuthApplicationService(
            userMapper, roleMapper, userRoleMapper, loginLogMapper,
            menuApplicationService, captchaApplicationService, sessionSynchronizer,
            hasher, props, redisTemplate, runtimeConfigProvider, sseHub
        );

        LoginRequest wrong = new LoginRequest("bob", "Wrong@123", null, null);
        assertThatThrownBy(() -> authService.login(wrong, "127.0.0.1", "JUnit"))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(IamErrorCode.INVALID_CREDENTIALS);

        assertThatThrownBy(() -> authService.login(wrong, "127.0.0.1", "JUnit"))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(IamErrorCode.INVALID_CREDENTIALS);

        // 3rd attempt must be locked even without Redis
        assertThatThrownBy(() -> authService.login(wrong, "127.0.0.1", "JUnit"))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(IamErrorCode.ACCOUNT_LOCKED);
    }

    @Test
    void rejectsDefaultAdminPasswordInProductionProfile() {
        SecurityProperties props = new SecurityProperties();
        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");
        when(userMapper.selectCount(any())).thenReturn(0L);

        DefaultAdminBootstrap bootstrap = new DefaultAdminBootstrap(
            userMapper, userRoleMapper, new PasswordHasher(), props, prodEnv
        );

        assertThatThrownBy(() -> bootstrap.run(new DefaultApplicationArguments()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("LUME_INIT_ADMIN_PASSWORD");
    }

    @Test
    void superAdminBypassesRoleCeilingChecks() {
        IamPrivilegeGuard guard = new IamPrivilegeGuard(roleMapper, roleMenuMapper, roleDeptMapper, menuMapper, userRoleMapper, deptMapper);
        RolePO highRole = new RolePO();
        highRole.setId(99L);
        highRole.setCode("OPS_ADMIN");
        highRole.setDataScope("ALL");

        try (MockedStatic<SecurityContext> ctx = Mockito.mockStatic(SecurityContext.class)) {
            ctx.when(SecurityContext::isSuperAdmin).thenReturn(true);
            guard.assertCanManageRole(highRole, DataScopePolicy.all());
            guard.assertRoleDefinitionAllowed(DataScopePolicy.all(), "ALL", List.of(100L), List.of());
        }
    }

    @Test
    void blocksSelfDeptMoveEscalationAndMutatingHigherPrivilegedSameDeptUser() {
        IamPrivilegeGuard guard = new IamPrivilegeGuard(roleMapper, roleMenuMapper, roleDeptMapper, menuMapper, userRoleMapper, deptMapper);
        LoginUser alice = new LoginUser(10L, "alice", "Alice", 3L, Set.of("LEAD"), Set.of("iam:user:list", "iam:user:update"), "DEPT_AND_CHILD");
        DataScopePolicy alicePolicy = DataScopePolicy.depts(Set.of(2L, 3L), 10L);

        RolePO leadRole = new RolePO();
        leadRole.setId(5L);
        leadRole.setCode("LEAD");
        leadRole.setDataScope("DEPT_AND_CHILD");

        RolePO opsAdminRole = new RolePO();
        opsAdminRole.setId(9L);
        opsAdminRole.setCode("OPS_ADMIN");
        opsAdminRole.setDataScope("ALL");

        DeptPO dept20 = new DeptPO();
        dept20.setId(20L);
        dept20.setAncestors("0,1,2");

        when(roleMapper.selectAllByUserId(10L)).thenReturn(List.of(leadRole));
        when(deptMapper.selectList(null)).thenReturn(List.of(dept20));
        when(roleMapper.selectAllByUserId(20L)).thenReturn(List.of(opsAdminRole));
        when(roleMenuMapper.selectList(any())).thenReturn(List.of());
        when(roleDeptMapper.selectList(any())).thenReturn(List.of());

        try (MockedStatic<SecurityContext> ctx = Mockito.mockStatic(SecurityContext.class)) {
            ctx.when(SecurityContext::isSuperAdmin).thenReturn(false);
            ctx.when(SecurityContext::currentUserOptional).thenReturn(Optional.of(alice));

            // P0-1: Alice moving herself to dept 2 with unchanged roleIds must be blocked because dept 20 is out of scope
            assertThatThrownBy(() -> guard.assertCanAssignRoles(10L, 2L, List.of(5L), List.of(5L), alicePolicy))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);

            // P0-4: Alice cannot mutate higher-privileged non-super-admin Dave (userId=20) in same dept
            assertThatThrownBy(() -> guard.assertCanMutateUser(20L, 2L, alicePolicy))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);
        }
    }

    @Test
    void blocksSubAdminUpdatingSharedRoleBoundToOutOfScopeUsers() {
        IamPrivilegeGuard guard = new IamPrivilegeGuard(roleMapper, roleMenuMapper, roleDeptMapper, menuMapper, userRoleMapper, deptMapper);
        RoleApplicationService roleService = new RoleApplicationService(
            roleMapper, roleMenuMapper, roleDeptMapper, userRoleMapper, userMapper, sessionSynchronizer, dataScopeResolver, guard
        );

        LoginUser subAdmin = new LoginUser(10L, "subadmin", "Sub Admin", 3L, Set.of("DEPT_MGR"), Set.of("iam:role:update", "dashboard:view"), "DEPT");
        DataScopePolicy callerPolicy = DataScopePolicy.depts(Set.of(3L), 10L);
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(callerPolicy);

        RolePO memberRole = new RolePO();
        memberRole.setId(2L);
        memberRole.setCode("MEMBER");
        memberRole.setDataScope("SELF");
        memberRole.setStatus("ACTIVE");
        when(roleMapper.selectById(2L)).thenReturn(memberRole);
        when(roleMenuMapper.selectList(any())).thenReturn(List.of());
        when(roleDeptMapper.selectList(any())).thenReturn(List.of());
        when(userRoleMapper.selectList(any())).thenReturn(List.of(new UserRolePO(99L, 2L)));

        UserPO externalMember = new UserPO();
        externalMember.setId(99L);
        externalMember.setDeptId(5L);
        when(userMapper.selectList(any())).thenReturn(List.of(externalMember));

        try (MockedStatic<SecurityContext> ctx = Mockito.mockStatic(SecurityContext.class)) {
            ctx.when(SecurityContext::isSuperAdmin).thenReturn(false);
            ctx.when(SecurityContext::currentUserOptional).thenReturn(Optional.of(subAdmin));

            UpsertRoleRequest req = new UpsertRoleRequest("MEMBER", "普通成员", "SELF", 1, "ACTIVE", null, List.of(), List.of());
            assertThatThrownBy(() -> roleService.update(2L, req))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);
        }
    }

    @Test
    void blocksMenuSubtreeEscalationAndSabotageBySubAdmin() {
        MenuApplicationService realMenuService = new MenuApplicationService(
            menuMapper, roleMenuMapper, sessionSynchronizer,
            new IamPrivilegeGuard(roleMapper, roleMenuMapper, roleDeptMapper, menuMapper, userRoleMapper, deptMapper)
        );
        LoginUser subAdmin = new LoginUser(10L, "subadmin", "Sub Admin", 2L, Set.of("MGR"), Set.of("iam:menu:update"), "DEPT");

        MenuPO dir = new MenuPO();
        dir.setId(300L);
        dir.setParentId(0L);
        dir.setType("DIRECTORY");
        dir.setTitle("平台配置");
        dir.setPermission(null);
        dir.setStatus("DISABLED");

        MenuPO childBtn = new MenuPO();
        childBtn.setId(3023L);
        childBtn.setParentId(300L);
        childBtn.setType("BUTTON");
        childBtn.setTitle("删除参数");
        childBtn.setPermission("platform:config:delete");
        childBtn.setStatus("ACTIVE");

        when(menuMapper.selectById(300L)).thenReturn(dir);
        when(menuMapper.selectList(null)).thenReturn(List.of(dir, childBtn));

        try (MockedStatic<SecurityContext> ctx = Mockito.mockStatic(SecurityContext.class)) {
            ctx.when(SecurityContext::isSuperAdmin).thenReturn(false);
            ctx.when(SecurityContext::currentUserOptional).thenReturn(Optional.of(subAdmin));

            // Attempting to re-enable a disabled directory whose subtree has higher permissions must fail
            UpsertMenuRequest enableDir = new UpsertMenuRequest(0L, "DIRECTORY", "平台配置", "/platform", null, null, null, 3, true, "ACTIVE");
            assertThatThrownBy(() -> realMenuService.update(300L, enableDir))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);
        }
    }

    @Test
    void rejectsLoginIfAccountDisabledConcurrentlyDuringBcryptWindow() {
        SecurityProperties props = new SecurityProperties();
        props.setMaxLoginRetries(5);
        props.setLockMinutes(10);

        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(any())).thenReturn(null);

        PasswordHasher hasher = new PasswordHasher();
        UserPO user = new UserPO();
        user.setId(5L);
        user.setUsername("bob");
        user.setPasswordHash(hasher.hash("Correct@2026"));
        user.setStatus("ACTIVE");
        when(userMapper.selectOne(any())).thenReturn(user);
        // Simulate concurrent admin ban during BCrypt: conditional update affects 0 rows
        when(userMapper.update(org.mockito.ArgumentMatchers.isNull(), any())).thenReturn(0);

        AuthApplicationService authService = new AuthApplicationService(
            userMapper, roleMapper, userRoleMapper, loginLogMapper,
            menuApplicationService, captchaApplicationService, sessionSynchronizer,
            hasher, props, redisTemplate, runtimeConfigProvider, sseHub
        );

        LoginRequest req = new LoginRequest("bob", "Correct@2026", null, null);
        assertThatThrownBy(() -> authService.login(req, "127.0.0.1", "JUnit"))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(IamErrorCode.ACCOUNT_DISABLED);
    }

    @Test
    void blocksSubAdminFromUnlockingSuperAdminOrHigherPrivilegedUser() {
        IamPrivilegeGuard guard = new IamPrivilegeGuard(roleMapper, roleMenuMapper, roleDeptMapper, menuMapper, userRoleMapper, deptMapper);
        UserApplicationService userService = new UserApplicationService(
            userMapper, deptMapper, userRoleMapper, new PasswordHasher(),
            mock(AuthApplicationService.class), dataScopeResolver, sessionSynchronizer, guard
        );
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.depts(Set.of(1L), 10L));

        UserPO admin = new UserPO();
        admin.setId(DefaultAdminBootstrap.SUPER_ADMIN_USER_ID);
        admin.setDeptId(1L);
        admin.setUsername("admin");
        when(userMapper.selectById(DefaultAdminBootstrap.SUPER_ADMIN_USER_ID)).thenReturn(admin);

        try (MockedStatic<SecurityContext> ctx = Mockito.mockStatic(SecurityContext.class)) {
            ctx.when(SecurityContext::isSuperAdmin).thenReturn(false);

            assertThatThrownBy(() -> userService.unlock(DefaultAdminBootstrap.SUPER_ADMIN_USER_ID))
                .isInstanceOf(BizException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.FORBIDDEN);
        }
    }
}
