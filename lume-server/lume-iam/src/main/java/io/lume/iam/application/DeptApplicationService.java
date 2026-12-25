package io.lume.iam.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.security.DataScopePolicy;
import io.lume.iam.api.IamErrorCode;
import io.lume.iam.domain.enums.ResourceStatus;
import io.lume.iam.infrastructure.persistence.mapper.DeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleDeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.po.DeptPO;
import io.lume.iam.infrastructure.persistence.po.RoleDeptPO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import io.lume.iam.web.dto.OrgDtos.DeptNodeResponse;
import io.lume.iam.web.dto.OrgDtos.UpsertDeptRequest;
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

/**
 * Department hierarchy application service with cycle validation and cascading {@code ancestors} maintenance.
 */
@Service
@RequiredArgsConstructor
public class DeptApplicationService {

    private static final long ROOT_DEPT_ID = 1L;

    private final DeptMapper deptMapper;
    private final UserMapper userMapper;
    private final RoleDeptMapper roleDeptMapper;
    private final DataScopeResolver dataScopeResolver;

    public List<DeptNodeResponse> listTree() {
        List<DeptPO> all = deptMapper.selectList(new LambdaQueryWrapper<DeptPO>()
            .orderByAsc(DeptPO::getSortOrder, DeptPO::getId));
        Map<Long, List<DeptPO>> grouped = new LinkedHashMap<>();
        for (DeptPO dept : all) {
            long parent = dept.getParentId() == null ? 0L : dept.getParentId();
            grouped.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(dept);
        }
        return toNodes(0L, grouped, new HashSet<>());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(UpsertDeptRequest req) {
        long parentId = req.parentId() == null ? 0L : req.parentId();
        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        assertParentDeptAllowed(policy, parentId);

        String ancestors = resolveAncestors(parentId);
        DeptPO po = new DeptPO();
        po.setParentId(parentId);
        po.setAncestors(ancestors);
        po.setName(req.name().trim());
        po.setSortOrder(req.sortOrder() == null ? 0 : req.sortOrder());
        po.setLeader(trimToNull(req.leader()));
        po.setStatus(req.status() == null || req.status().isBlank() ? ResourceStatus.ACTIVE.name() : req.status());
        deptMapper.insert(po);
        return po.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, UpsertDeptRequest req) {
        DeptPO existing = deptMapper.selectById(id);
        if (existing == null) {
            throw new BizException(IamErrorCode.DEPT_NOT_FOUND);
        }
        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        if (policy == null || !policy.allowsDept(id)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "无权操作当前数据范围之外的部门");
        }

        long parentId = req.parentId() == null ? 0L : req.parentId();
        if (parentId == id) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "上级部门不能为当前部门自身");
        }
        long existingParentId = existing.getParentId() == null ? 0L : existing.getParentId();
        if (!Objects.equals(existingParentId, parentId)) {
            assertParentDeptAllowed(policy, parentId);
            if (!policy.isUnrestricted()) {
                List<DeptPO> allDepts = deptMapper.selectList(null);
                if (allDepts != null) {
                    for (DeptPO child : allDepts) {
                        if (isDescendant(id, child.getAncestors()) && !policy.allowsDept(child.getId())) {
                            throw new BizException(CommonErrorCode.FORBIDDEN, "被移动部门包含超出您数据权限范围的子部门，无法调整上级部门");
                        }
                    }
                }
            }
        }

        String oldAncestors = existing.getAncestors() == null ? "0" : existing.getAncestors();
        String newAncestors = resolveAncestors(parentId);
        if (isDescendant(id, newAncestors)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "上级部门不能为当前部门的子节点");
        }
        existing.setParentId(parentId);
        existing.setAncestors(newAncestors);
        existing.setName(req.name().trim());
        existing.setSortOrder(req.sortOrder() == null ? 0 : req.sortOrder());
        existing.setLeader(trimToNull(req.leader()));
        if (req.status() != null && !req.status().isBlank()) {
            existing.setStatus(req.status());
        }
        deptMapper.updateById(existing);

        if (!oldAncestors.equals(newAncestors)) {
            cascadeUpdateChildAncestors(id, oldAncestors + "," + id, newAncestors + "," + id);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (Objects.equals(id, ROOT_DEPT_ID)) {
            throw new BizException(IamErrorCode.PROTECTED_RESOURCE);
        }
        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        if (policy == null || !policy.allowsDept(id)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "无权删除当前数据范围之外的部门");
        }
        Long childCount = deptMapper.selectCount(new LambdaQueryWrapper<DeptPO>().eq(DeptPO::getParentId, id));
        if (childCount != null && childCount > 0) {
            throw new BizException(IamErrorCode.DEPT_HAS_CHILDREN);
        }
        Long userCount = userMapper.selectCount(new LambdaQueryWrapper<UserPO>().eq(UserPO::getDeptId, id));
        if (userCount != null && userCount > 0) {
            throw new BizException(CommonErrorCode.CONFLICT, "该部门下仍存在成员，请先调整成员归属后再删除");
        }
        roleDeptMapper.delete(new LambdaQueryWrapper<RoleDeptPO>().eq(RoleDeptPO::getDeptId, id));
        deptMapper.deleteById(id);
    }

    private static void assertParentDeptAllowed(DataScopePolicy policy, long parentId) {
        if (policy == null) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "无权操作当前数据范围之外的部门");
        }
        if (policy.isUnrestricted()) {
            return;
        }
        if (parentId == 0L || !policy.allowsDept(parentId)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "无权在当前数据范围之外的上级部门下创建或移动部门");
        }
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void cascadeUpdateChildAncestors(Long deptId, String oldPrefix, String newPrefix) {
        List<DeptPO> all = deptMapper.selectList(null);
        for (DeptPO child : all) {
            String ancestors = child.getAncestors();
            if (ancestors == null || !isDescendant(deptId, ancestors)) {
                continue;
            }
            if (ancestors.equals(oldPrefix) || ancestors.startsWith(oldPrefix + ",")) {
                child.setAncestors(newPrefix + ancestors.substring(oldPrefix.length()));
                deptMapper.updateById(child);
            }
        }
    }

    private static boolean isDescendant(Long deptId, String targetAncestors) {
        if (targetAncestors == null || targetAncestors.isBlank()) {
            return false;
        }
        String token = String.valueOf(deptId);
        for (String part : targetAncestors.split(",")) {
            if (token.equals(part)) {
                return true;
            }
        }
        return false;
    }

    private String resolveAncestors(long parentId) {
        if (parentId == 0L) {
            return "0";
        }
        DeptPO parent = deptMapper.selectById(parentId);
        if (parent == null) {
            throw new BizException(IamErrorCode.DEPT_NOT_FOUND);
        }
        return parent.getAncestors() + "," + parent.getId();
    }

    private List<DeptNodeResponse> toNodes(Long parentId, Map<Long, List<DeptPO>> grouped, Set<Long> visited) {
        return grouped.getOrDefault(parentId, List.of()).stream()
            .filter(d -> d.getId() != null && visited.add(d.getId()))
            .sorted(Comparator.comparingInt(d -> d.getSortOrder() == null ? 0 : d.getSortOrder()))
            .map(d -> new DeptNodeResponse(
                d.getId(),
                d.getParentId() == null ? 0L : d.getParentId(),
                d.getName(),
                d.getSortOrder() == null ? 0 : d.getSortOrder(),
                d.getLeader(),
                d.getStatus(),
                d.getCreatedAt(),
                toNodes(d.getId(), grouped, visited)
            ))
            .toList();
    }
}
