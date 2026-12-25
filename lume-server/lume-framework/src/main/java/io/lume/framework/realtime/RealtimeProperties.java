package io.lume.framework.realtime;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Real-time SSE delivery configuration supporting {@code local} (single-node) and {@code redis} (multi-node Pub/Sub).
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "lume.realtime")
public class RealtimeProperties {

    /**
     * SSE broker mode: {@code local} (default) or {@code redis} (multi-instance cluster broadcast).
     */
    private String sseBroker = "local";

    /**
     * Redis Pub/Sub channel used when {@code sseBroker=redis}.
     */
    private String redisChannel = "lume:sse:events";
}
