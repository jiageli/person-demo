package com.personnel.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;

import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiError> handleBiz(BizException ex) {
        ErrorCode code = ex.getErrorCode();
        if (code.getHttpStatus() >= 500) {
            log.error("business error code={} message={}", code.getCode(), LogMasker.mask(ex.getMessage()), ex);
        } else {
            log.warn("business error code={} message={}", code.getCode(), LogMasker.mask(ex.getMessage()));
        }
        return build(code, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        FieldError fieldError = ex.getBindingResult().getFieldError();
        String message = fieldError == null ? "参数校验失败" : fieldError.getDefaultMessage();
        return build(ErrorCode.VALIDATION_FAILED, message);
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiError> handleBind(BindException ex) {
        FieldError fieldError = ex.getBindingResult().getFieldError();
        String message = fieldError == null ? "参数校验失败" : fieldError.getDefaultMessage();
        return build(ErrorCode.VALIDATION_FAILED, message);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException ex) {
        String message = "参数校验失败";
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            message = violation.getMessage();
            break;
        }
        return build(ErrorCode.VALIDATION_FAILED, message);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            IllegalArgumentException.class})
    public ResponseEntity<ApiError> handleBadRequest(Exception ex) {
        return build(ErrorCode.VALIDATION_FAILED, "请求参数格式错误");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex) {
        log.warn("access denied: {}", LogMasker.mask(ex.getMessage()));
        return build(ErrorCode.FORBIDDEN, "无权限执行该操作");
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiError> handleDuplicate(DuplicateKeyException ex) {
        String text = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase();
        if (text.contains("employee_no") || text.contains("uk_employee_no")) {
            return build(ErrorCode.EMPLOYEE_NO_DUPLICATED, "工号已存在");
        }
        if (text.contains("email") || text.contains("uk_email")) {
            return build(ErrorCode.EMAIL_DUPLICATED, "邮箱已存在");
        }
        log.warn("duplicate key: {}", LogMasker.mask(ex.getMessage()));
        return build(ErrorCode.VALIDATION_FAILED, "数据已存在");
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ApiError> handleNoHandler(NoHandlerFoundException ex) {
        return build(ErrorCode.NOT_FOUND, "资源不存在");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return build(ErrorCode.METHOD_NOT_ALLOWED, "请求方法不支持");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex) {
        log.error("unexpected error requestId={}", RequestIdFilter.currentRequestId(), ex);
        return build(ErrorCode.INTERNAL_ERROR, "服务器内部错误");
    }

    private ResponseEntity<ApiError> build(ErrorCode code, String message) {
        ApiError body = new ApiError(code.getCode(), message, RequestIdFilter.currentRequestId());
        return ResponseEntity.status(HttpStatus.valueOf(code.getHttpStatus())).body(body);
    }
}
