package io.lume.platform.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.lume.framework.persistence.BasePO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("plt_config")
public class ConfigPO extends BasePO {

    private String configKey;
    private String configValue;
    private String name;
    private Boolean builtIn;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
}
