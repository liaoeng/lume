package io.lume.framework.realtime;

import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Node-local registry holding active {@link SseEmitter} connections for this JVM instance.
 * Uses per-emitter {@link ReentrantLock} (virtual-thread friendly) to serialize concurrent sends,
 * binds emitters to token session IDs for targeted revocation, enforces per-user and global caps,
 * and completes all streams immediately on context shutdown so graceful HTTP shutdown never stalls.
 */
@Slf4j
@Component
public class SseLocalRegistry {

    private static final long DEFAULT_TIMEOUT_MS = 30 * 60 * 1000L;
    static final int MAX_CONNECTIONS_PER_USER = 5;
    static final int MAX_TOTAL_CONNECTIONS = 10_000;

    private final Map<Long, CopyOnWriteArrayList<ManagedEmitter>> connections = new ConcurrentHashMap<>();
    private final AtomicInteger totalConnections = new AtomicInteger(0);
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);

    private static final class ManagedEmitter {
        final SseEmitter emitter;
        final String sessionId;
        final ReentrantLock writeLock = new ReentrantLock();
        volatile boolean closed = false;

        ManagedEmitter(SseEmitter emitter, String sessionId) {
            this.emitter = emitter;
            this.sessionId = sessionId;
        }
    }

    public SseEmitter connect(Long userId) {
        return connect(userId, null);
    }

    public SseEmitter connect(Long userId, String sessionId) {
        if (shuttingDown.get()) {
            throw new BizException(CommonErrorCode.TOO_MANY_REQUESTS, "服务正在重启，请稍后重连");
        }
        if (totalConnections.get() >= MAX_TOTAL_CONNECTIONS) {
            throw new BizException(CommonErrorCode.TOO_MANY_REQUESTS, "当前实时连接数已达上限，请稍后再试");
        }

        SseEmitter emitter = new SseEmitter(DEFAULT_TIMEOUT_MS);
        ManagedEmitter managed = new ManagedEmitter(emitter, sessionId);

        Runnable cleanup = () -> removeEmitter(userId, managed);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        // Send initial handshake before registering so concurrent heartbeats/broadcasts cannot interleave
        if (!sendUnderLock(userId, managed, "connected", Map.of("status", "ok"))) {
            return emitter;
        }

        if (shuttingDown.get()) {
            completeQuietly(managed);
            return emitter;
        }

        List<ManagedEmitter> evicted = new ArrayList<>();
        connections.compute(userId, (ignored, existing) -> {
            CopyOnWriteArrayList<ManagedEmitter> list = existing != null ? existing : new CopyOnWriteArrayList<>();
            while (list.size() >= MAX_CONNECTIONS_PER_USER) {
                ManagedEmitter oldest = list.remove(0);
                totalConnections.decrementAndGet();
                evicted.add(oldest);
            }
            list.add(managed);
            totalConnections.incrementAndGet();
            return list;
        });

        for (ManagedEmitter stale : evicted) {
            completeQuietly(stale);
        }
        return emitter;
    }

    public void deliverToUser(Long userId, String eventName, Object payload) {
        if (userId == null || shuttingDown.get()) {
            return;
        }
        List<ManagedEmitter> emitters = connections.get(userId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }
        for (ManagedEmitter managed : emitters) {
            sendSafely(userId, managed, eventName, payload);
        }
    }

    public void deliverBroadcast(String eventName, Object payload) {
        if (shuttingDown.get()) {
            return;
        }
        connections.forEach((userId, emitters) -> {
            for (ManagedEmitter managed : emitters) {
                sendSafely(userId, managed, eventName, payload);
            }
        });
    }

    public void disconnectUser(Long userId) {
        if (userId == null) {
            return;
        }
        CopyOnWriteArrayList<ManagedEmitter> removed = connections.remove(userId);
        if (removed == null || removed.isEmpty()) {
            return;
        }
        totalConnections.addAndGet(-removed.size());
        for (ManagedEmitter managed : removed) {
            completeQuietly(managed);
        }
    }

    public void disconnectSession(Long userId, String sessionId) {
        if (userId == null || sessionId == null || sessionId.isBlank()) {
            return;
        }
        List<ManagedEmitter> toClose = new ArrayList<>();
        connections.computeIfPresent(userId, (ignored, list) -> {
            for (ManagedEmitter managed : list) {
                if (Objects.equals(sessionId, managed.sessionId)) {
                    toClose.add(managed);
                }
            }
            if (!toClose.isEmpty()) {
                list.removeAll(toClose);
                totalConnections.addAndGet(-toClose.size());
            }
            return list.isEmpty() ? null : list;
        });
        for (ManagedEmitter managed : toClose) {
            completeQuietly(managed);
        }
    }

    @EventListener(ContextClosedEvent.class)
    public void onContextClosed() {
        shutdown();
    }

    public void shutdown() {
        if (!shuttingDown.compareAndSet(false, true)) {
            return;
        }
        List<ManagedEmitter> all = new ArrayList<>();
        for (Long userId : List.copyOf(connections.keySet())) {
            CopyOnWriteArrayList<ManagedEmitter> removed = connections.remove(userId);
            if (removed != null) {
                all.addAll(removed);
            }
        }
        totalConnections.set(0);
        for (ManagedEmitter managed : all) {
            completeQuietly(managed);
        }
    }

    public int activeConnectionCount() {
        return Math.max(0, totalConnections.get());
    }

    public boolean isEmpty() {
        return connections.isEmpty();
    }

    private void sendSafely(Long userId, ManagedEmitter managed, String eventName, Object payload) {
        if (!sendUnderLock(userId, managed, eventName, payload)) {
            removeEmitter(userId, managed);
        }
    }

    private boolean sendUnderLock(Long userId, ManagedEmitter managed, String eventName, Object payload) {
        managed.writeLock.lock();
        try {
            if (managed.closed) {
                return false;
            }
            managed.emitter.send(SseEmitter.event().name(eventName).data(payload));
            return true;
        } catch (IOException | IllegalStateException ex) {
            log.debug("Closing stale SSE connection for user {}: {}", userId, ex.getMessage());
            managed.closed = true;
            try {
                managed.emitter.complete();
            } catch (Exception ignored) {
            }
            return false;
        } finally {
            managed.writeLock.unlock();
        }
    }

    private void completeQuietly(ManagedEmitter managed) {
        managed.writeLock.lock();
        try {
            if (managed.closed) {
                return;
            }
            managed.closed = true;
            managed.emitter.complete();
        } catch (Exception ignored) {
        } finally {
            managed.writeLock.unlock();
        }
    }

    private void removeEmitter(Long userId, ManagedEmitter managed) {
        managed.closed = true;
        connections.computeIfPresent(userId, (ignored, list) -> {
            if (list.remove(managed)) {
                totalConnections.decrementAndGet();
            }
            return list.isEmpty() ? null : list;
        });
    }
}
