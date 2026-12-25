package io.lume.iam.application;

import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.security.SecurityProperties;
import io.lume.iam.api.IamErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CaptchaApplicationServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Test
    void bypassesVerificationWhenDisabled() {
        SecurityProperties props = new SecurityProperties();
        props.setCaptchaEnabled(false);
        CaptchaApplicationService service = new CaptchaApplicationService(props, redisTemplate);

        assertThat(service.generate().enabled()).isFalse();
        assertThatCode(() -> service.verifyIfEnabled(null, null)).doesNotThrowAnyException();
    }

    @Test
    void generatesRasterPngWithoutPlaintextAndEnforcesOneTimeVerification() {
        SecurityProperties props = new SecurityProperties();
        props.setCaptchaEnabled(true);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), anyString()))
            .thenThrow(new RuntimeException("redis offline"));
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.getAndDelete(anyString())).thenThrow(new RuntimeException("redis offline"));

        CaptchaApplicationService service = new CaptchaApplicationService(props, redisTemplate);
        var captcha = service.generate("198.51.100.1");

        assertThat(captcha.enabled()).isTrue();
        assertThat(captcha.captchaKey()).isNotBlank();
        assertThat(captcha.imageDataUri()).startsWith("data:image/png;base64,");

        byte[] png = Base64.getDecoder().decode(
            captcha.imageDataUri().substring("data:image/png;base64,".length())
        );
        // Valid PNG magic header
        assertThat(png.length).isGreaterThan(100);
        assertThat(png[0]).isEqualTo((byte) 0x89);
        assertThat(png[1]).isEqualTo((byte) 'P');
        assertThat(png[2]).isEqualTo((byte) 'N');
        assertThat(png[3]).isEqualTo((byte) 'G');
        // No SVG <text> or plaintext math expression embedded
        String asText = new String(png, StandardCharsets.ISO_8859_1);
        assertThat(asText).doesNotContain("<text");
        assertThat(Pattern.compile("\\d+ \\+ \\d+ = \\?").matcher(asText).find()).isFalse();

        // Wrong answer fails and consumes the one-time token
        assertThatThrownBy(() -> service.verifyIfEnabled(captcha.captchaKey(), "999"))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(IamErrorCode.INVALID_CAPTCHA);
    }

    @Test
    void enforcesPerIpRateLimitAndRedisAnswerLifecycle() {
        SecurityProperties props = new SecurityProperties();
        props.setCaptchaEnabled(true);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), anyString())).thenReturn(1L);

        CaptchaApplicationService service = new CaptchaApplicationService(props, redisTemplate);
        ArgumentCaptor<String> answerCaptor = ArgumentCaptor.forClass(String.class);
        var captcha = service.generate("203.0.113.10");

        org.mockito.Mockito.verify(valueOps).set(
            org.mockito.ArgumentMatchers.eq("lume:auth:captcha:" + captcha.captchaKey()),
            answerCaptor.capture(),
            any(java.time.Duration.class)
        );
        when(valueOps.getAndDelete("lume:auth:captcha:" + captcha.captchaKey()))
            .thenReturn(answerCaptor.getValue())
            .thenReturn(null);

        assertThatCode(() -> service.verifyIfEnabled(captcha.captchaKey(), answerCaptor.getValue())).doesNotThrowAnyException();
        assertThatThrownBy(() -> service.verifyIfEnabled(captcha.captchaKey(), answerCaptor.getValue()))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(IamErrorCode.INVALID_CAPTCHA);

        // Exceeding per-IP rate limit throws 429
        when(redisTemplate.execute(any(RedisScript.class), eqList("lume:auth:captcha:rl:203.0.113.11"), anyString()))
            .thenReturn(31L);
        assertThatThrownBy(() -> service.generate("203.0.113.11"))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.TOO_MANY_REQUESTS);
    }

    private static List<String> eqList(String key) {
        return org.mockito.ArgumentMatchers.eq(List.of(key));
    }
}
