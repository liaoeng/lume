package io.lume.platform.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.TableName;
import io.lume.framework.persistence.BasePO;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("plt_notice")
public class NoticePO extends BasePO {

    private String title;
    private String category;
    private String content;
    private Boolean pinned;
    private String status;
    private OffsetDateTime publishedAt;
}
