package io.lume.platform.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.lume.framework.persistence.BasePO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("plt_dict_item")
public class DictItemPO extends BasePO {

    private String dictCode;
    private String label;
    private String value;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String tone;

    private Integer sortOrder;
    private String status;
}
