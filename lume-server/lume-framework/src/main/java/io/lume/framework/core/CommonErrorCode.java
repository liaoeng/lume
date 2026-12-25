package io.lume.framework.core;

import org.springframework.http.HttpStatus;

/**
 * Standard framework-level error codes.
 */
public enum CommonErrorCode implements ErrorCode {

    OK("OK", "success", HttpStatus.OK),
    BAD_REQUEST("COMMON_BAD_REQUEST", "请求参数无效", HttpStatus.BAD_REQUEST),
    VALIDATION_FAILED("COMMON_VALIDATION_FAILED", "参数校验未通过", HttpStatus.BAD_REQUEST),
    UNAUTHORIZED("COMMON_UNAUTHORIZED", "未登录或登录已过期", HttpStatus.UNAUTHORIZED),
    FORBIDDEN("COMMON_FORBIDDEN", "无权访问该资源", HttpStatus.FORBIDDEN),
    NOT_FOUND("COMMON_NOT_FOUND", "请求的资源不存在", HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED("COMMON_METHOD_NOT_ALLOWED", "不支持的请求方法", HttpStatus.METHOD_NOT_ALLOWED),
    CONFLICT("COMMON_CONFLICT", "资源状态冲突", HttpStatus.CONFLICT),
    PAYLOAD_TOO_LARGE("COMMON_PAYLOAD_TOO_LARGE", "上传文件大小超出系统限制", HttpStatus.CONTENT_TOO_LARGE),
    TOO_MANY_REQUESTS("COMMON_TOO_MANY_REQUESTS", "操作过于频繁，请稍后再试", HttpStatus.TOO_MANY_REQUESTS),
    INTERNAL_ERROR("COMMON_INTERNAL_ERROR", "系统内部异常，请稍后重试", HttpStatus.INTERNAL_SERVER_ERROR);

    private final String code;
    private final String message;
    private final HttpStatus httpStatus;

    CommonErrorCode(String code, String message, HttpStatus httpStatus) {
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
