package io.lume.iam.application;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.realtime.SseHub;
import io.lume.framework.security.DataScopePolicy;
import io.lume.framework.security.LoginUser;
import io.lume.framework.security.SecurityContext;
import io.lume.framework.security.TokenSessionMetadata;
import io.lume.iam.api.IamErrorCode;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Manages active Sa-Token sessions for both admin monitoring and self-service device control.
 */
@Service
@RequiredArgsConstructor
public class OnlineSessionApplicationService {

    private final DataScopeResolver dataScopeResolver;
    private final UserMapper userMapper;
    private final IamPrivilegeGuard privilegeGuard;
    private final SseHub sseHub;

    public record OnlineSessionView(
        String sessionId,
        Long userId,
        String username,
        String nickname,
        String clientIp,
        String userAgent,
        OffsetDateTime loginAt,
        boolean current
    ) {
    }

    public List<OnlineSessionView> listAll(String keyword) {
        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        String currentToken = StpUtil.isLogin() ? StpUtil.getTokenValue() : null;
        String needle = keyword == null ? "" : keyword.trim().toLowerCase();
        List<String> keys = StpUtil.searchTokenValue("", 0, -1, false);
        List<OnlineSessionView> rawViews = new ArrayList<>();

        for (String key : keys) {
            String token = extractTokenValue(key);
            OnlineSessionView view = resolveSessionView(token, Objects.equals(token, currentToken));
            if (view == null) {
                continue;
            }
            if (!needle.isEmpty()) {
                boolean matches = (view.username() != null && view.username().toLowerCase().contains(needle))
                    || (view.nickname() != null && view.nickname().toLowerCase().contains(needle))
                    || (view.clientIp() != null && view.clientIp().toLowerCase().contains(needle));
                if (!matches) {
                    continue;
                }
            }
            rawViews.add(view);
        }

        List<OnlineSessionView> result = filterByPolicy(rawViews, policy);
        result.sort(Comparator.comparing(OnlineSessionView::loginAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    public List<OnlineSessionView> listMine() {
        Long userId = SecurityContext.currentUser().userId();
        String currentToken = StpUtil.getTokenValue();
        List<String> tokens = StpUtil.getTokenValueListByLoginId(userId);
        List<OnlineSessionView> result = new ArrayList<>();
        for (String token : tokens) {
            OnlineSessionView view = resolveSessionView(token, Objects.equals(token, currentToken));
            if (view != null) {
                result.add(view);
            }
        }
        result.sort(Comparator.comparing(OnlineSessionView::loginAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    public void kickoutBySessionId(String sessionId) {
        String token = findTokenBySessionId(sessionId, null);
        if (token == null) {
            throw new BizException(IamErrorCode.SESSION_NOT_FOUND);
        }
        Object loginId = StpUtil.getLoginIdByToken(token);
        Long targetUserId = parseLongSafely(loginId);
        if (targetUserId != null) {
            DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
            UserPO targetUser = userMapper.selectById(targetUserId);
            Long targetDeptId = targetUser != null ? targetUser.getDeptId() : null;
            if (policy == null || !policy.allowsUser(targetUserId, targetDeptId)) {
                throw new BizException(CommonErrorCode.FORBIDDEN, "无权强退当前数据范围之外的在线会话");
            }
            privilegeGuard.assertCanMutateUser(targetUserId, targetDeptId, policy);
        } else if (!SecurityContext.isSuperAdmin()) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "无权强退当前会话");
        }
        StpUtil.kickoutByTokenValue(token);
        SecurityContext.deleteSessionIndex(sessionId);
        if (targetUserId != null) {
            sseHub.disconnectSession(targetUserId, sessionId);
            if (StpUtil.getTokenValueListByLoginId(targetUserId).isEmpty()) {
                sseHub.disconnectUser(targetUserId);
            }
        }
    }

    private List<OnlineSessionView> filterByPolicy(List<OnlineSessionView> views, DataScopePolicy policy) {
        if (views.isEmpty()) {
            return views;
        }
        if (policy == null) {
            return new ArrayList<>();
        }
        if (policy.isUnrestricted()) {
            return views;
        }
        List<Long> userIds = views.stream()
            .map(OnlineSessionView::userId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        Map<Long, Long> deptByUser = new HashMap<>();
        for (int i = 0; i < userIds.size(); i += 1000) {
            List<Long> batch = userIds.subList(i, Math.min(i + 1000, userIds.size()));
            userMapper.selectList(new LambdaQueryWrapper<UserPO>().in(UserPO::getId, batch))
                .stream()
                .filter(u -> u.getId() != null && u.getDeptId() != null)
                .forEach(u -> deptByUser.putIfAbsent(u.getId(), u.getDeptId()));
        }

        List<OnlineSessionView> filtered = new ArrayList<>();
        for (OnlineSessionView view : views) {
            Long uid = view.userId();
            Long deptId = uid != null ? deptByUser.get(uid) : null;
            if (policy.allowsUser(uid, deptId)) {
                filtered.add(view);
            }
        }
        return filtered;
    }

    public void kickoutMine(String sessionId) {
        Long userId = SecurityContext.currentUser().userId();
        String token = findTokenBySessionId(sessionId, userId);
        if (token == null) {
            throw new BizException(IamErrorCode.SESSION_NOT_FOUND);
        }
        StpUtil.kickoutByTokenValue(token);
        SecurityContext.deleteSessionIndex(sessionId);
        if (userId != null) {
            sseHub.disconnectSession(userId, sessionId);
            if (StpUtil.getTokenValueListByLoginId(userId).isEmpty()) {
                sseHub.disconnectUser(userId);
            }
        }
    }

    private String findTokenBySessionId(String sessionId, Long requiredUserId) {
        if (sessionId == null || sessionId.isBlank()) {
            return null;
        }
        // O(1) direct index lookup avoids full Redis keyspace scans on invalid or normal session IDs
        String indexedToken = SaManager.getSaTokenDao().get(SecurityContext.SESSION_INDEX_PREFIX + sessionId);
        if (indexedToken != null && !indexedToken.isBlank()) {
            Object loginId = StpUtil.getLoginIdByToken(indexedToken);
            if (loginId != null && (requiredUserId == null || requiredUserId.equals(parseLongSafely(loginId)))) {
                return indexedToken;
            }
        }
        if (requiredUserId == null) {
            return null;
        }
        List<String> candidates = StpUtil.getTokenValueListByLoginId(requiredUserId);
        for (String token : candidates) {
            if (StpUtil.getLoginIdByToken(token) == null) {
                continue;
            }
            SaSession tokenSession = StpUtil.getStpLogic().getTokenSessionByToken(token, false);
            if (tokenSession != null && tokenSession.get(SecurityContext.TOKEN_META_KEY) instanceof TokenSessionMetadata meta) {
                if (sessionId.equals(meta.sessionId())) {
                    return token;
                }
            } else if (sessionId.equals(fallbackSessionId(token))) {
                return token;
            }
        }
        return null;
    }

    private OnlineSessionView resolveSessionView(String token, boolean current) {
        Object loginId = StpUtil.getLoginIdByToken(token);
        if (loginId == null) {
            return null;
        }
        SaSession tokenSession = StpUtil.getStpLogic().getTokenSessionByToken(token, false);
        if (tokenSession != null && tokenSession.get(SecurityContext.TOKEN_META_KEY) instanceof TokenSessionMetadata meta) {
            return new OnlineSessionView(
                meta.sessionId(),
                meta.userId(),
                meta.username(),
                meta.nickname(),
                meta.clientIp(),
                meta.userAgent(),
                meta.loginAt(),
                current
            );
        }
        SaSession accountSession = StpUtil.getSessionByLoginId(loginId, false);
        LoginUser loginUser = accountSession != null && accountSession.get(SecurityContext.SESSION_USER_KEY) instanceof LoginUser u ? u : null;
        return new OnlineSessionView(
            fallbackSessionId(token),
            loginUser != null ? loginUser.userId() : parseLongSafely(loginId),
            loginUser != null ? loginUser.username() : String.valueOf(loginId),
            loginUser != null ? loginUser.nickname() : String.valueOf(loginId),
            "",
            "",
            OffsetDateTime.now(),
            current
        );
    }

    private static String extractTokenValue(String searchKey) {
        int lastColon = searchKey.lastIndexOf(':');
        return lastColon >= 0 ? searchKey.substring(lastColon + 1) : searchKey;
    }

    private static String fallbackSessionId(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 12);
        } catch (NoSuchAlgorithmException ex) {
            return Integer.toHexString(token.hashCode());
        }
    }

    private static Long parseLongSafely(Object raw) {
        try {
            return Long.valueOf(String.valueOf(raw));
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
