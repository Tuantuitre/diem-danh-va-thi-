package com.qrattend.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiError {
    private final String timestamp;
    private final int status;
    private final String code;
    private final String message;
    private final String errorId;
    private final String hint;
    private final String path;
    private final List<FieldErrorDto> fieldErrors;
    private final Map<String, Object> extra;

    public record FieldErrorDto(String field, String message) {}

    public static ApiError of(ErrorCode errorCode, String customMessage) {
        return of(errorCode, customMessage, null, null, null);
    }

    public static ApiError of(ErrorCode errorCode) {
        return of(errorCode, errorCode.getDefaultMessage(), null, null, null);
    }

    public static ApiError of(ErrorCode errorCode, String customMessage, String hint, String path, String errorId) {
        return ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(errorCode.getHttpStatus().value())
                .code(errorCode.name())
                .message(customMessage != null && !customMessage.isBlank() ? customMessage : errorCode.getDefaultMessage())
                .hint(hint)
                .path(path)
                .errorId(errorId)
                .build();
    }

    public static ApiError of(ErrorCode errorCode, String message, List<FieldErrorDto> fieldErrors) {
        return ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(errorCode.getHttpStatus().value())
                .code(errorCode.name())
                .message(message != null && !message.isBlank() ? message : errorCode.getDefaultMessage())
                .fieldErrors(fieldErrors)
                .build();
    }

    public static ApiError of(ErrorCode errorCode, String message, Map<String, Object> extra) {
        return ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(errorCode.getHttpStatus().value())
                .code(errorCode.name())
                .message(message != null && !message.isBlank() ? message : errorCode.getDefaultMessage())
                .extra(extra)
                .build();
    }
}
