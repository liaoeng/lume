package io.lume.platform.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("plt_audit_log")
public class AuditLogPO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String module;
    private String action;
    private String httpMethod;
    private String requestUri;
    private String clientIp;
    private Long operatorId;
    private String operatorName;
    private Boolean success;
    private String errorMessage;
    private Long durationMs;
    private String traceId;
    private OffsetDateTime occurredAt;
}
