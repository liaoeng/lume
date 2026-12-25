package io.lume.framework.core;

import org.springframework.http.HttpStatus;

/**
 * Contract for application error codes with semantic HTTP status mapping.
 */
public interface ErrorCode {

    String code();

    String message();

    HttpStatus httpStatus();
}
