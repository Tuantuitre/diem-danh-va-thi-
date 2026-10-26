package com.qrattend.common;

import lombok.Getter;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Getter
public class AppException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<ApiError.FieldErrorDto> fieldErrors;
    private final Map<String, Object> extra;

    public AppException(ErrorCode errorCode) {
        super(errorCode.getDefaultMessage());
        this.errorCode = errorCode;
        this.fieldErrors = Collections.emptyList();
        this.extra = Collections.emptyMap();
    }

    public AppException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = Collections.emptyList();
        this.extra = Collections.emptyMap();
    }

    public AppException(ErrorCode errorCode, String message, List<ApiError.FieldErrorDto> fieldErrors) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = fieldErrors != null ? fieldErrors : Collections.emptyList();
        this.extra = Collections.emptyMap();
    }

    public AppException(ErrorCode errorCode, String message, Map<String, Object> extra) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = Collections.emptyList();
        this.extra = extra != null ? extra : Collections.emptyMap();
    }
}
