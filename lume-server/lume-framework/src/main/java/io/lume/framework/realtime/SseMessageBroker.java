package io.lume.framework.realtime;

/**
 * Pluggable transport broker for routing SSE events either within a single JVM or across cluster nodes.
 */
public interface SseMessageBroker {

    void publishToUser(Long userId, String eventName, Object payload);

    void publishBroadcast(String eventName, Object payload);

    default void publishDisconnect(Long userId) {
    }

    default void publishDisconnectSession(Long userId, String sessionId) {
    }
}
