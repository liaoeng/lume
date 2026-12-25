package io.lume.framework.security;

import io.lume.framework.core.PageQuery;
import io.lume.framework.web.HttpRequestUtils;
import io.lume.framework.web.JacksonConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigInteger;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FrameworkCoreTests {

    @Test
    void passwordHasherMatchesHashedValue() {
        PasswordHasher hasher = new PasswordHasher();
        String hashed = hasher.hash("Lume@2026");

        assertThat(hashed).isNotEqualTo("Lume@2026");
        assertThat(hasher.matches("Lume@2026", hashed)).isTrue();
        assertThat(hasher.matches("WrongPassword", hashed)).isFalse();
    }

    @Test
    void pageQueryClampsBoundsSafely() {
        PageQuery invalid = new PageQuery(-2, 500);
        assertThat(invalid.resolvedPage()).isEqualTo(1);
        assertThat(invalid.resolvedPageSize()).isEqualTo(PageQuery.MAX_PAGE_SIZE);

        PageQuery empty = new PageQuery(null, null);
        assertThat(empty.resolvedPage()).isEqualTo(PageQuery.DEFAULT_PAGE);
        assertThat(empty.resolvedPageSize()).isEqualTo(PageQuery.DEFAULT_PAGE_SIZE);
    }

    @Test
    void securityContextReturnsEmptyOutsideWebRequest() {
        assertThat(SecurityContext.currentUserOptional()).isEmpty();
        assertThat(SecurityContext.currentUserId()).isNull();
    }

    @Test
    void jacksonSerializesOversizedBigIntegerAsStringAndHandlesCorruptedRedisBase64() {
        JsonMapper mapper = JsonMapper.builder()
            .addModule(new JacksonConfiguration().lumeJacksonModule())
            .build();
        BigInteger huge = BigInteger.ONE.shiftLeft(64);
        String json = mapper.writeValueAsString(Map.of("huge", huge, "safe", BigInteger.valueOf(42)));

        assertThat(json).contains("\"18446744073709551616\"");
        assertThat(json).contains("\"safe\":42");
        assertThat(RedisSaTokenDao.deserializeObject("!!!not-valid-base64!!!")).isNull();
    }

    @Test
    void extractClientIpIgnoresSpoofedForwardedHeaderFromUntrustedPeer() {
        MockHttpServletRequest directPublic = new MockHttpServletRequest();
        directPublic.setRemoteAddr("203.0.113.50");
        directPublic.addHeader("X-Forwarded-For", "127.0.0.1");
        assertThat(HttpRequestUtils.extractClientIp(directPublic)).isEqualTo("203.0.113.50");

        MockHttpServletRequest behindProxyWithSpoofedLeft = new MockHttpServletRequest();
        behindProxyWithSpoofedLeft.setRemoteAddr("172.18.0.2");
        behindProxyWithSpoofedLeft.addHeader("X-Forwarded-For", "1.2.3.4, 198.51.100.7");
        assertThat(HttpRequestUtils.extractClientIp(behindProxyWithSpoofedLeft)).isEqualTo("198.51.100.7");

        // Non-IP hex hostnames must be rejected without DNS lookups; CGNAT (100.64.0.0/10) is treated as untrusted client IP
        MockHttpServletRequest hexHostnameAttempt = new MockHttpServletRequest();
        hexHostnameAttempt.setRemoteAddr("127.0.0.1");
        hexHostnameAttempt.addHeader("X-Forwarded-For", "deadbeef, a1.b2.c3, 100.64.1.2");
        assertThat(HttpRequestUtils.extractClientIp(hexHostnameAttempt)).isEqualTo("100.64.1.2");

        // Multi-header X-Forwarded-For must inspect the last proxy-appended header, not only the first
        MockHttpServletRequest multiHeader = new MockHttpServletRequest();
        multiHeader.setRemoteAddr("172.18.0.2");
        multiHeader.addHeader("X-Forwarded-For", "1.2.3.4");
        multiHeader.addHeader("X-Forwarded-For", "198.51.100.99");
        assertThat(HttpRequestUtils.extractClientIp(multiHeader)).isEqualTo("198.51.100.99");

        // Intranet/VPN client IP (10.x) must not be skipped as a trusted proxy by default
        MockHttpServletRequest lanSpoofAttempt = new MockHttpServletRequest();
        lanSpoofAttempt.setRemoteAddr("172.18.0.2");
        lanSpoofAttempt.addHeader("X-Forwarded-For", "203.0.113.99, 10.0.5.12");
        assertThat(HttpRequestUtils.extractClientIp(lanSpoofAttempt)).isEqualTo("10.0.5.12");
    }
}
