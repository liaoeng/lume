package io.lume.iam.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.lume.framework.persistence.BasePO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("iam_role")
public class RolePO extends BasePO {

    private String code;
    private String name;
    private String dataScope;
    private Integer sortOrder;
    private String status;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
}
