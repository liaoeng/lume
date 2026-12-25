package io.lume.platform.api;

import io.lume.framework.core.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Domain error codes for Platform capabilities.
 */
public enum PlatformErrorCode implements ErrorCode {

    CONFIG_NOT_FOUND("PLT_CONFIG_NOT_FOUND", "系统参数不存在", HttpStatus.NOT_FOUND),
    CONFIG_KEY_EXISTS("PLT_CONFIG_KEY_EXISTS", "参数键名已存在", HttpStatus.CONFLICT),
    CONFIG_BUILT_IN_PROTECTED("PLT_CONFIG_BUILT_IN_PROTECTED", "系统内置参数不可删除", HttpStatus.FORBIDDEN),
    DICT_TYPE_NOT_FOUND("PLT_DICT_TYPE_NOT_FOUND", "字典类型不存在", HttpStatus.NOT_FOUND),
    DICT_TYPE_CODE_EXISTS("PLT_DICT_TYPE_CODE_EXISTS", "字典编码已存在", HttpStatus.CONFLICT),
    DICT_ITEM_NOT_FOUND("PLT_DICT_ITEM_NOT_FOUND", "字典项不存在", HttpStatus.NOT_FOUND),
    NOTICE_NOT_FOUND("PLT_NOTICE_NOT_FOUND", "公告不存在", HttpStatus.NOT_FOUND),
    MESSAGE_NOT_FOUND("PLT_MESSAGE_NOT_FOUND", "站内消息不存在", HttpStatus.NOT_FOUND),
    FILE_NOT_FOUND("PLT_FILE_NOT_FOUND", "文件记录不存在", HttpStatus.NOT_FOUND),
    FILE_EMPTY("PLT_FILE_EMPTY", "上传文件不能为空", HttpStatus.BAD_REQUEST);

    private final String code;
    private final String message;
    private final HttpStatus httpStatus;

    PlatformErrorCode(String code, String message, HttpStatus httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public HttpStatus httpStatus() {
        return httpStatus;
    }
}
