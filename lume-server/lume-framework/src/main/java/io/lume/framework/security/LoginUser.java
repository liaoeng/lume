package io.lume.framework.security;

import java.io.Serial;
import java.io.Serializable;
import java.util.Set;

/**
 * Authenticated principal stored in the Sa-Token session.
 */
public record LoginUser(
    Long userId,
    String username,
    String nickname,
    Long deptId,
    Set<String> roles,
    Set<String> permissions,
    String dataScope
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public static final String SUPER_ADMIN_ROLE = "SUPER_ADMIN";
    public static final String ALL_PERMISSION = "*:*:*";

    public boolean isSuperAdmin() {
        return roles != null && roles.contains(SUPER_ADMIN_ROLE);
    }
}
