package io.lume.iam.api;

/**
 * Lightweight user projection safe for cross-module sharing.
 */
public record UserSummary(
    Long id,
    String username,
    String nickname,
    String avatar,
    Long deptId
) {
}
