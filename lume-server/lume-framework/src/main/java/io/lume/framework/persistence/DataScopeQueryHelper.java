package io.lume.framework.persistence;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import io.lume.framework.security.DataScopePolicy;

/**
 * Reusable MyBatis-Plus query helper that enforces {@link DataScopePolicy} boundaries on domain queries.
 */
public final class DataScopeQueryHelper {

    private DataScopeQueryHelper() {
    }

    public static <T> void apply(
        LambdaQueryWrapper<T> wrapper,
        DataScopePolicy policy,
        SFunction<T, Long> deptIdColumn,
        SFunction<T, Long> userIdColumn
    ) {
        if (policy == null) {
            wrapper.apply("1 = 0");
            return;
        }
        if (policy.isUnrestricted()) {
            return;
        }
        if (policy.type() == DataScopePolicy.ScopeType.DEPT_SET) {
            if (policy.allowedDeptIds().isEmpty()) {
                if (policy.selfUserId() != null && userIdColumn != null) {
                    wrapper.eq(userIdColumn, policy.selfUserId());
                } else {
                    wrapper.apply("1 = 0");
                }
            } else if (policy.selfUserId() != null && userIdColumn != null) {
                wrapper.and(w -> w.in(deptIdColumn, policy.allowedDeptIds()).or().eq(userIdColumn, policy.selfUserId()));
            } else {
                wrapper.in(deptIdColumn, policy.allowedDeptIds());
            }
            return;
        }
        if (policy.type() == DataScopePolicy.ScopeType.SELF) {
            if (policy.selfUserId() != null && userIdColumn != null) {
                wrapper.eq(userIdColumn, policy.selfUserId());
            } else {
                wrapper.apply("1 = 0");
            }
        }
    }
}
