package io.lume.iam.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.lume.iam.infrastructure.persistence.po.MenuPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MenuMapper extends BaseMapper<MenuPO> {

    @Select("""
        WITH RECURSIVE active_tree AS (
            SELECT id, parent_id, type, title, path, component, permission, icon, sort_order, visible, status
            FROM iam_menu
            WHERE parent_id = 0 AND deleted = FALSE AND status = 'ACTIVE'
            UNION ALL
            SELECT c.id, c.parent_id, c.type, c.title, c.path, c.component, c.permission, c.icon, c.sort_order, c.visible, c.status
            FROM iam_menu c
            INNER JOIN active_tree p ON c.parent_id = p.id
            WHERE c.deleted = FALSE AND c.status = 'ACTIVE'
        )
        SELECT DISTINCT m.* FROM active_tree m
        INNER JOIN iam_role_menu rm ON rm.menu_id = m.id
        INNER JOIN iam_user_role ur ON ur.role_id = rm.role_id
        INNER JOIN iam_role r ON r.id = ur.role_id
        WHERE ur.user_id = #{userId}
          AND r.deleted = FALSE AND r.status = 'ACTIVE'
        ORDER BY m.sort_order ASC, m.id ASC
        """)
    List<MenuPO> selectActiveByUserId(Long userId);
}
