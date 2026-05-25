package com.hrms.backend.exception;

public class BusinessException extends RuntimeException {
    private final String errorCode;
    private final Integer httpStatus;

    public BusinessException(String errorCode, String message, Integer httpStatus) {
        super(message);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }
}
