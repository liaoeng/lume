package io.lume.iam.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.lume.iam.infrastructure.persistence.po.RolePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface RoleMapper extends BaseMapper<RolePO> {

    @Select("""
        SELECT r.* FROM iam_role r
        INNER JOIN iam_user_role ur ON ur.role_id = r.id
        WHERE ur.user_id = #{userId} AND r.deleted = FALSE AND r.status = 'ACTIVE'
        ORDER BY r.sort_order ASC
        """)
    List<RolePO> selectActiveByUserId(Long userId);

    @Select("""
        SELECT r.* FROM iam_role r
        INNER JOIN iam_user_role ur ON ur.role_id = r.id
        WHERE ur.user_id = #{userId} AND r.deleted = FALSE
        ORDER BY r.sort_order ASC
        """)
    List<RolePO> selectAllByUserId(Long userId);
}
