package io.lume.framework.realtime;

import io.lume.framework.core.BizException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SseLocalRegistryTest {

    @Test
    void enforcesPerUserConnectionCapAndDisconnectsUser() {
        SseLocalRegistry registry = new SseLocalRegistry();
        for (int i = 0; i < SseLocalRegistry.MAX_CONNECTIONS_PER_USER + 3; i++) {
            registry.connect(42L, "sid-" + i);
        }
        assertThat(registry.activeConnectionCount()).isEqualTo(SseLocalRegistry.MAX_CONNECTIONS_PER_USER);

        registry.disconnectUser(42L);
        assertThat(registry.activeConnectionCount()).isEqualTo(0);
        assertThat(registry.isEmpty()).isTrue();
    }

    @Test
    void disconnectsSingleSessionWithoutAffectingOtherActiveDevices() {
        SseLocalRegistry registry = new SseLocalRegistry();
        registry.connect(42L, "sid-device-1");
        registry.connect(42L, "sid-device-2");
        assertThat(registry.activeConnectionCount()).isEqualTo(2);

        registry.disconnectSession(42L, "sid-device-1");
        assertThat(registry.activeConnectionCount()).isEqualTo(1);
        assertThat(registry.isEmpty()).isFalse();

        registry.shutdown();
        assertThat(registry.activeConnectionCount()).isEqualTo(0);
        assertThatThrownBy(() -> registry.connect(42L, "sid-after-shutdown"))
            .isInstanceOf(BizException.class);
    }
}
