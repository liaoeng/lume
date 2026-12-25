package io.lume.iam.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.lume.framework.persistence.BasePO;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("iam_user")
public class UserPO extends BasePO {

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long deptId;

    private String username;
    private String passwordHash;
    private String nickname;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String email;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String phone;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String avatar;

    private String status;
    private String lastLoginIp;
    private OffsetDateTime lastLoginAt;
}
