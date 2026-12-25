package io.lume.iam.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.lume.framework.persistence.BasePO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("iam_dept")
public class DeptPO extends BasePO {

    private Long parentId;
    private String ancestors;
    private String name;
    private Integer sortOrder;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String leader;

    private String status;
}
