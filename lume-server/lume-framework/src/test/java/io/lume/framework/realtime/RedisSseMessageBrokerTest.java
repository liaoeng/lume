package io.lume.framework.realtime;

import io.lume.framework.web.JacksonConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RedisSseMessageBrokerTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private SseLocalRegistry localRegistry;

    private RedisSseMessageBroker broker;

    @BeforeEach
    void setUp() {
        RealtimeProperties props = new RealtimeProperties();
        props.setSseBroker("redis");
        props.setRedisChannel("lume:sse:events");
        JsonMapper mapper = JsonMapper.builder()
            .addModule(new JacksonConfiguration().lumeJacksonModule())
            .build();
        broker = new RedisSseMessageBroker(redisTemplate, localRegistry, props, mapper);
    }

    @Test
    void publishesToRedisChannelAndDispatchesSnowflakeUserIdToLocalRegistry() {
        long snowflakeUserId = 1901234567890123456L;
        broker.publishToUser(snowflakeUserId, "message", Map.of("id", 1901234567890123999L, "title", "新公告"));

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(redisTemplate).convertAndSend(eq("lume:sse:events"), jsonCaptor.capture());

        // Simulate receiving the published message on another backend node
        broker.dispatchRawMessage(jsonCaptor.getValue());
        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(localRegistry).deliverToUser(eq(snowflakeUserId), eq("message"), payloadCaptor.capture());

        assertThat(jsonCaptor.getValue()).contains("\"1901234567890123456\"");
        assertThat(jsonCaptor.getValue()).contains("\"1901234567890123999\"");
        assertThat(payloadCaptor.getValue()).isInstanceOf(Map.class);
        assertThat(((Map<?, ?>) payloadCaptor.getValue()).get("id")).isEqualTo("1901234567890123999");
    }

    @Test
    void fallsBackToLocalDeliveryWhenRedisPublishFails() {
        doThrow(new RuntimeException("redis unavailable"))
            .when(redisTemplate).convertAndSend(any(String.class), any(String.class));

        Map<String, String> payload = Map.of("title", "降级推送");
        broker.publishBroadcast("notice", payload);

        verify(localRegistry).deliverBroadcast("notice", payload);
    }

    @Test
    void ignoresNullUserIdOnPublishToUserInsteadOfBroadcasting() {
        broker.publishToUser(null, "message", Map.of("secret", "private"));

        org.mockito.Mockito.verifyNoInteractions(redisTemplate);
        org.mockito.Mockito.verifyNoInteractions(localRegistry);
    }

    @Test
    void routesSessionDisconnectThroughRedisToLocalRegistry() {
        broker.publishDisconnectSession(42L, "sid-abc");

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(redisTemplate).convertAndSend(eq("lume:sse:events"), jsonCaptor.capture());

        broker.dispatchRawMessage(jsonCaptor.getValue());
        verify(localRegistry).disconnectSession(42L, "sid-abc");
    }
}
