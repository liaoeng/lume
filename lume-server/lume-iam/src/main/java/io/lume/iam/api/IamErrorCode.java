package io.lume.iam.api;

import io.lume.framework.core.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Domain error codes for Identity &amp; Access Management.
 */
public enum IamErrorCode implements ErrorCode {

    INVALID_CREDENTIALS("IAM_INVALID_CREDENTIALS", "用户名或密码错误", HttpStatus.UNAUTHORIZED),
    ACCOUNT_DISABLED("IAM_ACCOUNT_DISABLED", "账号已被停用，请联系管理员", HttpStatus.FORBIDDEN),
    ACCOUNT_LOCKED("IAM_ACCOUNT_LOCKED", "密码连续错误次数过多，账号已临时锁定", HttpStatus.TOO_MANY_REQUESTS),
    USER_EXISTS("IAM_USER_EXISTS", "用户名已存在", HttpStatus.CONFLICT),
    USER_NOT_FOUND("IAM_USER_NOT_FOUND", "用户不存在", HttpStatus.NOT_FOUND),
    ROLE_CODE_EXISTS("IAM_ROLE_CODE_EXISTS", "角色编码已存在", HttpStatus.CONFLICT),
    ROLE_NOT_FOUND("IAM_ROLE_NOT_FOUND", "角色不存在", HttpStatus.NOT_FOUND),
    DEPT_NOT_FOUND("IAM_DEPT_NOT_FOUND", "部门不存在", HttpStatus.NOT_FOUND),
    DEPT_HAS_CHILDREN("IAM_DEPT_HAS_CHILDREN", "请先删除下级部门", HttpStatus.CONFLICT),
    MENU_NOT_FOUND("IAM_MENU_NOT_FOUND", "菜单不存在", HttpStatus.NOT_FOUND),
    MENU_HAS_CHILDREN("IAM_MENU_HAS_CHILDREN", "请先删除子菜单", HttpStatus.CONFLICT),
    OLD_PASSWORD_MISMATCH("IAM_OLD_PASSWORD_MISMATCH", "原密码不正确", HttpStatus.BAD_REQUEST),
    INVALID_CAPTCHA("IAM_INVALID_CAPTCHA", "验证码无效或已过期", HttpStatus.BAD_REQUEST),
    REGISTER_DISABLED("IAM_REGISTER_DISABLED", "系统暂未开放自助注册", HttpStatus.FORBIDDEN),
    SESSION_NOT_FOUND("IAM_SESSION_NOT_FOUND", "在线会话不存在或已失效", HttpStatus.NOT_FOUND),
    PROTECTED_RESOURCE("IAM_PROTECTED_RESOURCE", "系统内置超级管理员不可删除或禁用", HttpStatus.FORBIDDEN);

    private final String code;
    private final String message;
    private final HttpStatus httpStatus;

    IamErrorCode(String code, String message, HttpStatus httpStatus) {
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
