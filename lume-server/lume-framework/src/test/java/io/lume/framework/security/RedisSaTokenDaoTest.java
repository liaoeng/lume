package io.lume.framework.security;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.session.SaTerminalInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisKeyCommands;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisSaTokenDaoTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    @Test
    void roundTripsSaSessionWithTokenSignsAndLinkedHashSetThroughAllowlistedFilter() {
        AtomicReference<String> stored = new AtomicReference<>();
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        doAnswer(inv -> {
            stored.set(inv.getArgument(1));
            return null;
        }).when(valueOps).set(eq("Authorization:login:session:1"), any(String.class), eq(Duration.ofSeconds(3600)));
        when(valueOps.get("Authorization:login:session:1")).thenAnswer(inv -> stored.get());

        RedisSaTokenDao dao = new RedisSaTokenDao(redisTemplate);
        SaSession session = new SaSession("Authorization:login:session:1");
        session.addTerminal(new SaTerminalInfo().setTokenValue("tok-abc").setDeviceType("PC"));
        Set<String> roles = new LinkedHashSet<>(List.of("SUPER_ADMIN", "MEMBER"));
        LoginUser principal = new LoginUser(1901234567890123456L, "admin", "管理员", 1L, roles, Set.of("*:*:*"), "ALL");
        TokenSessionMetadata meta = new TokenSessionMetadata("sid-1", 1901234567890123456L, "admin", "管理员", "127.0.0.1", "Mozilla", OffsetDateTime.now());
        session.set(SecurityContext.SESSION_USER_KEY, principal);
        session.set(SecurityContext.TOKEN_META_KEY, meta);

        dao.setSession(session, 3600);
        assertThat(stored.get()).startsWith("lume-session:");
        assertThat(stored.get()).doesNotContain("rO0AB");
        SaSession restored = dao.getSession("Authorization:login:session:1");

        assertThat(restored).isNotNull();
        assertThat(restored.get(SecurityContext.SESSION_USER_KEY)).isEqualTo(principal);
        assertThat(restored.get(SecurityContext.TOKEN_META_KEY)).isEqualTo(meta);
        assertThat(restored.getTerminalList()).hasSize(1);
        assertThat(restored.getTerminalList().getFirst().getTokenValue()).isEqualTo("tok-abc");
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchDataDeduplicatesKeysReturnedByRedisScan() {
        RedisConnection connection = mock(RedisConnection.class);
        RedisKeyCommands keyCommands = mock(RedisKeyCommands.class);
        Cursor<byte[]> cursor = mock(Cursor.class);
        when(connection.keyCommands()).thenReturn(keyCommands);
        when(keyCommands.scan(any(ScanOptions.class))).thenReturn(cursor);
        when(cursor.hasNext()).thenReturn(true, true, true, false);
        when(cursor.next()).thenReturn(
            "Authorization:login:token:t1".getBytes(StandardCharsets.UTF_8),
            "Authorization:login:token:t1".getBytes(StandardCharsets.UTF_8),
            "Authorization:login:token:t2".getBytes(StandardCharsets.UTF_8)
        );
        when(redisTemplate.execute(any(RedisCallback.class))).thenAnswer(inv -> {
            RedisCallback<List<String>> cb = inv.getArgument(0);
            return cb.doInRedis(connection);
        });

        RedisSaTokenDao dao = new RedisSaTokenDao(redisTemplate);
        List<String> keys = dao.searchData("Authorization:login:token:", "", 0, -1, true);

        assertThat(keys).containsExactly("Authorization:login:token:t1", "Authorization:login:token:t2");
    }

    @Test
    void updateTimeoutHandlesNeverExpireDeleteAndPositiveTtl() {
        when(redisTemplate.getExpire("k1", TimeUnit.SECONDS)).thenReturn(120L);

        RedisSaTokenDao dao = new RedisSaTokenDao(redisTemplate);
        dao.updateTimeout("k1", SaTokenDao.NEVER_EXPIRE);
        dao.updateTimeout("k2", 0);
        dao.updateTimeout("k3", 600);

        verify(redisTemplate).persist("k1");
        verify(redisTemplate).delete("k2");
        verify(redisTemplate).expire("k3", Duration.ofSeconds(600));
        assertThat(RedisSaTokenDao.escapeGlob("a*b?c[d]\\e")).isEqualTo("a\\*b\\?c\\[d\\]\\\\e");
    }
}
