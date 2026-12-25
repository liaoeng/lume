package io.lume.iam.application;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.core.RuntimeConfigProvider;
import io.lume.framework.realtime.SseHub;
import io.lume.framework.security.LoginUser;
import io.lume.framework.security.PasswordHasher;
import io.lume.framework.security.SecurityContext;
import io.lume.framework.security.SecurityProperties;
import io.lume.framework.storage.AvatarReplacedEvent;
import io.lume.iam.api.IamErrorCode;
import io.lume.iam.domain.enums.ResourceStatus;
import io.lume.iam.infrastructure.persistence.mapper.LoginLogMapper;
import io.lume.iam.infrastructure.persistence.mapper.RoleMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserRoleMapper;
import io.lume.iam.infrastructure.persistence.po.LoginLogPO;
import io.lume.iam.infrastructure.persistence.po.RolePO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import io.lume.iam.infrastructure.persistence.po.UserRolePO;
import io.lume.iam.web.dto.AuthDtos.AuthConfigResponse;
import io.lume.iam.web.dto.AuthDtos.ChangePasswordRequest;
import io.lume.iam.web.dto.AuthDtos.LoginRequest;
import io.lume.iam.web.dto.AuthDtos.LoginResponse;
import io.lume.iam.web.dto.AuthDtos.RegisterRequest;
import io.lume.iam.web.dto.AuthDtos.UpdateProfileRequest;
import io.lume.iam.web.dto.AuthDtos.UserProfileResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Authentication, self-registration, lockout protection, and personal profile service.
 */
@Service
public class AuthApplicationService {

    private static final String LOGIN_RETRY_PREFIX = "lume:auth:retry:";
    private static final String CONFIG_REGISTER_ENABLED = "auth.register.enabled";
    private static final String CONFIG_SITE_NAME = "site.name";
    private static final long DEFAULT_MEMBER_ROLE_ID = 2L;
    private static final int MAX_FALLBACK_ENTRIES = 10_000;
    private static final Pattern SAFE_AVATAR_URL = Pattern.compile("^(https?://|/(?!/))\\S*$");
    private static final DefaultRedisScript<Long> ATOMIC_RETRY_SCRIPT = new DefaultRedisScript<>(
        "local c = redis.call('INCR', KEYS[1]); " +
        "if c == 1 or c >= tonumber(ARGV[2]) or redis.call('TTL', KEYS[1]) == -1 then redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) end; " +
        "return c",
        Long.class
    );

    private record FallbackRetryState(int attempts, Instant expiresAt) {
    }

    private final Map<String, FallbackRetryState> fallbackRetries = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> inFlightAttempts = new ConcurrentHashMap<>();

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final LoginLogMapper loginLogMapper;
    private final MenuApplicationService menuApplicationService;
    private final CaptchaApplicationService captchaApplicationService;
    private final UserSessionSynchronizer sessionSynchronizer;
    private final PasswordHasher passwordHasher;
    private final SecurityProperties securityProperties;
    private final StringRedisTemplate redisTemplate;
    private final ObjectProvider<RuntimeConfigProvider> runtimeConfigProvider;
    private final SseHub sseHub;
    private final ApplicationEventPublisher eventPublisher;
    private final String dummyPasswordHash;

    public AuthApplicationService(
        UserMapper userMapper,
        RoleMapper roleMapper,
        UserRoleMapper userRoleMapper,
        LoginLogMapper loginLogMapper,
        MenuApplicationService menuApplicationService,
        CaptchaApplicationService captchaApplicationService,
        UserSessionSynchronizer sessionSynchronizer,
        PasswordHasher passwordHasher,
        SecurityProperties securityProperties,
        StringRedisTemplate redisTemplate,
        ObjectProvider<RuntimeConfigProvider> runtimeConfigProvider,
        SseHub sseHub
    ) {
        this(
            userMapper, roleMapper, userRoleMapper, loginLogMapper,
            menuApplicationService, captchaApplicationService, sessionSynchronizer,
            passwordHasher, securityProperties, redisTemplate, runtimeConfigProvider,
            sseHub, null
        );
    }

    @Autowired
    public AuthApplicationService(
        UserMapper userMapper,
        RoleMapper roleMapper,
        UserRoleMapper userRoleMapper,
        LoginLogMapper loginLogMapper,
        MenuApplicationService menuApplicationService,
        CaptchaApplicationService captchaApplicationService,
        UserSessionSynchronizer sessionSynchronizer,
        PasswordHasher passwordHasher,
        SecurityProperties securityProperties,
        StringRedisTemplate redisTemplate,
        ObjectProvider<RuntimeConfigProvider> runtimeConfigProvider,
        SseHub sseHub,
        ApplicationEventPublisher eventPublisher
    ) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.loginLogMapper = loginLogMapper;
        this.menuApplicationService = menuApplicationService;
        this.captchaApplicationService = captchaApplicationService;
        this.sessionSynchronizer = sessionSynchronizer;
        this.passwordHasher = passwordHasher;
        this.securityProperties = securityProperties;
        this.redisTemplate = redisTemplate;
        this.runtimeConfigProvider = runtimeConfigProvider;
        this.sseHub = sseHub;
        this.eventPublisher = eventPublisher;
        this.dummyPasswordHash = passwordHasher.hash("lume-constant-time-dummy-password");
    }

    public AuthConfigResponse getAuthConfig() {
        RuntimeConfigProvider cfg = runtimeConfigProvider.getIfAvailable();
        boolean registerEnabled = cfg != null && cfg.getBoolean(CONFIG_REGISTER_ENABLED, false);
        String siteName = cfg != null ? cfg.getString(CONFIG_SITE_NAME, "Lume") : "Lume";
        return new AuthConfigResponse(securityProperties.isCaptchaEnabled(), registerEnabled, siteName);
    }

    public LoginResponse login(LoginRequest request, String clientIp, String userAgent) {
        String username = request.username().trim();
        String safeIp = truncate(clientIp, 64);
        captchaApplicationService.verifyIfEnabled(request.captchaKey(), request.captchaCode());

        int maxRetries = Math.max(1, securityProperties.getMaxLoginRetries());
        int persistedRetries = checkNotLocked(username, maxRetries);
        acquireAttemptSlot(username, maxRetries, persistedRetries);

        try {
            UserPO user = userMapper.selectOne(new LambdaQueryWrapper<UserPO>().eq(UserPO::getUsername, username));
            String hashToVerify = (user != null && user.getPasswordHash() != null)
                ? user.getPasswordHash()
                : dummyPasswordHash;
            boolean passwordMatches = passwordHasher.matches(request.password(), hashToVerify);

            if (user == null || !passwordMatches) {
                recordFailureRetry(username);
                recordLoginLog(username, safeIp, userAgent, false, IamErrorCode.INVALID_CREDENTIALS.message());
                throw new BizException(IamErrorCode.INVALID_CREDENTIALS);
            }
            if (!ResourceStatus.ACTIVE.name().equals(user.getStatus())) {
                recordLoginLog(username, safeIp, userAgent, false, IamErrorCode.ACCOUNT_DISABLED.message());
                throw new BizException(IamErrorCode.ACCOUNT_DISABLED);
            }

            // Targeted conditional update prevents overwriting concurrent admin bans, password resets, or dept moves
            int updated = userMapper.update(null, new LambdaUpdateWrapper<UserPO>()
                .eq(UserPO::getId, user.getId())
                .eq(UserPO::getStatus, ResourceStatus.ACTIVE.name())
                .set(UserPO::getLastLoginIp, safeIp)
                .set(UserPO::getLastLoginAt, OffsetDateTime.now()));
            if (updated != 1) {
                recordLoginLog(username, safeIp, userAgent, false, IamErrorCode.ACCOUNT_DISABLED.message());
                throw new BizException(IamErrorCode.ACCOUNT_DISABLED);
            }

            UserPO freshUser = userMapper.selectById(user.getId());
            if (freshUser == null || !ResourceStatus.ACTIVE.name().equals(freshUser.getStatus())) {
                recordLoginLog(username, safeIp, userAgent, false, IamErrorCode.ACCOUNT_DISABLED.message());
                throw new BizException(IamErrorCode.ACCOUNT_DISABLED);
            }

            clearRetries(username);
            LoginUser loginUser = sessionSynchronizer.buildLoginUser(freshUser);
            String token = SecurityContext.login(loginUser, safeIp, userAgent);
            recordLoginLog(username, safeIp, userAgent, true, "登录成功");
            return new LoginResponse(token, "Bearer", StpUtil.getTokenTimeout());
        } finally {
            releaseAttemptSlot(username);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Long register(RegisterRequest request, String clientIp, String userAgent) {
        if (!getAuthConfig().registerEnabled()) {
            throw new BizException(IamErrorCode.REGISTER_DISABLED);
        }
        captchaApplicationService.verifyIfEnabled(request.captchaKey(), request.captchaCode());

        String username = request.username().trim();
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<UserPO>().eq(UserPO::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BizException(IamErrorCode.USER_EXISTS);
        }

        UserPO po = new UserPO();
        po.setDeptId(1L);
        po.setUsername(username);
        po.setPasswordHash(passwordHasher.hash(request.password()));
        po.setNickname(request.nickname().trim());
        po.setEmail(request.email());
        po.setStatus(ResourceStatus.ACTIVE.name());
        userMapper.insert(po);

        RolePO defaultRole = roleMapper.selectById(DEFAULT_MEMBER_ROLE_ID);
        if (defaultRole != null) {
            userRoleMapper.insert(new UserRolePO(po.getId(), defaultRole.getId()));
        }
        recordLoginLog(username, truncate(clientIp, 64), userAgent, true, "自助注册成功");
        return po.getId();
    }

    public void logout() {
        Long userId = SecurityContext.currentUserId();
        String sessionId = SecurityContext.currentSessionId();
        SecurityContext.logout();
        if (userId != null) {
            if (sessionId != null) {
                sseHub.disconnectSession(userId, sessionId);
            }
            try {
                if (StpUtil.getTokenValueListByLoginId(userId).isEmpty()) {
                    sseHub.disconnectUser(userId);
                }
            } catch (Exception ignored) {
                sseHub.disconnectUser(userId);
            }
        }
    }

    public UserProfileResponse currentProfile() {
        LoginUser session = SecurityContext.currentUser();
        UserPO user = requireActiveSelf(session.userId());
        LoginUser liveUser = sessionSynchronizer.buildLoginUser(user);
        SecurityContext.refresh(liveUser);
        var navigation = menuApplicationService.listNavigationForUser(user.getId(), liveUser.isSuperAdmin());
        return new UserProfileResponse(
            user.getId(),
            user.getUsername(),
            user.getNickname(),
            user.getEmail(),
            user.getPhone(),
            user.getAvatar(),
            user.getDeptId(),
            liveUser.roles(),
            liveUser.permissions(),
            navigation,
            user.getLastLoginAt()
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateProfile(UpdateProfileRequest request) {
        LoginUser session = SecurityContext.currentUser();
        UserPO user = requireActiveSelf(session.userId());
        String nextAvatar = sanitizeAvatarUrl(request.avatar());
        String oldAvatar = user.getAvatar();

        int updated = userMapper.update(null, new LambdaUpdateWrapper<UserPO>()
            .eq(UserPO::getId, user.getId())
            .eq(UserPO::getStatus, ResourceStatus.ACTIVE.name())
            .set(UserPO::getNickname, request.nickname().trim())
            .set(UserPO::getEmail, trimToNull(request.email()))
            .set(UserPO::getPhone, trimToNull(request.phone()))
            .set(UserPO::getAvatar, nextAvatar));
        if (updated != 1) {
            SecurityContext.logout();
            sseHub.disconnectUser(user.getId());
            throw new BizException(IamErrorCode.ACCOUNT_DISABLED);
        }

        if (eventPublisher != null && oldAvatar != null && !Objects.equals(oldAvatar, nextAvatar)) {
            publishAfterCommit(new AvatarReplacedEvent(user.getId(), oldAvatar, nextAvatar));
        }
        sessionSynchronizer.refreshUserSession(user.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void changePassword(ChangePasswordRequest request) {
        LoginUser session = SecurityContext.currentUser();
        UserPO user = requireActiveSelf(session.userId());
        if (!passwordHasher.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new BizException(IamErrorCode.OLD_PASSWORD_MISMATCH);
        }
        String newHash = passwordHasher.hash(request.newPassword());
        int updated = userMapper.update(null, new LambdaUpdateWrapper<UserPO>()
            .eq(UserPO::getId, user.getId())
            .eq(UserPO::getStatus, ResourceStatus.ACTIVE.name())
            .eq(UserPO::getPasswordHash, user.getPasswordHash())
            .set(UserPO::getPasswordHash, newHash));
        if (updated != 1) {
            throw new BizException(CommonErrorCode.CONFLICT, "账号状态或密码已被变更，请重新登录后重试");
        }
        sessionSynchronizer.kickoutOtherTokens(user.getId(), StpUtil.getTokenValue());
    }

    private void publishAfterCommit(Object event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    eventPublisher.publishEvent(event);
                }
            });
        } else {
            eventPublisher.publishEvent(event);
        }
    }

    private static String sanitizeAvatarUrl(String raw) {
        String trimmed = trimToNull(raw);
        if (trimmed == null) {
            return null;
        }
        if (!SAFE_AVATAR_URL.matcher(trimmed).matches()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "头像地址格式不合法");
        }
        return trimmed;
    }

    private UserPO requireActiveSelf(Long userId) {
        UserPO user = userMapper.selectById(userId);
        if (user == null) {
            SecurityContext.logout();
            sseHub.disconnectUser(userId);
            throw new BizException(IamErrorCode.USER_NOT_FOUND);
        }
        if (!ResourceStatus.ACTIVE.name().equals(user.getStatus())) {
            SecurityContext.logout();
            sseHub.disconnectUser(userId);
            throw new BizException(IamErrorCode.ACCOUNT_DISABLED);
        }
        return user;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public void unlockUsername(String username) {
        if (username != null && !username.isBlank()) {
            clearRetries(username.trim());
        }
    }

    private int checkNotLocked(String username, int maxRetries) {
        int localAttempts = 0;
        FallbackRetryState localState = fallbackRetries.get(username);
        if (localState != null) {
            if (Instant.now().isAfter(localState.expiresAt())) {
                fallbackRetries.remove(username, localState);
            } else {
                localAttempts = localState.attempts();
                if (localAttempts >= maxRetries) {
                    throw new BizException(IamErrorCode.ACCOUNT_LOCKED);
                }
            }
        }
        try {
            String raw = redisTemplate.opsForValue().get(LOGIN_RETRY_PREFIX + username);
            int redisAttempts = raw == null ? 0 : Integer.parseInt(raw);
            if (redisAttempts >= maxRetries) {
                throw new BizException(IamErrorCode.ACCOUNT_LOCKED);
            }
            return Math.max(localAttempts, redisAttempts);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ignored) {
            // Fall back to mirrored local failure counter
            return localAttempts;
        }
    }

    private void acquireAttemptSlot(String username, int maxRetries, int persistedRetries) {
        AtomicInteger counter = inFlightAttempts.computeIfAbsent(username, ignored -> new AtomicInteger(0));
        while (true) {
            int current = counter.get();
            if (persistedRetries + current >= maxRetries) {
                throw new BizException(IamErrorCode.ACCOUNT_LOCKED);
            }
            if (counter.compareAndSet(current, current + 1)) {
                return;
            }
        }
    }

    private void releaseAttemptSlot(String username) {
        AtomicInteger counter = inFlightAttempts.get(username);
        if (counter != null && counter.decrementAndGet() <= 0) {
            inFlightAttempts.remove(username, counter);
        }
    }

    private void recordFailureRetry(String username) {
        int maxRetries = Math.max(1, securityProperties.getMaxLoginRetries());
        long ttlSeconds = Math.max(60L, securityProperties.getLockMinutes() * 60L);
        boolean redisRecorded = false;
        try {
            String key = LOGIN_RETRY_PREFIX + username;
            redisTemplate.execute(
                ATOMIC_RETRY_SCRIPT,
                List.of(key),
                String.valueOf(ttlSeconds),
                String.valueOf(maxRetries)
            );
            redisRecorded = true;
        } catch (Exception ignored) {
        }
        // Always mirror locally so transient Redis outages cannot reopen locked accounts
        recordLocalFailureRetry(username, maxRetries, ttlSeconds, !redisRecorded);
    }

    private void recordLocalFailureRetry(String username, int maxRetries, long ttlSeconds, boolean throwOnOverflow) {
        Instant now = Instant.now();
        if (fallbackRetries.size() >= MAX_FALLBACK_ENTRIES && !fallbackRetries.containsKey(username)) {
            fallbackRetries.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
            if (fallbackRetries.size() >= MAX_FALLBACK_ENTRIES) {
                fallbackRetries.entrySet().removeIf(entry -> entry.getValue().attempts() < maxRetries);
            }
            if (fallbackRetries.size() >= MAX_FALLBACK_ENTRIES) {
                if (throwOnOverflow) {
                    throw new BizException(CommonErrorCode.TOO_MANY_REQUESTS, "登录验证繁忙，请稍后再试");
                }
                return;
            }
        }
        fallbackRetries.compute(username, (key, prev) -> {
            if (prev == null || now.isAfter(prev.expiresAt())) {
                return new FallbackRetryState(1, now.plusSeconds(ttlSeconds));
            }
            int nextCount = prev.attempts() + 1;
            Instant nextExpiry = nextCount >= maxRetries ? now.plusSeconds(ttlSeconds) : prev.expiresAt();
            return new FallbackRetryState(nextCount, nextExpiry);
        });
    }

    private void clearRetries(String username) {
        fallbackRetries.remove(username);
        try {
            redisTemplate.delete(LOGIN_RETRY_PREFIX + username);
        } catch (Exception ignored) {
        }
    }

    private void recordLoginLog(String username, String clientIp, String userAgent, boolean success, String message) {
        LoginLogPO log = new LoginLogPO();
        log.setUsername(truncate(username, 64));
        log.setClientIp(truncate(clientIp, 64));
        log.setUserAgent(truncate(userAgent, 500));
        log.setSuccess(success);
        log.setMessage(truncate(message, 255));
        log.setLoginAt(OffsetDateTime.now());
        loginLogMapper.insert(log);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
