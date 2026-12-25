package io.lume.framework.security;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Bridges {@link LoginUser} roles and permissions into Sa-Token annotations ({@code @SaCheckPermission}, {@code @SaCheckRole}).
 */
@Component
public class LumeStpInterface implements StpInterface {

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return resolveLoginUser(loginId)
            .map(user -> {
                if (user.isSuperAdmin()) {
                    return List.of("*");
                }
                return user.permissions() == null ? List.<String>of() : new ArrayList<>(user.permissions());
            })
            .orElseGet(List::of);
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return resolveLoginUser(loginId)
            .map(user -> user.roles() == null ? List.<String>of() : new ArrayList<>(user.roles()))
            .orElseGet(List::of);
    }

    private static Optional<LoginUser> resolveLoginUser(Object loginId) {
        if (loginId == null) {
            return Optional.empty();
        }
        SaSession session = StpUtil.getSessionByLoginId(loginId, false);
        if (session != null && session.get(SecurityContext.SESSION_USER_KEY) instanceof LoginUser user) {
            return Optional.of(user);
        }
        return Optional.empty();
    }
}
