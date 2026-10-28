package com.qrattend.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Getter
public class AppException extends RuntimeException {

    private final ErrorCode errorCode;
    private final HttpStatus statusOverride;
    private final Integer retryAfterSeconds;
    private final List<ApiError.FieldErrorDto> fieldErrors;
    private final Map<String, Object> extra;

    public AppException(ErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage(), null, null, null, null);
    }

    public AppException(ErrorCode errorCode, String message) {
        this(errorCode, message, null, null, null, null);
    }

    public AppException(ErrorCode errorCode, String message, List<ApiError.FieldErrorDto> fieldErrors) {
        this(errorCode, message, null, null, fieldErrors, null);
    }

    public AppException(ErrorCode errorCode, String message, Map<String, Object> extra) {
        this(errorCode, message, null, extractRetryAfter(extra), null, extra);
    }

    public AppException(ErrorCode errorCode, HttpStatus statusOverride, String message, Map<String, Object> extra) {
        this(errorCode, message, statusOverride, extractRetryAfter(extra), null, extra);
    }

    public AppException(ErrorCode errorCode, HttpStatus statusOverride, String message, Map<String, Object> extra, Integer retryAfterSeconds) {
        this(errorCode, message, statusOverride, retryAfterSeconds != null ? retryAfterSeconds : extractRetryAfter(extra), null, extra);
    }

    public AppException(
            ErrorCode errorCode,
            String message,
            HttpStatus statusOverride,
            Integer retryAfterSeconds,
            List<ApiError.FieldErrorDto> fieldErrors,
            Map<String, Object> extra
    ) {
        super(message);
        this.errorCode = errorCode;
        this.statusOverride = statusOverride;
        this.retryAfterSeconds = retryAfterSeconds;
        this.fieldErrors = fieldErrors != null ? fieldErrors : Collections.emptyList();
        if (retryAfterSeconds != null && (extra == null || !extra.containsKey("retryAfterSeconds"))) {
            Map<String, Object> merged = new LinkedHashMap<>();
            if (extra != null) {
                merged.putAll(extra);
            }
            merged.put("retryAfterSeconds", retryAfterSeconds);
            this.extra = Collections.unmodifiableMap(merged);
        } else {
            this.extra = extra != null ? extra : Collections.emptyMap();
        }
    }

    public HttpStatus getEffectiveHttpStatus() {
        return statusOverride != null ? statusOverride : errorCode.getHttpStatus();
    }

    private static Integer extractRetryAfter(Map<String, Object> extra) {
        if (extra == null) return null;
        Object val = extra.get("retryAfterSeconds");
        if (val instanceof Number n) {
            return n.intValue();
        }
        return null;
    }
}
