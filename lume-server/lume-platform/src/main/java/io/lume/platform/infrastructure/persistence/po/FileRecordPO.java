package io.lume.platform.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.TableName;
import io.lume.framework.persistence.BasePO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("plt_file")
public class FileRecordPO extends BasePO {

    private String storageKey;
    private String provider;
    private String originalName;
    private String contentType;
    private Long fileSize;
    private String url;
}
