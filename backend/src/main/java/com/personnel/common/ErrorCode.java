package com.personnel.common;

/**
 * 固定错误码。code 是接口契约的一部分，不可随意改动。
 */
public enum ErrorCode {

    VALIDATION_FAILED(400, "VALIDATION_FAILED"),
    UNAUTHORIZED(401, "UNAUTHORIZED"),
    FORBIDDEN(403, "FORBIDDEN"),
    NOT_FOUND(404, "NOT_FOUND"),
    EMPLOYEE_NO_DUPLICATED(409, "EMPLOYEE_NO_DUPLICATED"),
    EMAIL_DUPLICATED(409, "EMAIL_DUPLICATED"),
    OPTIMISTIC_LOCK_CONFLICT(409, "OPTIMISTIC_LOCK_CONFLICT"),
    EMPLOYEE_NOT_DELETED(409, "EMPLOYEE_NOT_DELETED"),
    OLD_PASSWORD_MISMATCH(400, "OLD_PASSWORD_MISMATCH"),
    RATE_LIMITED(429, "RATE_LIMITED"),
    METHOD_NOT_ALLOWED(405, "METHOD_NOT_ALLOWED"),
    INTERNAL_ERROR(500, "INTERNAL_ERROR");

    private final int httpStatus;
    private final String code;

    ErrorCode(int httpStatus, String code) {
        this.httpStatus = httpStatus;
        this.code = code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getCode() {
        return code;
    }
}
