package io.lume.iam.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.iam.api.IamUserFacade;
import io.lume.iam.api.UserSummary;
import io.lume.iam.domain.enums.ResourceStatus;
import io.lume.iam.infrastructure.persistence.mapper.RoleMapper;
import io.lume.iam.infrastructure.persistence.mapper.UserMapper;
import io.lume.iam.infrastructure.persistence.po.RolePO;
import io.lume.iam.infrastructure.persistence.po.UserPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class IamUserFacadeImpl implements IamUserFacade {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;

    @Override
    public Optional<UserSummary> findById(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }
        UserPO user = userMapper.selectById(userId);
        if (user == null) {
            return Optional.empty();
        }
        return Optional.of(new UserSummary(user.getId(), user.getUsername(), user.getNickname(), user.getAvatar(), user.getDeptId()));
    }

    @Override
    public List<Long> listActiveUserIds() {
        return userMapper.selectList(new LambdaQueryWrapper<UserPO>()
                .select(UserPO::getId)
                .eq(UserPO::getStatus, ResourceStatus.ACTIVE.name()))
            .stream()
            .map(UserPO::getId)
            .toList();
    }

    @Override
    public long countActiveUsers() {
        Long count = userMapper.selectCount(new LambdaQueryWrapper<UserPO>()
            .eq(UserPO::getStatus, ResourceStatus.ACTIVE.name()));
        return count == null ? 0L : count;
    }

    @Override
    public long countActiveRoles() {
        Long count = roleMapper.selectCount(new LambdaQueryWrapper<RolePO>()
            .eq(RolePO::getStatus, ResourceStatus.ACTIVE.name()));
        return count == null ? 0L : count;
    }
}
