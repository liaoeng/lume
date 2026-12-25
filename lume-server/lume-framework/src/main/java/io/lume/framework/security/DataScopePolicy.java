package io.lume.framework.security;

import java.util.Set;

/**
 * Resolved data-visibility boundary for the current authenticated user.
 */
public record DataScopePolicy(
    ScopeType type,
    Set<Long> allowedDeptIds,
    Long selfUserId
) {

    public enum ScopeType {
        ALL,
        DEPT_SET,
        SELF
    }

    public static DataScopePolicy all() {
        return new DataScopePolicy(ScopeType.ALL, Set.of(), null);
    }

    public static DataScopePolicy depts(Set<Long> deptIds, Long selfUserId) {
        return new DataScopePolicy(ScopeType.DEPT_SET, Set.copyOf(deptIds), selfUserId);
    }

    public static DataScopePolicy self(Long userId) {
        return new DataScopePolicy(ScopeType.SELF, Set.of(), userId);
    }

    public static DataScopePolicy denyAll() {
        return new DataScopePolicy(ScopeType.SELF, Set.of(), null);
    }

    public boolean isUnrestricted() {
        return type == ScopeType.ALL;
    }

    public boolean allowsDept(Long deptId) {
        return switch (type) {
            case ALL -> true;
            case DEPT_SET -> deptId != null && allowedDeptIds.contains(deptId);
            case SELF -> false;
        };
    }

    public boolean allowsUser(Long userId, Long deptId) {
        return switch (type) {
            case ALL -> true;
            case DEPT_SET -> (deptId != null && allowedDeptIds.contains(deptId))
                || (selfUserId != null && selfUserId.equals(userId));
            case SELF -> selfUserId != null && selfUserId.equals(userId);
        };
    }
}
