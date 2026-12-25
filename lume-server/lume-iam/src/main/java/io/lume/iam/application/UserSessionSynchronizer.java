package io.lume.iam.application;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.realtime.SseHub;
import io.lume.framework.security.LoginUser;
import io.lume.framework.security.SecurityContext;
import io.lume.iam.domain.enums.ResourceStatus;
import io.lume.iam.infrastructure.persistence.mapper.MenuMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserRoleMapper;
import io.lume.iam.infrastructure.persistence.po.MenuPO;
import io.lume.iam.infrastructure.persistence.po.RolePO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import io.lume.iam.infrastructure.persistence.po.UserRolePO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Single source of truth for assembling {@link LoginUser} principals and keeping active Sa-Token
 * sessions synchronized whenever user status, department, password, or role grants change.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserSessionSynchronizer {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final MenuMapper menuMapper;
    private final UserRoleMapper userRoleMapper;
    private final SseHub sseHub;

    public LoginUser buildLoginUser(UserPO user) {
        List<RolePO> roles = roleMapper.selectActiveByUserId(user.getId());
        Set<String> roleCodes = roles.stream()
            .map(RolePO::getCode)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        boolean superAdmin = roleCodes.contains(LoginUser.SUPER_ADMIN_ROLE);

        Set<String> permissions;
        if (superAdmin) {
            permissions = Set.of(LoginUser.ALL_PERMISSION);
        } else {
            permissions = menuMapper.selectActiveByUserId(user.getId()).stream()
                .map(MenuPO::getPermission)
                .filter(p -> p != null && !p.isBlank())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        }

        String dataScope = roles.stream().map(RolePO::getDataScope).findFirst().orElse("SELF");
        return new LoginUser(
            user.getId(),
            user.getUsername(),
            user.getNickname(),
            user.getDeptId(),
            roleCodes,
            permissions,
            dataScope
        );
    }

    public void kickoutUser(Long userId) {
        if (userId == null) {
            return;
        }
        runAfterCommit(() -> {
            try {
                StpUtil.kickout(userId);
            } catch (Exception ex) {
                log.warn("Failed to kick out Sa-Token session for user {}: {}", userId, ex.getMessage());
            }
            try {
                sseHub.disconnectUser(userId);
            } catch (Exception ex) {
                log.warn("Failed to close SSE connections for user {}: {}", userId, ex.getMessage());
            }
        });
    }

    public void kickoutOtherTokens(Long userId, String keepToken) {
        if (userId == null) {
            return;
        }
        runAfterCommit(() -> {
            List<String> kickedSessionIds = new java.util.ArrayList<>();
            try {
                for (String token : StpUtil.getTokenValueListByLoginId(userId)) {
                    if (keepToken == null || !keepToken.equals(token)) {
                        String sid = SecurityContext.sessionIdForToken(token);
                        StpUtil.kickoutByTokenValue(token);
                        SecurityContext.deleteSessionIndex(sid);
                        if (sid != null) {
                            kickedSessionIds.add(sid);
                        }
                    }
                }
            } catch (Exception ex) {
                log.warn("Failed to kick other tokens for user {}: {}", userId, ex.getMessage());
            }
            for (String sid : kickedSessionIds) {
                try {
                    sseHub.disconnectSession(userId, sid);
                } catch (Exception ex) {
                    log.warn("Failed to close SSE session {} for user {}: {}", sid, userId, ex.getMessage());
                }
            }
        });
    }

    public void refreshUserSession(Long userId) {
        if (userId == null) {
            return;
        }
        runAfterCommit(() -> doRefreshUserSession(userId));
    }

    public void refreshRoleSessions(Long roleId) {
        if (roleId == null) {
            return;
        }
        List<Long> affectedUserIds = userRoleMapper.selectList(
                new LambdaQueryWrapper<UserRolePO>().eq(UserRolePO::getRoleId, roleId))
            .stream()
            .map(UserRolePO::getUserId)
            .distinct()
            .toList();
        if (affectedUserIds.isEmpty()) {
            return;
        }
        runAfterCommit(() -> {
            for (Long userId : affectedUserIds) {
                doRefreshUserSession(userId);
            }
        });
    }

    private void doRefreshUserSession(Long userId) {
        try {
            SaSession session = StpUtil.getSessionByLoginId(userId, false);
            if (session == null) {
                return;
            }
            UserPO user = userMapper.selectById(userId);
            if (user == null || !ResourceStatus.ACTIVE.name().equals(user.getStatus())) {
                StpUtil.kickout(userId);
                sseHub.disconnectUser(userId);
                return;
            }
            session.set(SecurityContext.SESSION_USER_KEY, buildLoginUser(user));
        } catch (Exception ex) {
            log.debug("Skipped session refresh for user {}: {}", userId, ex.getMessage());
        }
    }

    private static void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
