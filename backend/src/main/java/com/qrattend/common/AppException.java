package com.qrattend.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Getter
public class AppException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<ApiError.FieldErrorDto> fieldErrors;
    private final Map<String, Object> extra;
    /**
     * Ghi đè mã HTTP mặc định của {@link ErrorCode} khi cùng một mã lỗi có mã HTTP khác nhau theo ngữ cảnh
     * (vd DEVICE_MISMATCH: 403 ở luồng thi, 409 ở điểm danh — A32). {@code null} = dùng mặc định.
     */
    private final HttpStatus statusOverride;

    public AppException(ErrorCode errorCode) {
        super(errorCode.getDefaultMessage());
        this.errorCode = errorCode;
        this.fieldErrors = Collections.emptyList();
        this.extra = Collections.emptyMap();
        this.statusOverride = null;
    }

    public AppException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = Collections.emptyList();
        this.extra = Collections.emptyMap();
        this.statusOverride = null;
    }

    public AppException(ErrorCode errorCode, String message, List<ApiError.FieldErrorDto> fieldErrors) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = fieldErrors != null ? fieldErrors : Collections.emptyList();
        this.extra = Collections.emptyMap();
        this.statusOverride = null;
    }

    public AppException(ErrorCode errorCode, String message, Map<String, Object> extra) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = Collections.emptyList();
        this.extra = extra != null ? extra : Collections.emptyMap();
        this.statusOverride = null;
    }

    /** Cùng mã lỗi nhưng mã HTTP khác mặc định (xem {@link #statusOverride}). */
    public AppException(ErrorCode errorCode, HttpStatus statusOverride, String message, Map<String, Object> extra) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = Collections.emptyList();
        this.extra = extra != null ? extra : Collections.emptyMap();
        this.statusOverride = statusOverride;
    }

    /** Mã HTTP thực tế sẽ trả về: ghi đè nếu có, nếu không thì mặc định của {@link ErrorCode}. */
    public HttpStatus getHttpStatus() {
        return statusOverride != null ? statusOverride : errorCode.getHttpStatus();
    }
}
