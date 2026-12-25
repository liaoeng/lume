package io.lume.platform.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("plt_message")
public class MessagePO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long recipientId;
    private String title;
    private String content;
    private String category;
    private Boolean read;
    private OffsetDateTime readAt;
    private OffsetDateTime createdAt;
}
