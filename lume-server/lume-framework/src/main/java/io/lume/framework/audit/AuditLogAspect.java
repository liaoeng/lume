package io.lume.framework.audit;

import io.lume.framework.core.ApiResponse;
import io.lume.framework.core.BizException;
import io.lume.framework.security.LoginUser;
import io.lume.framework.security.SecurityContext;
import io.lume.framework.web.HttpRequestUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Captures execution metadata for {@link AuditLog}-annotated endpoints and publishes an {@link AuditEvent}.
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AuditLogAspect {

    private final ApplicationEventPublisher eventPublisher;

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        long startNanos = System.nanoTime();
        Optional<LoginUser> beforeUser = SecurityContext.currentUserOptional();
        boolean success = true;
        String errorMessage = null;
        try {
            return joinPoint.proceed();
        } catch (Throwable ex) {
            success = false;
            errorMessage = sanitizeErrorMessage(ex);
            throw ex;
        } finally {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            publishSafely(auditLog, beforeUser, success, errorMessage, durationMs);
        }
    }

    private void publishSafely(
        AuditLog auditLog,
        Optional<LoginUser> beforeUser,
        boolean success,
        String errorMessage,
        long durationMs
    ) {
        try {
            HttpServletRequest request = currentRequest();
            Optional<LoginUser> user = beforeUser.or(SecurityContext::currentUserOptional);
            AuditEvent event = new AuditEvent(
                truncate(auditLog.module(), 64),
                truncate(auditLog.action(), 64),
                truncate(request != null ? request.getMethod() : "", 16),
                truncate(request != null ? request.getRequestURI() : "", 255),
                truncate(HttpRequestUtils.extractClientIp(request), 64),
                user.map(LoginUser::userId).orElse(null),
                truncate(user.map(LoginUser::username).orElse("anonymous"), 64),
                success,
                truncate(errorMessage, 500),
                durationMs,
                truncate(MDC.get(ApiResponse.TRACE_ID_KEY), 64),
                OffsetDateTime.now()
            );
            eventPublisher.publishEvent(event);
        } catch (Exception ex) {
            log.warn("Failed to publish audit event for {}.{}: {}", auditLog.module(), auditLog.action(), ex.getMessage());
        }
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    private static String sanitizeErrorMessage(Throwable ex) {
        if (ex instanceof BizException bizEx) {
            return bizEx.getMessage();
        }
        if (ex instanceof MethodArgumentNotValidException || ex instanceof ConstraintViolationException) {
            return "参数校验失败";
        }
        return "系统内部错误";
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
