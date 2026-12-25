package io.lume.framework.core;

import java.util.Optional;

/**
 * Dependency-inversion port allowing modules (e.g. {@code lume-iam}) to read runtime platform settings
 * without introducing direct module coupling to {@code lume-platform}.
 */
public interface RuntimeConfigProvider {

    Optional<String> findValue(String key);

    default String getString(String key, String defaultValue) {
        return findValue(key).filter(v -> !v.isBlank()).orElse(defaultValue);
    }

    default boolean getBoolean(String key, boolean defaultValue) {
        return findValue(key)
            .map(String::trim)
            .filter(v -> !v.isEmpty())
            .map(v -> "true".equalsIgnoreCase(v) || "1".equals(v))
            .orElse(defaultValue);
    }
}
