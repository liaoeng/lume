package io.lume.iam.application;

import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.iam.infrastructure.persistence.mapper.MenuMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMenuMapper;
import io.lume.iam.infrastructure.persistence.po.MenuPO;
import io.lume.iam.web.dto.OrgDtos.UpsertMenuRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MenuApplicationServiceTest {

    @Mock
    private MenuMapper menuMapper;

    @Mock
    private RoleMenuMapper roleMenuMapper;

    @Mock
    private UserSessionSynchronizer sessionSynchronizer;

    @Mock
    private IamPrivilegeGuard privilegeGuard;

    private MenuApplicationService service;

    @BeforeEach
    void setUp() {
        service = new MenuApplicationService(menuMapper, roleMenuMapper, sessionSynchronizer, privilegeGuard);
    }

    @Test
    void rejectsWildcardPermissionInjection() {
        UpsertMenuRequest wildcardReq = new UpsertMenuRequest(0L, "BUTTON", "提权", null, null, "*", null, 0, false, "ACTIVE");
        assertThatThrownBy(() -> service.create(wildcardReq))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.VALIDATION_FAILED);

        UpsertMenuRequest prefixWildcardReq = new UpsertMenuRequest(0L, "BUTTON", "提权", null, null, "iam:*", null, 0, false, "ACTIVE");
        assertThatThrownBy(() -> service.create(prefixWildcardReq))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.VALIDATION_FAILED);
    }

    @Test
    void rejectsSelfOrDescendantParentCycle() {
        MenuPO parent = menu(10L, 0L);
        MenuPO child = menu(11L, 10L);
        when(menuMapper.selectById(10L)).thenReturn(parent);
        when(menuMapper.selectById(11L)).thenReturn(child);

        UpsertMenuRequest selfReq = new UpsertMenuRequest(10L, "DIRECTORY", "目录", "/a", null, null, null, 0, true, "ACTIVE");
        assertThatThrownBy(() -> service.update(10L, selfReq))
            .isInstanceOf(BizException.class)
            .hasMessageContaining("不能为当前菜单自身");

        UpsertMenuRequest cycleReq = new UpsertMenuRequest(11L, "DIRECTORY", "目录", "/a", null, null, null, 0, true, "ACTIVE");
        assertThatThrownBy(() -> service.update(10L, cycleReq))
            .isInstanceOf(BizException.class)
            .hasMessageContaining("不能为当前菜单的子节点");
    }

    @Test
    void includesParentDirectoryAutomaticallyForGrantedChildMenu() {
        MenuPO dir = menu(200L, 0L);
        dir.setType("DIRECTORY");
        dir.setVisible(true);
        MenuPO page = menu(201L, 200L);
        page.setType("MENU");
        page.setVisible(true);

        when(menuMapper.selectList(any())).thenReturn(List.of(dir, page));
        when(menuMapper.selectActiveByUserId(9L)).thenReturn(List.of(page));

        var nav = service.listNavigationForUser(9L, false);
        assertThat(nav).hasSize(1);
        assertThat(nav.getFirst().id()).isEqualTo(200L);
        assertThat(nav.getFirst().children()).extracting("id").containsExactly(201L);
    }

    private static MenuPO menu(Long id, Long parentId) {
        MenuPO m = new MenuPO();
        m.setId(id);
        m.setParentId(parentId);
        m.setType("DIRECTORY");
        m.setTitle("Menu " + id);
        return m;
    }
}
