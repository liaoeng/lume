package io.lume.framework.realtime;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

/**
 * Unified Server-Sent Events facade delegating local connection lifecycle to {@link SseLocalRegistry}
 * and cross-node event routing to {@link SseMessageBroker} ({@code local} or {@code redis}).
 */
@Component
@RequiredArgsConstructor
public class SseHub {

    private final SseLocalRegistry localRegistry;
    private final SseMessageBroker messageBroker;

    public SseEmitter connect(Long userId) {
        return localRegistry.connect(userId);
    }

    public SseEmitter connect(Long userId, String sessionId) {
        return localRegistry.connect(userId, sessionId);
    }

    public void sendToUser(Long userId, String eventName, Object payload) {
        messageBroker.publishToUser(userId, eventName, payload);
    }

    public void broadcast(String eventName, Object payload) {
        messageBroker.publishBroadcast(eventName, payload);
    }

    public void disconnectUser(Long userId) {
        if (userId != null) {
            messageBroker.publishDisconnect(userId);
        }
    }

    public void disconnectSession(Long userId, String sessionId) {
        if (userId != null && sessionId != null && !sessionId.isBlank()) {
            messageBroker.publishDisconnectSession(userId, sessionId);
        }
    }

    public int activeConnectionCount() {
        return localRegistry.activeConnectionCount();
    }

    @Scheduled(fixedDelay = 30_000)
    public void sendHeartbeat() {
        if (localRegistry.isEmpty()) {
            return;
        }
        // Heartbeats stay strictly node-local so they never generate Redis Pub/Sub traffic
        localRegistry.deliverBroadcast("ping", Map.of("ts", System.currentTimeMillis()));
    }
}
