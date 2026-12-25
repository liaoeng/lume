package io.lume.iam.application;

import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.security.DataScopePolicy;
import io.lume.framework.security.PasswordHasher;
import io.lume.iam.api.IamErrorCode;
import io.lume.iam.infrastructure.persistence.mapper.DeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserRoleMapper;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import io.lume.iam.web.dto.UserDtos.CreateUserRequest;
import io.lume.iam.web.dto.UserDtos.ResetPasswordRequest;
import io.lume.iam.web.dto.UserDtos.UpdateUserRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserApplicationServiceTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private DeptMapper deptMapper;

    @Mock
    private UserRoleMapper userRoleMapper;

    @Mock
    private AuthApplicationService authApplicationService;

    @Mock
    private DataScopeResolver dataScopeResolver;

    @Mock
    private UserSessionSynchronizer sessionSynchronizer;

    @Mock
    private IamPrivilegeGuard privilegeGuard;

    private UserApplicationService service;

    @BeforeEach
    void setUp() {
        service = new UserApplicationService(
            userMapper,
            deptMapper,
            userRoleMapper,
            new PasswordHasher(),
            authApplicationService,
            dataScopeResolver,
            sessionSynchronizer,
            privilegeGuard
        );
    }

    @Test
    void rejectsDuplicateUsernameOnCreate() {
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.all());
        when(userMapper.selectCount(any())).thenReturn(1L);

        CreateUserRequest req = new CreateUserRequest(1L, "alice", "Lume@2026", "Alice", "a@b.c", null, "ACTIVE", List.of(2L));
        assertThatThrownBy(() -> service.create(req))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(IamErrorCode.USER_EXISTS);
    }

    @Test
    void blocksNonSuperAdminFromAssigningSuperAdminRoleOrResettingAdminPassword() {
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.all());
        doThrow(new BizException(CommonErrorCode.FORBIDDEN, "仅超级管理员可分配超级管理员角色"))
            .when(privilegeGuard).assertCanAssignRoles(any(), any(), any(), any(), any());

        CreateUserRequest escalateReq = new CreateUserRequest(1L, "hacker", "Lume@2026", "Hacker", null, null, "ACTIVE", List.of(1L));
        assertThatThrownBy(() -> service.create(escalateReq))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.FORBIDDEN);

        UserPO admin = new UserPO();
        admin.setId(DefaultAdminBootstrap.SUPER_ADMIN_USER_ID);
        admin.setDeptId(1L);
        admin.setUsername("admin");
        when(userMapper.selectById(DefaultAdminBootstrap.SUPER_ADMIN_USER_ID)).thenReturn(admin);
        doThrow(new BizException(CommonErrorCode.FORBIDDEN, "仅超级管理员可操作超级管理员账号"))
            .when(privilegeGuard).assertCanMutateUser(eq(DefaultAdminBootstrap.SUPER_ADMIN_USER_ID), any(), any());

        assertThatThrownBy(() -> service.resetPassword(DefaultAdminBootstrap.SUPER_ADMIN_USER_ID, new ResetPasswordRequest("Hacked@2026")))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.FORBIDDEN);
    }

    @Test
    void protectsSuperAdminFromDeletion() {
        assertThatThrownBy(() -> service.delete(DefaultAdminBootstrap.SUPER_ADMIN_USER_ID))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(IamErrorCode.PROTECTED_RESOURCE);
    }

    @Test
    void blocksUpdatingUserOutsideCallerDataScope() {
        UserPO target = new UserPO();
        target.setId(99L);
        target.setDeptId(3L);
        target.setStatus("ACTIVE");
        when(userMapper.selectById(99L)).thenReturn(target);
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.depts(Set.of(2L), 10L));

        UpdateUserRequest req = new UpdateUserRequest(3L, "Other", null, null, "ACTIVE", List.of(2L));
        assertThatThrownBy(() -> service.update(99L, req))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.FORBIDDEN);
    }

    @Test
    void kicksOutUserSessionWhenDisabledAndRejectsInvalidStatus() {
        UserPO target = new UserPO();
        target.setId(20L);
        target.setDeptId(2L);
        target.setStatus("ACTIVE");
        when(userMapper.selectById(20L)).thenReturn(target);
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.all());
        when(userRoleMapper.selectList(any())).thenReturn(List.of());

        UpdateUserRequest invalidStatusReq = new UpdateUserRequest(2L, "Bob", null, null, "disabled", List.of(2L));
        assertThatThrownBy(() -> service.update(20L, invalidStatusReq))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.VALIDATION_FAILED);

        UpdateUserRequest disableReq = new UpdateUserRequest(2L, "Bob", null, null, "DISABLED", List.of(2L));
        service.update(20L, disableReq);
        verify(sessionSynchronizer).kickoutUser(20L);
    }
}
