package io.lume.iam.application;

import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.security.DataScopePolicy;
import io.lume.iam.api.IamErrorCode;
import io.lume.iam.infrastructure.persistence.mapper.DeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleDeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.po.DeptPO;
import io.lume.iam.web.dto.OrgDtos.UpsertDeptRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeptApplicationServiceTest {

    @Mock
    private DeptMapper deptMapper;

    @Mock
    private UserMapper userMapper;

    @Mock
    private RoleDeptMapper roleDeptMapper;

    @Mock
    private DataScopeResolver dataScopeResolver;

    private DeptApplicationService service;

    @BeforeEach
    void setUp() {
        service = new DeptApplicationService(deptMapper, userMapper, roleDeptMapper, dataScopeResolver);
    }

    @Test
    void buildsNestedDepartmentTree() {
        DeptPO root = dept(1L, 0L, "0", "总部", 0);
        DeptPO child = dept(2L, 1L, "0,1", "研发部", 1);
        when(deptMapper.selectList(any())).thenReturn(List.of(root, child));

        var tree = service.listTree();
        assertThat(tree).hasSize(1);
        assertThat(tree.getFirst().name()).isEqualTo("总部");
        assertThat(tree.getFirst().children()).hasSize(1);
        assertThat(tree.getFirst().children().getFirst().name()).isEqualTo("研发部");
    }

    @Test
    void preventsSelfParentOnUpdate() {
        DeptPO existing = dept(2L, 1L, "0,1", "研发部", 1);
        when(deptMapper.selectById(2L)).thenReturn(existing);
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.all());

        UpsertDeptRequest req = new UpsertDeptRequest(2L, "研发部", 1, "Lead", "ACTIVE");
        assertThatThrownBy(() -> service.update(2L, req))
            .isInstanceOf(BizException.class)
            .hasMessageContaining("上级部门不能为当前部门自身");
    }

    @Test
    void preventsDeletingDepartmentWithChildren() {
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.all());
        when(deptMapper.selectCount(any())).thenReturn(2L);

        assertThatThrownBy(() -> service.delete(2L))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(IamErrorCode.DEPT_HAS_CHILDREN);
    }

    @Test
    void preventsDeletingRootDepartment() {
        assertThatThrownBy(() -> service.delete(1L))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(IamErrorCode.PROTECTED_RESOURCE);
    }

    @Test
    void preventsDeletingDepartmentWithAssignedUsers() {
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.all());
        when(deptMapper.selectCount(any())).thenReturn(0L);
        when(userMapper.selectCount(any())).thenReturn(3L);

        assertThatThrownBy(() -> service.delete(2L))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.CONFLICT);
    }

    @Test
    void blocksReparentingOutOfScopeDepartmentIntoCallerSubtree() {
        DeptPO otherDept = dept(4L, 1L, "0,1", "运营部", 2);
        when(deptMapper.selectById(4L)).thenReturn(otherDept);
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.depts(Set.of(2L), 10L));

        assertThatThrownBy(() -> service.update(4L, new UpsertDeptRequest(2L, "运营部", 2, null, "ACTIVE")))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.FORBIDDEN);
    }

    @Test
    void blocksReparentingInScopeDepartmentWhenDescendantIsOutsideCallerDataScope() {
        DeptPO dept2 = dept(2L, 1L, "0,1", "研发部", 1);
        DeptPO dept20 = dept(20L, 2L, "0,1,2", "保密子组", 1);
        DeptPO dept3 = dept(3L, 1L, "0,1", "运营部", 2);
        when(deptMapper.selectById(2L)).thenReturn(dept2);
        when(deptMapper.selectList(null)).thenReturn(List.of(dept2, dept20, dept3));
        // Caller can see dept 2 (CUSTOM) and dept 3 (DEPT_AND_CHILD), but NOT dept 20
        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.depts(Set.of(2L, 3L), 10L));

        assertThatThrownBy(() -> service.update(2L, new UpsertDeptRequest(3L, "研发部", 1, null, "ACTIVE")))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.FORBIDDEN);
    }

    @Test
    void cascadesChildAncestorsWhenParentChanges() {
        DeptPO root = dept(1L, 0L, "0", "总部", 0);
        DeptPO branch = dept(2L, 1L, "0,1", "研发部", 1);
        DeptPO team = dept(3L, 2L, "0,1,2", "后端组", 1);
        DeptPO other = dept(4L, 1L, "0,1", "运营部", 2);

        when(dataScopeResolver.resolveCurrentPolicy()).thenReturn(DataScopePolicy.all());
        when(deptMapper.selectById(2L)).thenReturn(branch);
        when(deptMapper.selectById(4L)).thenReturn(other);
        when(deptMapper.selectList(null)).thenReturn(List.of(root, branch, team, other));

        service.update(2L, new UpsertDeptRequest(4L, "研发部", 1, "Lead", "ACTIVE"));

        assertThat(branch.getAncestors()).isEqualTo("0,1,4");
        assertThat(team.getAncestors()).isEqualTo("0,1,4,2");
        verify(deptMapper).updateById(team);
    }

    private static DeptPO dept(Long id, Long parentId, String ancestors, String name, int order) {
        DeptPO po = new DeptPO();
        po.setId(id);
        po.setParentId(parentId);
        po.setAncestors(ancestors);
        po.setName(name);
        po.setSortOrder(order);
        po.setStatus("ACTIVE");
        return po;
    }
}
