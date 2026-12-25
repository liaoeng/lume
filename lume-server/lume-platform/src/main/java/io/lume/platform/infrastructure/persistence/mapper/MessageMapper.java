package io.lume.platform.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.lume.platform.infrastructure.persistence.po.MessagePO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface MessageMapper extends BaseMapper<MessagePO> {

    @Insert("""
        <script>
        INSERT INTO plt_message (id, recipient_id, title, content, category, read, created_at)
        VALUES
        <foreach collection="items" item="item" separator=",">
            (#{item.id}, #{item.recipientId}, #{item.title}, #{item.content}, #{item.category}, #{item.read}, #{item.createdAt})
        </foreach>
        </script>
        """)
    int insertBatch(@Param("items") List<MessagePO> items);
}
