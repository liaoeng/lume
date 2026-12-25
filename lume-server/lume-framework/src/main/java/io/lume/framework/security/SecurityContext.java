package io.lume.framework.security;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.exception.SaTokenException;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Static accessor for the current authenticated user backed by Sa-Token.
 */
public final class SecurityContext {

    public static final String SESSION_USER_KEY = "lume:login-user";
    public static final String TOKEN_META_KEY = "lume:token-meta";
    public static final String SESSION_INDEX_PREFIX = "lume:sid:";

    private SecurityContext() {
    }

    public static String login(LoginUser user) {
        return login(user, "", "");
    }

    public static String login(LoginUser user, String clientIp, String userAgent) {
        StpUtil.login(user.userId());
        StpUtil.getSession().set(SESSION_USER_KEY, user);
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        TokenSessionMetadata meta = new TokenSessionMetadata(
            sessionId,
            user.userId(),
            user.username(),
            user.nickname(),
            clientIp,
            userAgent,
            OffsetDateTime.now()
        );
        StpUtil.getTokenSession().set(TOKEN_META_KEY, meta);
        String token = StpUtil.getTokenValue();
        try {
            long ttl = Math.max(60L, StpUtil.getTokenTimeout());
            SaManager.getSaTokenDao().set(SESSION_INDEX_PREFIX + sessionId, token, ttl);
        } catch (Exception ignored) {
        }
        return token;
    }

    public static void refresh(LoginUser user) {
        if (hasValidWebContext() && StpUtil.isLogin()) {
            StpUtil.getSession().set(SESSION_USER_KEY, user);
        }
    }

    public static void logout() {
        if (hasValidWebContext() && StpUtil.isLogin()) {
            String sessionId = currentSessionId();
            StpUtil.logout();
            deleteSessionIndex(sessionId);
        }
    }

    public static String currentSessionId() {
        if (!hasValidWebContext()) {
            return null;
        }
        try {
            if (!StpUtil.isLogin()) {
                return null;
            }
            return sessionIdForToken(StpUtil.getTokenValue());
        } catch (SaTokenException ex) {
            return null;
        }
    }

    public static String sessionIdForToken(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            SaSession tokenSession = StpUtil.getStpLogic().getTokenSessionByToken(token, false);
            if (tokenSession != null && tokenSession.get(TOKEN_META_KEY) instanceof TokenSessionMetadata meta) {
                return meta.sessionId();
            }
        } catch (Exception ignored) {
        }
        return fallbackSessionId(token);
    }

    public static void deleteSessionIndex(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        try {
            SaManager.getSaTokenDao().delete(SESSION_INDEX_PREFIX + sessionId);
        } catch (Exception ignored) {
        }
    }

    private static String fallbackSessionId(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 12);
        } catch (NoSuchAlgorithmException ex) {
            return Integer.toHexString(token.hashCode());
        }
    }

    public static LoginUser currentUser() {
        return currentUserOptional()
            .orElseThrow(() -> new BizException(CommonErrorCode.UNAUTHORIZED));
    }

    public static Optional<LoginUser> currentUserOptional() {
        if (!hasValidWebContext()) {
            return Optional.empty();
        }
        try {
            if (!StpUtil.isLogin()) {
                return Optional.empty();
            }
            Object raw = StpUtil.getSession().get(SESSION_USER_KEY);
            if (raw instanceof LoginUser loginUser) {
                return Optional.of(loginUser);
            }
            return Optional.empty();
        } catch (SaTokenException ex) {
            return Optional.empty();
        }
    }

    private static boolean hasValidWebContext() {
        try {
            return SaHolder.getContext().isValid();
        } catch (Exception ex) {
            return false;
        }
    }

    public static Long currentUserId() {
        return currentUserOptional().map(LoginUser::userId).orElse(null);
    }

    public static boolean isSuperAdmin() {
        return currentUserOptional().map(LoginUser::isSuperAdmin).orElse(false);
    }
}
