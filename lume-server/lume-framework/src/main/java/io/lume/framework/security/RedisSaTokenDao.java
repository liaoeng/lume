package io.lume.framework.security;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.util.SaFoxUtil;
import io.lume.framework.web.JacksonConfiguration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisStringCommands.SetOption;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.types.Expiration;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis-backed {@link SaTokenDao} implementation for multi-instance deployments,
 * activated when {@code lume.security.session-store=redis}.
 * Uses typed Jackson JSON serialization (never Java {@code ObjectInputStream})
 * and atomic {@code KEEPTTL} updates.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "lume.security", name = "session-store", havingValue = "redis")
public class RedisSaTokenDao implements SaTokenDao {

    private static final String SESSION_PREFIX = "lume-session:";
    private static final String JSON_PREFIX = "lume-json:";
    private static final int MAX_SCAN_KEYS = 20_000;
    private static final JsonMapper DEFAULT_MAPPER = JsonMapper.builder()
        .addModule(new JacksonConfiguration().lumeJacksonModule())
        .build();

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;

    public RedisSaTokenDao(StringRedisTemplate redisTemplate) {
        this(redisTemplate, DEFAULT_MAPPER);
    }

    @Autowired
    public RedisSaTokenDao(StringRedisTemplate redisTemplate, JsonMapper jsonMapper) {
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper != null ? jsonMapper : DEFAULT_MAPPER;
    }

    record StoredTokenMeta(
        String sessionId,
        Long userId,
        String username,
        String nickname,
        String clientIp,
        String userAgent,
        String loginAtIso
    ) {
        static StoredTokenMeta from(TokenSessionMetadata meta) {
            if (meta == null) {
                return null;
            }
            return new StoredTokenMeta(
                meta.sessionId(),
                meta.userId(),
                meta.username(),
                meta.nickname(),
                meta.clientIp(),
                meta.userAgent(),
                meta.loginAt() == null ? null : meta.loginAt().toString()
            );
        }

        TokenSessionMetadata toMetadata() {
            OffsetDateTime parsed = loginAtIso == null || loginAtIso.isBlank() ? null : OffsetDateTime.parse(loginAtIso);
            return new TokenSessionMetadata(sessionId, userId, username, nickname, clientIp, userAgent, parsed);
        }
    }

    record StoredSaSession(
        String id,
        String type,
        String loginType,
        String loginId,
        boolean numericLoginId,
        String token,
        long createTime,
        int historyTerminalCount,
        List<SaTerminalInfo> terminalList,
        LoginUser loginUser,
        StoredTokenMeta tokenMeta,
        Map<String, Object> extraData
    ) {
    }

    @Override
    public String get(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    @Override
    public void set(String key, String value, long timeout) {
        if (timeout == 0 || timeout <= NOT_VALUE_EXPIRE) {
            return;
        }
        if (timeout == NEVER_EXPIRE) {
            redisTemplate.opsForValue().set(key, value);
        } else {
            redisTemplate.opsForValue().set(key, value, Duration.ofSeconds(timeout));
        }
    }

    @Override
    public void update(String key, String value) {
        if (key == null || value == null) {
            return;
        }
        // Atomic SET key value KEEPTTL XX: updates only if key exists without racing TTL
        redisTemplate.execute((RedisCallback<Boolean>) connection -> connection.stringCommands().set(
            key.getBytes(StandardCharsets.UTF_8),
            value.getBytes(StandardCharsets.UTF_8),
            Expiration.keepTtl(),
            SetOption.ifPresent()
        ));
    }

    @Override
    public void delete(String key) {
        redisTemplate.delete(key);
    }

    @Override
    public long getTimeout(String key) {
        Long expire = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        return expire == null ? NOT_VALUE_EXPIRE : expire;
    }

    @Override
    public void updateTimeout(String key, long timeout) {
        if (timeout == NEVER_EXPIRE) {
            long current = getTimeout(key);
            if (current != NEVER_EXPIRE && current != NOT_VALUE_EXPIRE) {
                redisTemplate.persist(key);
            }
            return;
        }
        if (timeout <= 0) {
            delete(key);
            return;
        }
        redisTemplate.expire(key, Duration.ofSeconds(timeout));
    }

    @Override
    public Object getObject(String key) {
        String raw = redisTemplate.opsForValue().get(key);
        if (raw == null) {
            return null;
        }
        return deserializeRaw(raw, jsonMapper);
    }

    @Override
    public <T> T getObject(String key, Class<T> classType) {
        Object value = getObject(key);
        if (classType != null && classType.isInstance(value)) {
            return classType.cast(value);
        }
        return null;
    }

    @Override
    public void setObject(String key, Object object, long timeout) {
        if (timeout == 0 || timeout <= NOT_VALUE_EXPIRE || object == null) {
            return;
        }
        set(key, serializeRaw(object, jsonMapper), timeout);
    }

    @Override
    public void updateObject(String key, Object object) {
        if (object == null) {
            return;
        }
        update(key, serializeRaw(object, jsonMapper));
    }

    @Override
    public void deleteObject(String key) {
        delete(key);
    }

    @Override
    public long getObjectTimeout(String key) {
        return getTimeout(key);
    }

    @Override
    public void updateObjectTimeout(String key, long timeout) {
        updateTimeout(key, timeout);
    }

    @Override
    public SaSession getSession(String sessionId) {
        return getObject(sessionId, SaSession.class);
    }

    @Override
    public void setSession(SaSession session, long timeout) {
        if (session != null) {
            setObject(session.getId(), session, timeout);
        }
    }

    @Override
    public void updateSession(SaSession session) {
        if (session != null) {
            updateObject(session.getId(), session);
        }
    }

    @Override
    public void deleteSession(String sessionId) {
        deleteObject(sessionId);
    }

    @Override
    public long getSessionTimeout(String sessionId) {
        return getObjectTimeout(sessionId);
    }

    @Override
    public void updateSessionTimeout(String sessionId, long timeout) {
        updateObjectTimeout(sessionId, timeout);
    }

    @Override
    public List<String> searchData(String prefix, String keyword, int start, int size, boolean sortType) {
        String safePrefix = escapeGlob(prefix == null ? "" : prefix);
        String safeKeyword = escapeGlob(keyword == null ? "" : keyword);
        String pattern = safePrefix + "*" + safeKeyword + "*";
        List<String> matchedKeys = redisTemplate.execute((RedisCallback<List<String>>) connection -> {
            Set<String> keys = new LinkedHashSet<>();
            ScanOptions options = ScanOptions.scanOptions().match(pattern).count(500).build();
            try (Cursor<byte[]> cursor = scanKeys(connection, options)) {
                while (cursor.hasNext() && keys.size() < MAX_SCAN_KEYS) {
                    keys.add(new String(cursor.next(), StandardCharsets.UTF_8));
                }
            }
            return new ArrayList<>(keys);
        });
        if (matchedKeys == null || matchedKeys.isEmpty()) {
            return List.of();
        }
        return SaFoxUtil.searchList(matchedKeys, start, size, sortType);
    }

    private static Cursor<byte[]> scanKeys(RedisConnection connection, ScanOptions options) {
        return connection.keyCommands().scan(options);
    }

    static String escapeGlob(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\\' || c == '*' || c == '?' || c == '[' || c == ']') {
                sb.append('\\');
            }
            sb.append(c);
        }
        return sb.toString();
    }

    static String serializeObject(Object object) {
        return serializeRaw(object, DEFAULT_MAPPER);
    }

    static Object deserializeObject(String encoded) {
        return deserializeRaw(encoded, DEFAULT_MAPPER);
    }

    private static String serializeRaw(Object object, JsonMapper mapper) {
        try {
            if (object instanceof SaSession session) {
                Object rawLoginId = session.getLoginId();
                boolean numericLoginId = rawLoginId instanceof Number;
                String loginIdStr = rawLoginId == null ? null : String.valueOf(rawLoginId);

                LoginUser loginUser = null;
                TokenSessionMetadata tokenMeta = null;
                Map<String, Object> extraData = new LinkedHashMap<>();
                Map<String, Object> dataMap = session.getDataMap();
                if (dataMap != null) {
                    for (Map.Entry<String, Object> entry : dataMap.entrySet()) {
                        String k = entry.getKey();
                        Object v = entry.getValue();
                        if (SecurityContext.SESSION_USER_KEY.equals(k) && v instanceof LoginUser lu) {
                            loginUser = lu;
                        } else if (SecurityContext.TOKEN_META_KEY.equals(k) && v instanceof TokenSessionMetadata tm) {
                            tokenMeta = tm;
                        } else {
                            extraData.put(k, v);
                        }
                    }
                }
                List<SaTerminalInfo> terminals = session.getTerminalList() == null
                    ? List.of()
                    : new ArrayList<>(session.getTerminalList());
                StoredSaSession dto = new StoredSaSession(
                    session.getId(),
                    session.getType(),
                    session.getLoginType(),
                    loginIdStr,
                    numericLoginId,
                    session.getToken(),
                    session.getCreateTime(),
                    session.getHistoryTerminalCount(),
                    terminals,
                    loginUser,
                    StoredTokenMeta.from(tokenMeta),
                    extraData.isEmpty() ? null : extraData
                );
                return SESSION_PREFIX + mapper.writeValueAsString(dto);
            }
            return JSON_PREFIX + mapper.writeValueAsString(object);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize Sa-Token session object", ex);
        }
    }

    private static Object deserializeRaw(String raw, JsonMapper mapper) {
        if (raw == null) {
            return null;
        }
        try {
            if (raw.startsWith(SESSION_PREFIX)) {
                StoredSaSession dto = mapper.readValue(raw.substring(SESSION_PREFIX.length()), StoredSaSession.class);
                if (dto == null) {
                    return null;
                }
                SaSession session = new SaSession(dto.id());
                session.setType(dto.type());
                session.setLoginType(dto.loginType());
                if (dto.loginId() != null) {
                    if (dto.numericLoginId()) {
                        try {
                            session.setLoginId(Long.valueOf(dto.loginId()));
                        } catch (NumberFormatException ex) {
                            session.setLoginId(dto.loginId());
                        }
                    } else {
                        session.setLoginId(dto.loginId());
                    }
                }
                session.setToken(dto.token());
                session.setCreateTime(dto.createTime());
                session.setHistoryTerminalCount(dto.historyTerminalCount());
                if (dto.terminalList() != null) {
                    session.setTerminalList(new ArrayList<>(dto.terminalList()));
                }
                if (dto.extraData() != null) {
                    dto.extraData().forEach(session::set);
                }
                if (dto.loginUser() != null) {
                    session.set(SecurityContext.SESSION_USER_KEY, dto.loginUser());
                }
                if (dto.tokenMeta() != null) {
                    session.set(SecurityContext.TOKEN_META_KEY, dto.tokenMeta().toMetadata());
                }
                return session;
            }
            if (raw.startsWith(JSON_PREFIX)) {
                return mapper.readValue(raw.substring(JSON_PREFIX.length()), Object.class);
            }
            return null;
        } catch (Exception ex) {
            log.warn("Failed to deserialize Sa-Token session object from Redis: {}", ex.getMessage());
            return null;
        }
    }
}
