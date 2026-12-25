package io.lume.iam.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.core.CsvUtils;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.framework.security.DataScopePolicy;
import io.lume.iam.infrastructure.persistence.mapper.LoginLogMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.po.LoginLogPO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import io.lume.iam.web.dto.OrgDtos.LoginLogResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Login audit log retrieval and CSV export service with {@link DataScopePolicy} isolation.
 */
@Service
@RequiredArgsConstructor
public class LoginLogApplicationService {

    private static final int MAX_EXPORT_ROWS = 5_000;
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final LoginLogMapper loginLogMapper;
    private final DataScopeResolver dataScopeResolver;
    private final UserMapper userMapper;

    public PageResult<LoginLogResponse> page(PageQuery pageQuery, String username, Boolean success) {
        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        var page = loginLogMapper.selectPage(pageQuery.toMybatisPage(), buildWrapper(policy, username, success));
        return PageResult.from(page, po -> new LoginLogResponse(
            po.getId(),
            po.getUsername(),
            po.getClientIp(),
            po.getUserAgent(),
            Boolean.TRUE.equals(po.getSuccess()),
            po.getMessage(),
            po.getLoginAt()
        ));
    }

    public byte[] exportCsv(String username, Boolean success) {
        DataScopePolicy policy = dataScopeResolver.resolveCurrentPolicy();
        List<LoginLogPO> records = loginLogMapper.selectList(
            buildWrapper(policy, username, success).last("LIMIT " + MAX_EXPORT_ROWS)
        );
        List<String> headers = List.of("用户名", "结果", "说明", "来源IP", "终端信息", "登录时间");
        List<List<String>> rows = records.stream().map(po -> List.of(
            po.getUsername() == null ? "" : po.getUsername(),
            Boolean.TRUE.equals(po.getSuccess()) ? "成功" : "失败",
            po.getMessage() == null ? "" : po.getMessage(),
            po.getClientIp() == null ? "" : po.getClientIp(),
            po.getUserAgent() == null ? "" : po.getUserAgent(),
            po.getLoginAt() == null ? "" : TS_FMT.format(po.getLoginAt())
        )).toList();
        return CsvUtils.writeCsv(headers, rows);
    }

    private LambdaQueryWrapper<LoginLogPO> buildWrapper(DataScopePolicy policy, String username, Boolean success) {
        LambdaQueryWrapper<LoginLogPO> wrapper = new LambdaQueryWrapper<LoginLogPO>()
            .like(username != null && !username.isBlank(), LoginLogPO::getUsername, username)
            .eq(success != null, LoginLogPO::getSuccess, success)
            .orderByDesc(LoginLogPO::getLoginAt);
        applyDataScope(wrapper, policy);
        return wrapper;
    }

    private void applyDataScope(LambdaQueryWrapper<LoginLogPO> wrapper, DataScopePolicy policy) {
        if (policy == null) {
            wrapper.apply("1 = 0");
            return;
        }
        if (policy.isUnrestricted()) {
            return;
        }
        if (policy.type() == DataScopePolicy.ScopeType.SELF) {
            UserPO self = policy.selfUserId() == null ? null : userMapper.selectById(policy.selfUserId());
            if (self == null || self.getUsername() == null || self.getUsername().isBlank()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.eq(LoginLogPO::getUsername, self.getUsername());
            }
            return;
        }

        List<Long> deptIds = policy.allowedDeptIds() == null ? List.of() : new ArrayList<>(policy.allowedDeptIds());
        Long selfId = policy.selfUserId();
        if (deptIds.isEmpty() && selfId == null) {
            wrapper.apply("1 = 0");
            return;
        }

        StringBuilder existsSql = new StringBuilder(
            "SELECT 1 FROM iam_user u WHERE u.username = iam_login_log.username AND u.deleted = FALSE AND ("
        );
        List<Object> params = new ArrayList<>();
        if (!deptIds.isEmpty()) {
            existsSql.append("u.dept_id IN (");
            for (int i = 0; i < deptIds.size(); i++) {
                if (i > 0) {
                    existsSql.append(',');
                }
                existsSql.append('{').append(params.size()).append('}');
                params.add(deptIds.get(i));
            }
            existsSql.append(')');
        }
        if (selfId != null) {
            if (!deptIds.isEmpty()) {
                existsSql.append(" OR ");
            }
            existsSql.append("u.id = {").append(params.size()).append('}');
            params.add(selfId);
        }
        existsSql.append(')');
        wrapper.exists(existsSql.toString(), params.toArray());
    }
}
