package io.lume.framework.realtime;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Single-node in-memory {@link SseMessageBroker} delivering directly to {@link SseLocalRegistry}.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lume.realtime", name = "sse-broker", havingValue = "local", matchIfMissing = true)
public class LocalSseMessageBroker implements SseMessageBroker {

    private final SseLocalRegistry localRegistry;

    @Override
    public void publishToUser(Long userId, String eventName, Object payload) {
        if (userId == null) {
            return;
        }
        localRegistry.deliverToUser(userId, eventName, payload);
    }

    @Override
    public void publishBroadcast(String eventName, Object payload) {
        localRegistry.deliverBroadcast(eventName, payload);
    }

    @Override
    public void publishDisconnect(Long userId) {
        localRegistry.disconnectUser(userId);
    }

    @Override
    public void publishDisconnectSession(Long userId, String sessionId) {
        localRegistry.disconnectSession(userId, sessionId);
    }
}
