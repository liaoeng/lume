package io.lume.framework.core;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.slf4j.MDC;

/**
 * Standard JSON envelope for all Lume HTTP APIs.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
    String code,
    String message,
    T data,
    String traceId,
    Object details
) {

    public static final String TRACE_ID_KEY = "traceId";

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(CommonErrorCode.OK.code(), CommonErrorCode.OK.message(), null, currentTraceId(), null);
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(CommonErrorCode.OK.code(), CommonErrorCode.OK.message(), data, currentTraceId(), null);
    }

    public static ApiResponse<Void> fail(ErrorCode errorCode) {
        return new ApiResponse<>(errorCode.code(), errorCode.message(), null, currentTraceId(), null);
    }

    public static ApiResponse<Void> fail(ErrorCode errorCode, String message, Object details) {
        String resolved = (message == null || message.isBlank()) ? errorCode.message() : message;
        return new ApiResponse<>(errorCode.code(), resolved, null, currentTraceId(), details);
    }

    private static String currentTraceId() {
        return MDC.get(TRACE_ID_KEY);
    }
}
