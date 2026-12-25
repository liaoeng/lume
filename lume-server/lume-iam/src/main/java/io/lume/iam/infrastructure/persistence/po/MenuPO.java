package io.lume.iam.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.lume.framework.persistence.BasePO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("iam_menu")
public class MenuPO extends BasePO {

    private Long parentId;
    private String type;
    private String title;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String path;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String component;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String permission;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String icon;

    private Integer sortOrder;
    private Boolean visible;
    private String status;
}
