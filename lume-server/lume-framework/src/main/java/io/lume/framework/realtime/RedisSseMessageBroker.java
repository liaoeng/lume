package io.lume.framework.realtime;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

/**
 * Multi-node {@link SseMessageBroker} backed by Redis Pub/Sub so SSE events reach users
 * regardless of which backend instance holds their HTTP connection.
 * Activated via {@code lume.realtime.sse-broker=redis}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lume.realtime", name = "sse-broker", havingValue = "redis")
public class RedisSseMessageBroker implements SseMessageBroker, MessageListener {

    private static final String CONTROL_DISCONNECT_EVENT = "__lume_disconnect__";
    private static final String CONTROL_DISCONNECT_SESSION_EVENT = "__lume_disconnect_session__";

    private final StringRedisTemplate redisTemplate;
    private final SseLocalRegistry localRegistry;
    private final RealtimeProperties properties;
    private final JsonMapper jsonMapper;

    public record SseEnvelope(
        Long userId,
        String eventName,
        Object payload
    ) {
    }

    @Override
    public void publishToUser(Long userId, String eventName, Object payload) {
        if (userId == null) {
            return;
        }
        publishEnvelope(new SseEnvelope(userId, eventName, payload));
    }

    @Override
    public void publishBroadcast(String eventName, Object payload) {
        publishEnvelope(new SseEnvelope(null, eventName, payload));
    }

    @Override
    public void publishDisconnect(Long userId) {
        if (userId != null) {
            publishEnvelope(new SseEnvelope(userId, CONTROL_DISCONNECT_EVENT, null));
        }
    }

    @Override
    public void publishDisconnectSession(Long userId, String sessionId) {
        if (userId != null && sessionId != null && !sessionId.isBlank()) {
            publishEnvelope(new SseEnvelope(userId, CONTROL_DISCONNECT_SESSION_EVENT, sessionId));
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String raw = new String(message.getBody(), StandardCharsets.UTF_8);
        dispatchRawMessage(raw);
    }

    void dispatchRawMessage(String rawJson) {
        try {
            SseEnvelope envelope = jsonMapper.readValue(rawJson, SseEnvelope.class);
            if (envelope == null || envelope.eventName() == null) {
                return;
            }
            dispatchEnvelope(envelope);
        } catch (Exception ex) {
            log.warn("Failed to dispatch Redis SSE message: {}", ex.getMessage());
        }
    }

    private void dispatchEnvelope(SseEnvelope envelope) {
        if (CONTROL_DISCONNECT_EVENT.equals(envelope.eventName())) {
            localRegistry.disconnectUser(envelope.userId());
        } else if (CONTROL_DISCONNECT_SESSION_EVENT.equals(envelope.eventName())) {
            String sessionId = envelope.payload() == null ? null : String.valueOf(envelope.payload());
            localRegistry.disconnectSession(envelope.userId(), sessionId);
        } else if (envelope.userId() != null) {
            localRegistry.deliverToUser(envelope.userId(), envelope.eventName(), envelope.payload());
        } else {
            localRegistry.deliverBroadcast(envelope.eventName(), envelope.payload());
        }
    }

    private void publishEnvelope(SseEnvelope envelope) {
        try {
            String json = jsonMapper.writeValueAsString(envelope);
            redisTemplate.convertAndSend(properties.getRedisChannel(), json);
        } catch (Exception ex) {
            log.warn("Redis SSE publish failed, falling back to local delivery: {}", ex.getMessage());
            dispatchEnvelope(envelope);
        }
    }

    /**
     * Subscribes {@link RedisSseMessageBroker} to the configured Redis Pub/Sub channel
     * using a concurrency-bounded virtual-thread executor (preventing unbounded OS thread creation).
     */
    @Configuration
    @ConditionalOnProperty(prefix = "lume.realtime", name = "sse-broker", havingValue = "redis")
    static class RedisSseListenerConfiguration {

        @Bean
        public RedisMessageListenerContainer lumeSseRedisListenerContainer(
            RedisConnectionFactory connectionFactory,
            RedisSseMessageBroker broker,
            RealtimeProperties properties
        ) {
            SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("lume-sse-redis-");
            executor.setVirtualThreads(true);
            executor.setConcurrencyLimit(64);

            RedisMessageListenerContainer container = new RedisMessageListenerContainer();
            container.setConnectionFactory(connectionFactory);
            container.setTaskExecutor(executor);
            container.setSubscriptionExecutor(executor);
            container.addMessageListener(broker, new ChannelTopic(properties.getRedisChannel()));
            return container;
        }
    }
}
