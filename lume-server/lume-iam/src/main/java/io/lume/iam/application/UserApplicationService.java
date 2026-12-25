package io.lume.iam.application;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.core.CsvUtils;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.framework.persistence.DataScopeQueryHelper;
import io.lume.framework.security.DataScopePolicy;
import io.lume.framework.security.PasswordHasher;
import io.lume.framework.security.SecurityContext;
import io.lume.iam.api.IamErrorCode;
import io.lume.iam.domain.enums.ResourceStatus;
import io.lume.iam.infrastructure.persistence.mapper.DeptMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserRoleMapper;
import io.lume.iam.infrastructure.persistence.po.DeptPO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import io.lume.iam.infrastructure.persistence.po.UserRolePO;
import io.lume.iam.web.dto.UserDtos.CreateUserRequest;
import io.lume.iam.web.dto.UserDtos.CsvImportResult;
import io.lume.iam.web.dto.UserDtos.ResetPasswordRequest;
import io.lume.iam.web.dto.UserDtos.UpdateUserRequest;
import io.lume.iam.web.dto.UserDtos.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * User administration service with strict RBAC/privilege guards, DataScope enforcement,
 * session synchronization, and bounded RFC 4180 CSV import/export.
 */
@Service
@RequiredArgsConstructor
public class UserApplicationService {

    private static final int MAX_EXPORT_ROWS = 5_000;
    private static final int MAX_IMPORT_ROWS = 1_000;
    private static final long DEFAULT_MEMBER_ROLE_ID = 2L;
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final Pattern SIMPLE_EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserMapper userMapper;
    private final DeptMapper deptMapper;
    private final UserRoleMapper userRoleMapper;
    private final PasswordHasher passwordHasher;
    private final AuthApplicationService authApplicationService;
    private final DataScopeResolver dataScopeResolver;
    private final UserSessionSynchronizer sessionSynchronizer;
    private final IamPrivilegeGuard privilegeGuard;

    public PageResult<UserResponse> page(PageQuery pageQuery, String keyword, String status, Long deptId) {
        LambdaQueryWrapper<UserPO> wrapper = buildFilterWrapper(keyword, status, deptId);
        var page = userMapper.selectPage(pageQuery.toMybatisPage(), wrapper);
        Map<Long, String> deptNames = deptMapper.selectList(null).stream()
            .collect(Collectors.toMap(DeptPO::getId, DeptPO::getName, (a, b) -> a));

        List<Long> userIds = page.getRecords().stream().map(UserPO::getId).toList();
        Map<Long, List<Long>> roleIdsByUser = userIds.isEmpty()
            ? Map.of()
            : userRoleMapper.selectList(new LambdaQueryWrapper<UserRolePO>().in(UserRolePO::getUserId, userIds))
                .stream()
                .collect(Collectors.groupingBy(UserRolePO::getUserId,
                    Collectors.mapping(UserRolePO::getRoleId, Collectors.toList())));

        return PageResult.from(page, po -> toResponse(po, deptNames.get(po.getDeptId()), roleIdsByUser.getOrDefault(po.getId(), List.of())));
    }

    public byte[] exportCsv(String keyword, String status, Long deptId) {
        LambdaQueryWrapper<UserPO> wrapper = buildFilterWrapper(keyword, status, deptId).last("LIMIT " + MAX_EXPORT_ROWS);
        List<UserPO> users = userMapper.selectList(wrapper);
        Map<Long, String> deptNames = deptMapper.selectList(null).stream()
            .collect(Collectors.toMap(DeptPO::getId, DeptPO::getName, (a, b) -> a));

        List<String> headers = List.of("用户名", "昵称", "部门", "邮箱", "手机号", "状态", "最近登录时间", "创建时间");
        List<List<String>> rows = users.stream().map(u -> List.of(
            u.getUsername() == null ? "" : u.getUsername(),
            u.getNickname() == null ? "" : u.getNickname(),
            u.getDeptId() == null ? "" : deptNames.getOrDefault(u.getDeptId(), ""),
            u.getEmail() == null ? "" : u.getEmail(),
            u.getPhone() == null ? "" : u.getPhone(),
            u.getStatus() == null ? "" : u.getStatus(),
            u.getLastLoginAt() == null ? "" : TS_FMT.format(u.getLastLoginAt()),
            u.getCreatedAt() == null ? "" : TS_FMT.format(u.getCreatedAt())
        )).toList();
        return CsvUtils.writeCsv(headers, rows);
    }

    public byte[] importTemplateCsv() {
        List<String> headers = List.of("username", "nickname", "email", "phone", "password", "status");
        List<List<String>> sample = List.of(
            List.of("alice", "Alice Chen", "alice@lume.local", "13800000001", "ChangeMe@2026", "ACTIVE")
        );
        return CsvUtils.writeCsv(headers, sample);
    }

    public CsvImportResult importCsv(MultipartFile file, boolean updateExisting) {
        if (file == null || file.isEmpty()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "导入 CSV 文件不能为空");
        }
        if (updateExisting) {
            StpUtil.checkPermission("iam:user:update");
        }
        List<List<String>> rows;
        try {
            rows = CsvUtils.readCsv(file.getInputStream(), MAX_IMPORT_ROWS + 1, 5L * 1024 * 1024);
        } catch (BizException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "读取 CSV 文件失败");
        }
        if (rows.size() <= 1) {
            return new CsvImportResult(0, 0, 0, 0, List.of());
        }
        int dataRowCount = rows.size() - 1;
        if (dataRowCount > MAX_IMPORT_ROWS) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "单次导入最多支持 " + MAX_IMPORT_ROWS + " 行数据");
        }

        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        Long defaultDeptId = resolveDefaultImportDeptId(policy);
        boolean checkedDefaultRoleGrant = false;
        boolean defaultRoleExists = false;

        int created = 0;
        int updated = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            int lineNum = i + 1;
            String username = cell(row, 0);
            String nickname = cell(row, 1);
            String email = cell(row, 2);
            String phone = cell(row, 3);
            String password = cell(row, 4);
            String status = cell(row, 5);

            String validationError = validateCsvRow(username, nickname, email, phone);
            if (validationError != null) {
                skipped++;
                errors.add("第 " + lineNum + " 行：" + validationError);
                continue;
            }
            if (!updateExisting && (password.length() < 8 || password.length() > 64)) {
                skipped++;
                errors.add("第 " + lineNum + " 行：新用户密码长度需在 8~64 位之间");
                continue;
            }

            UserPO existing = userMapper.selectOne(new LambdaQueryWrapper<UserPO>().eq(UserPO::getUsername, username));
            if (existing != null) {
                if (!updateExisting
                    || !policy.allowsUser(existing.getId(), existing.getDeptId())
                    || !privilegeGuard.canMutateUser(existing.getId(), existing.getDeptId(), policy)) {
                    skipped++;
                    errors.add("第 " + lineNum + " 行：无法导入或更新用户 " + username + "（已存在或无操作权限）");
                    continue;
                }
                String nextStatus = existing.getStatus();
                if ((ResourceStatus.ACTIVE.name().equals(status) || ResourceStatus.DISABLED.name().equals(status))
                    && existing.getId() != DefaultAdminBootstrap.SUPER_ADMIN_USER_ID) {
                    nextStatus = status;
                }
                LambdaUpdateWrapper<UserPO> updateWrapper = new LambdaUpdateWrapper<UserPO>()
                    .eq(UserPO::getId, existing.getId())
                    .set(UserPO::getNickname, nickname)
                    .set(UserPO::getStatus, nextStatus);
                if (!email.isBlank()) {
                    updateWrapper.set(UserPO::getEmail, email);
                }
                if (!phone.isBlank()) {
                    updateWrapper.set(UserPO::getPhone, phone);
                }
                userMapper.update(null, updateWrapper);
                if (ResourceStatus.DISABLED.name().equals(nextStatus)) {
                    sessionSynchronizer.kickoutUser(existing.getId());
                } else {
                    sessionSynchronizer.refreshUserSession(existing.getId());
                }
                updated++;
            } else {
                if (password.length() < 8 || password.length() > 64) {
                    skipped++;
                    errors.add("第 " + lineNum + " 行：新用户密码长度需在 8~64 位之间");
                    continue;
                }
                if (defaultDeptId == null) {
                    skipped++;
                    errors.add("第 " + lineNum + " 行：当前数据范围不支持创建新部门成员");
                    continue;
                }
                if (!checkedDefaultRoleGrant) {
                    defaultRoleExists = privilegeGuard.roleExists(DEFAULT_MEMBER_ROLE_ID);
                    if (defaultRoleExists) {
                        privilegeGuard.assertCanAssignRoles(
                            null,
                            defaultDeptId,
                            List.of(DEFAULT_MEMBER_ROLE_ID),
                            List.of(),
                            policy
                        );
                    }
                    checkedDefaultRoleGrant = true;
                }
                String passwordHash = passwordHasher.hash(password);
                UserPO po = new UserPO();
                po.setDeptId(defaultDeptId);
                po.setUsername(username);
                po.setNickname(nickname);
                po.setEmail(email.isBlank() ? null : email);
                po.setPhone(phone.isBlank() ? null : phone);
                po.setPasswordHash(passwordHash);
                po.setStatus(ResourceStatus.DISABLED.name().equals(status) ? ResourceStatus.DISABLED.name() : ResourceStatus.ACTIVE.name());
                userMapper.insert(po);
                if (defaultRoleExists) {
                    userRoleMapper.insert(new UserRolePO(po.getId(), DEFAULT_MEMBER_ROLE_ID));
                }
                created++;
            }
        }
        return new CsvImportResult(dataRowCount, created, updated, skipped, errors);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(CreateUserRequest req) {
        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        assertDeptWithinPolicy(policy, req.deptId());
        privilegeGuard.assertCanAssignRoles(null, req.deptId(), req.roleIds(), List.of(), policy);

        String username = req.username().trim();
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<UserPO>().eq(UserPO::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BizException(IamErrorCode.USER_EXISTS);
        }

        UserPO po = new UserPO();
        po.setDeptId(req.deptId());
        po.setUsername(username);
        po.setPasswordHash(passwordHasher.hash(req.password()));
        po.setNickname(req.nickname().trim());
        po.setEmail(trimToNull(req.email()));
        po.setPhone(trimToNull(req.phone()));
        po.setStatus(resolveStatus(req.status(), ResourceStatus.ACTIVE));
        userMapper.insert(po);

        replaceUserRoles(po.getId(), req.roleIds());
        return po.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, UpdateUserRequest req) {
        UserPO existing = requireUser(id);
        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        assertUserWithinPolicy(policy, existing);
        boolean deptChanged = !Objects.equals(existing.getDeptId(), req.deptId());
        if (deptChanged) {
            assertDeptWithinPolicy(policy, req.deptId());
        }
        privilegeGuard.assertCanMutateUser(id, existing.getDeptId(), policy);
        if (req.roleIds() != null) {
            List<Long> currentRoleIds = userRoleMapper.selectList(
                    new LambdaQueryWrapper<UserRolePO>().eq(UserRolePO::getUserId, id))
                .stream()
                .map(UserRolePO::getRoleId)
                .toList();
            privilegeGuard.assertCanAssignRoles(id, req.deptId(), req.roleIds(), currentRoleIds, policy);
        }
        if (deptChanged) {
            privilegeGuard.assertTargetDeptMoveSafeForExistingRoles(id, req.deptId(), policy);
        }

        String nextStatus = resolveStatus(req.status(), ResourceStatus.valueOf(existing.getStatus()));
        if (id == DefaultAdminBootstrap.SUPER_ADMIN_USER_ID) {
            if (!ResourceStatus.ACTIVE.name().equals(nextStatus)) {
                throw new BizException(IamErrorCode.PROTECTED_RESOURCE);
            }
            if (req.roleIds() != null && !req.roleIds().contains(DefaultAdminBootstrap.SUPER_ADMIN_ROLE_ID)) {
                throw new BizException(IamErrorCode.PROTECTED_RESOURCE);
            }
        }

        existing.setDeptId(req.deptId());
        existing.setNickname(req.nickname().trim());
        existing.setEmail(trimToNull(req.email()));
        existing.setPhone(trimToNull(req.phone()));
        existing.setStatus(nextStatus);
        userMapper.updateById(existing);

        if (req.roleIds() != null) {
            replaceUserRoles(id, req.roleIds());
        }

        if (ResourceStatus.DISABLED.name().equals(nextStatus)) {
            sessionSynchronizer.kickoutUser(id);
        } else {
            sessionSynchronizer.refreshUserSession(id);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long id, ResetPasswordRequest req) {
        UserPO existing = requireUser(id);
        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        assertUserWithinPolicy(policy, existing);
        privilegeGuard.assertCanMutateUser(id, existing.getDeptId(), policy);

        String newHash = passwordHasher.hash(req.newPassword());
        int updated = userMapper.update(null, new LambdaUpdateWrapper<UserPO>()
            .eq(UserPO::getId, id)
            .set(UserPO::getPasswordHash, newHash));
        if (updated != 1) {
            throw new BizException(IamErrorCode.USER_NOT_FOUND);
        }
        sessionSynchronizer.kickoutUser(id);
    }

    public void unlock(Long id) {
        UserPO existing = requireUser(id);
        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        assertUserWithinPolicy(policy, existing);
        privilegeGuard.assertCanMutateUser(id, existing.getDeptId(), policy);
        authApplicationService.unlockUsername(existing.getUsername());
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (id == DefaultAdminBootstrap.SUPER_ADMIN_USER_ID) {
            throw new BizException(IamErrorCode.PROTECTED_RESOURCE);
        }
        UserPO existing = userMapper.selectById(id);
        if (existing != null) {
            DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
            assertUserWithinPolicy(policy, existing);
            privilegeGuard.assertCanMutateUser(id, existing.getDeptId(), policy);
        }
        userRoleMapper.delete(new LambdaQueryWrapper<UserRolePO>().eq(UserRolePO::getUserId, id));
        userMapper.deleteById(id);
        sessionSynchronizer.kickoutUser(id);
    }

    private UserPO requireUser(Long id) {
        UserPO user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException(IamErrorCode.USER_NOT_FOUND);
        }
        return user;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static void assertUserWithinPolicy(DataScopePolicy policy, UserPO target) {
        if (policy == null || !policy.allowsUser(target.getId(), target.getDeptId())) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "无权操作当前数据范围之外的成员");
        }
    }

    private static void assertDeptWithinPolicy(DataScopePolicy policy, Long targetDeptId) {
        if (policy == null || !policy.allowsDept(targetDeptId)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "无权将成员分配至当前数据范围之外的部门");
        }
    }

    private static Long resolveDefaultImportDeptId(DataScopePolicy policy) {
        if (policy == null) {
            return null;
        }
        if (policy.isUnrestricted()) {
            return 1L;
        }
        Long callerDept = SecurityContext.currentUserOptional().map(u -> u.deptId()).orElse(null);
        if (callerDept != null && policy.allowsDept(callerDept)) {
            return callerDept;
        }
        return policy.allowedDeptIds().stream().findFirst().orElse(null);
    }

    private static String validateCsvRow(String username, String nickname, String email, String phone) {
        if (username.length() < 3 || username.length() > 64) {
            return "用户名长度需在 3~64 位之间";
        }
        if (nickname.isBlank() || nickname.length() > 64) {
            return "昵称不能为空且不超过 64 字";
        }
        if (!email.isBlank() && (email.length() > 128 || !SIMPLE_EMAIL.matcher(email).matches())) {
            return "邮箱格式不正确或超过 128 字符";
        }
        if (phone.length() > 32) {
            return "手机号长度不能超过 32 字符";
        }
        return null;
    }

    private static String resolveStatus(String raw, ResourceStatus defaultStatus) {
        if (raw == null || raw.isBlank()) {
            return defaultStatus.name();
        }
        try {
            return ResourceStatus.valueOf(raw.trim()).name();
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "状态值必须为 ACTIVE 或 DISABLED");
        }
    }

    private LambdaQueryWrapper<UserPO> buildFilterWrapper(String keyword, String status, Long deptId) {
        LambdaQueryWrapper<UserPO> wrapper = new LambdaQueryWrapper<UserPO>()
            .eq(deptId != null, UserPO::getDeptId, deptId)
            .eq(status != null && !status.isBlank(), UserPO::getStatus, status)
            .and(keyword != null && !keyword.isBlank(), w -> w
                .like(UserPO::getUsername, keyword)
                .or().like(UserPO::getNickname, keyword)
                .or().like(UserPO::getEmail, keyword))
            .orderByDesc(UserPO::getCreatedAt);
        DataScopeQueryHelper.apply(wrapper, dataScopeResolver.resolveCurrentPolicy(), UserPO::getDeptId, UserPO::getId);
        return wrapper;
    }

    private void replaceUserRoles(Long userId, List<Long> roleIds) {
        userRoleMapper.delete(new LambdaQueryWrapper<UserRolePO>().eq(UserRolePO::getUserId, userId));
        if (roleIds == null || roleIds.isEmpty()) {
            return;
        }
        roleIds.stream()
            .filter(Objects::nonNull)
            .distinct()
            .forEach(roleId -> userRoleMapper.insert(new UserRolePO(userId, roleId)));
    }

    private static String cell(List<String> row, int idx) {
        return idx < row.size() && row.get(idx) != null ? row.get(idx).trim() : "";
    }

    private static UserResponse toResponse(UserPO po, String deptName, List<Long> roleIds) {
        return new UserResponse(
            po.getId(),
            po.getDeptId(),
            deptName,
            po.getUsername(),
            po.getNickname(),
            po.getEmail(),
            po.getPhone(),
            po.getAvatar(),
            po.getStatus(),
            roleIds,
            po.getLastLoginAt(),
            po.getCreatedAt()
        );
    }
}
