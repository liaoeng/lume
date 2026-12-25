package io.lume.iam.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("iam_login_log")
public class LoginLogPO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String username;
    private String clientIp;
    private String userAgent;
    private Boolean success;
    private String message;
    private OffsetDateTime loginAt;
}
