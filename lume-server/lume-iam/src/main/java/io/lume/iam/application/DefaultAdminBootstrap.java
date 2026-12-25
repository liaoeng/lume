package io.lume.iam.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.security.PasswordHasher;
import io.lume.framework.security.SecurityProperties;
import io.lume.iam.domain.enums.ResourceStatus;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserRoleMapper;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import io.lume.iam.infrastructure.persistence.po.UserRolePO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotently creates the initial SUPER_ADMIN account on a fresh database
 * without hardcoding brittle BCrypt strings in SQL files.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DefaultAdminBootstrap implements ApplicationRunner {

    public static final long SUPER_ADMIN_USER_ID = 1L;
    public static final long SUPER_ADMIN_ROLE_ID = 1L;
    private static final String DEFAULT_DEV_PASSWORD = "Lume@2026";

    private final UserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final PasswordHasher passwordHasher;
    private final SecurityProperties securityProperties;
    private final Environment environment;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(ApplicationArguments args) {
        try {
            Long count = userMapper.selectCount(new LambdaQueryWrapper<UserPO>().eq(UserPO::getUsername, "admin"));
            if (count == null || count == 0) {
                String initPassword = securityProperties.getInitAdminPassword();
                if (!environment.matchesProfiles("dev", "test")
                    && (initPassword == null || initPassword.isBlank() || DEFAULT_DEV_PASSWORD.equals(initPassword))) {
                    throw new IllegalStateException(
                        "Production deployment must configure a custom LUME_INIT_ADMIN_PASSWORD (cannot use default dev password)"
                    );
                }
                UserPO admin = new UserPO();
                admin.setId(SUPER_ADMIN_USER_ID);
                admin.setDeptId(1L);
                admin.setUsername("admin");
                admin.setNickname("超级管理员");
                admin.setEmail("admin@lume.local");
                admin.setPasswordHash(passwordHasher.hash(initPassword));
                admin.setStatus(ResourceStatus.ACTIVE.name());
                userMapper.insert(admin);
                log.info("Initialized default admin account 'admin' (id={})", SUPER_ADMIN_USER_ID);
            }
            Long bindingCount = userRoleMapper.selectCount(new LambdaQueryWrapper<UserRolePO>()
                .eq(UserRolePO::getUserId, SUPER_ADMIN_USER_ID)
                .eq(UserRolePO::getRoleId, SUPER_ADMIN_ROLE_ID));
            if (bindingCount == null || bindingCount == 0) {
                userRoleMapper.insert(new UserRolePO(SUPER_ADMIN_USER_ID, SUPER_ADMIN_ROLE_ID));
            }
        } catch (DuplicateKeyException ex) {
            log.info("Default admin account already initialized by another instance");
        }
    }
}
