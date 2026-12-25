package io.lume.framework.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Security & authentication settings for Lume.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "lume.security")
public class SecurityProperties {

    /**
     * Session persistence backend: {@code memory} (default for local dev) or {@code redis} (recommended for production/cluster).
     */
    private String sessionStore = "memory";

    /**
     * Initial password for the bootstrapped {@code admin} super-admin account on a fresh database.
     */
    private String initAdminPassword = "Lume@2026";

    /**
     * Whether login captcha verification is enabled (disabled in dev by default).
     */
    private boolean captchaEnabled = false;

    /**
     * Maximum consecutive failed login attempts before temporary lockout.
     */
    private int maxLoginRetries = 5;

    /**
     * Lockout duration in minutes after exceeding maxLoginRetries.
     */
    private int lockMinutes = 10;

    /**
     * Trusted reverse proxy CIDRs allowed to supply {@code X-Forwarded-For} / {@code X-Real-IP}.
     * Defaults to loopback and Docker bridge ranges so corporate LAN/VPN client IPs are not treated as proxies.
     */
    private List<String> trustedProxies = new ArrayList<>(List.of(
        "127.0.0.0/8",
        "::1/128",
        "172.16.0.0/12"
    ));

    /**
     * Public HTTP paths exempted from Sa-Token login checks.
     */
    private List<String> publicPaths = new ArrayList<>(List.of(
        "/api/v1/auth/login",
        "/api/v1/auth/register",
        "/api/v1/auth/config",
        "/api/v1/auth/captcha",
        "/api/v1/platform/files/raw/**",
        "/docs",
        "/v3/api-docs/**",
        "/actuator/health",
        "/actuator/info"
    ));
}
