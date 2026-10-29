package com.qrattend.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AppException.class)
    public ResponseEntity<ApiError> handleAppException(AppException ex, HttpServletRequest request) {
        HttpStatus status = ex.getEffectiveHttpStatus();
        String path = request != null ? request.getRequestURI() : null;
        log.warn("Application exception at {}: code={}, status={}, message={}", path, ex.getErrorCode(), status.value(), ex.getMessage());

        String hint = (String) ex.getExtra().get("hint");
        if (hint == null) {
            hint = switch (ex.getErrorCode()) {
                case UNAUTHORIZED -> "Vui lòng đăng nhập lại để tiếp tục.";
                case FORBIDDEN -> "Tài khoản của bạn không có quyền thực hiện thao tác này.";
                case RATE_LIMITED -> "Vui lòng đợi vài giây rồi thử lại thao tác.";
                case IDENTITY_MISMATCH -> "Vui lòng kiểm tra lại Họ tên và MSSV chính xác theo danh sách lớp.";
                case TIME_UP -> "Thời gian làm bài đã kết thúc.";
                case EXAM_BANNED -> "Bạn đã vắng quá số buổi quy định, vui lòng liên hệ giảng viên phụ trách.";
                case JOIN_CODE_INVALID -> "Kiểm tra lại mã phòng hoặc hỏi trực tiếp giảng viên.";
                default -> null;
            };
        }

        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(status.value())
                .code(ex.getErrorCode().name())
                .message(ex.getMessage())
                .hint(hint)
                .path(path)
                .fieldErrors(ex.getFieldErrors().isEmpty() ? null : ex.getFieldErrors())
                .extra(ex.getExtra().isEmpty() ? null : ex.getExtra())
                .build();
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(status);
        if (ex.getRetryAfterSeconds() != null && ex.getRetryAfterSeconds() > 0) {
            builder.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()));
        }
        return builder.body(apiError);
    }

    @ExceptionHandler({
            DeadlockLoserDataAccessException.class,
            CannotAcquireLockException.class,
            PessimisticLockingFailureException.class
    })
    public ResponseEntity<ApiError> handlePessimisticLockException(Exception ex, HttpServletRequest request) {
        String path = request != null ? request.getRequestURI() : null;
        log.warn("Database lock contention or deadlock exhausted at {}: {}", path, ex.getMessage());
        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.SERVICE_UNAVAILABLE.value())
                .code(ErrorCode.SERVER_BUSY.name())
                .message(ErrorCode.SERVER_BUSY.getDefaultMessage())
                .hint("Hệ thống đang xử lý đồng thời lượng lớn dữ liệu, vui lòng thử lại sau giây lát.")
                .path(path)
                .extra(Map.of("retryAfterSeconds", 1))
                .build();
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "1")
                .body(apiError);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handleOptimisticLockException(OptimisticLockingFailureException ex, HttpServletRequest request) {
        String path = request != null ? request.getRequestURI() : null;
        log.warn("Optimistic locking conflict at {}: {}", path, ex.getMessage());
        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.CONFLICT.value())
                .code(ErrorCode.CONFLICT.name())
                .message("Dữ liệu vừa được cập nhật bởi thao tác khác, vui lòng tải lại và thử lại")
                .hint("Bấm Làm mới trang để lấy phiên bản mới nhất của dữ liệu.")
                .path(path)
                .build();
        return ResponseEntity.status(HttpStatus.CONFLICT).body(apiError);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidationException(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String path = request != null ? request.getRequestURI() : null;
        List<ApiError.FieldErrorDto> fieldErrors = new ArrayList<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.add(new ApiError.FieldErrorDto(fieldError.getField(), fieldError.getDefaultMessage()));
        }

        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.BAD_REQUEST.value())
                .code(ErrorCode.VALIDATION_ERROR.name())
                .message("Dữ liệu gửi lên không hợp lệ, vui lòng kiểm tra lại các trường thông tin")
                .hint("Kiểm tra chi tiết lỗi từng trường trong danh sách fieldErrors.")
                .path(path)
                .fieldErrors(fieldErrors)
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(apiError);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        String path = request != null ? request.getRequestURI() : null;
        List<ApiError.FieldErrorDto> fieldErrors = ex.getConstraintViolations().stream()
                .map(v -> new ApiError.FieldErrorDto(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.BAD_REQUEST.value())
                .code(ErrorCode.VALIDATION_ERROR.name())
                .message("Ràng buộc dữ liệu không thỏa mãn, vui lòng kiểm tra lại")
                .hint("Kiểm tra chi tiết lỗi ràng buộc trong danh sách fieldErrors.")
                .path(path)
                .fieldErrors(fieldErrors)
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(apiError);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        String path = request != null ? request.getRequestURI() : null;
        log.warn("Access denied at {}: {}", path, ex.getMessage());
        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.FORBIDDEN.value())
                .code(ErrorCode.FORBIDDEN.name())
                .message("Bạn không có quyền thực hiện chức năng này")
                .hint("Vui lòng kiểm tra lại vai trò đăng nhập hoặc liên hệ Quản trị viên để được cấp quyền.")
                .path(path)
                .build();
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(apiError);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthenticationException(AuthenticationException ex, HttpServletRequest request) {
        String path = request != null ? request.getRequestURI() : null;
        log.warn("Authentication failed at {}: {}", path, ex.getMessage());
        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.UNAUTHORIZED.value())
                .code(ErrorCode.UNAUTHORIZED.name())
                .message("Tài khoản hoặc mật khẩu không chính xác")
                .hint("Vui lòng kiểm tra lại tên đăng nhập và mật khẩu.")
                .path(path)
                .build();
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(apiError);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResourceFound(NoResourceFoundException ex, HttpServletRequest request) {
        String path = request != null ? request.getRequestURI() : null;
        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.NOT_FOUND.value())
                .code(ErrorCode.NOT_FOUND.name())
                .message("Không tìm thấy đường dẫn hoặc tài nguyên yêu cầu")
                .hint("Kiểm tra lại URL hoặc liên kết vừa truy cập.")
                .path(path)
                .build();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(apiError);
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrityViolation(org.springframework.dao.DataIntegrityViolationException ex, HttpServletRequest request) {
        String path = request != null ? request.getRequestURI() : null;
        log.warn("Database integrity violation at {}: {}", path, ex.getMessage());
        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.CONFLICT.value())
                .code(ErrorCode.CONFLICT.name())
                .message("Dữ liệu bị trùng lặp hoặc vi phạm ràng buộc toàn vẹn cơ sở dữ liệu")
                .hint("Vui lòng kiểm tra các trường dữ liệu duy nhất (mã sinh viên, mã lớp, mã môn, username...).")
                .path(path)
                .build();
        return ResponseEntity.status(HttpStatus.CONFLICT).body(apiError);
    }

    @ExceptionHandler({
            org.springframework.dao.DataAccessException.class,
            jakarta.persistence.PersistenceException.class,
            java.sql.SQLException.class,
            org.springframework.transaction.TransactionException.class
    })
    public ResponseEntity<ApiError> handleDatabaseException(Exception ex, HttpServletRequest request) {
        String errorId = UUID.randomUUID().toString().substring(0, 8);
        String path = request != null ? request.getRequestURI() : "";
        log.error("[ErrorId: {}] Database/Persistence error at {}: {}", errorId, path, ex.getMessage(), ex);

        String actionMsg = "Lỗi thao tác cơ sở dữ liệu trên máy chủ";
        if (path.contains("/attempts/me/submit")) {
            actionMsg = "Lỗi xử lý nộp bài thi trong cơ sở dữ liệu";
        } else if (path.contains("/attempts/me/answers")) {
            actionMsg = "Lỗi lưu đáp án bài thi vào cơ sở dữ liệu";
        } else if (path.contains("/check-in")) {
            actionMsg = "Lỗi ghi nhận điểm danh vào cơ sở dữ liệu";
        } else if (path.contains("/join")) {
            actionMsg = "Lỗi ghi nhận thông tin tham gia phòng thi";
        }

        String hint = "Vui lòng bấm Thử lại hoặc sao chép mã lỗi kèm mã vết (" + errorId + ") báo cho Giám thị / Quản trị viên để kiểm tra.";

        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .code("DATABASE_ERROR")
                .message(actionMsg)
                .errorId(errorId)
                .hint(hint)
                .path(path)
                .build();

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(apiError);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleMessageNotReadable(HttpMessageNotReadableException ex, HttpServletRequest request) {
        String path = request != null ? request.getRequestURI() : "";
        log.warn("Malformed HTTP message at {}: {}", path, ex.getMessage());
        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.BAD_REQUEST.value())
                .code(ErrorCode.VALIDATION_ERROR.name())
                .message("Dữ liệu gửi lên không đúng định dạng JSON hoặc thiếu trường bắt buộc")
                .hint("Vui lòng kiểm tra lại cấu trúc body payload gửi lên máy chủ.")
                .path(path)
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(apiError);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        String path = request != null ? request.getRequestURI() : "";
        log.warn("Upload size exceeded at {}: {}", path, ex.getMessage());
        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.PAYLOAD_TOO_LARGE.value())
                .code("MAX_UPLOAD_SIZE_EXCEEDED")
                .message("File vượt quá dung lượng tối đa cho phép")
                .hint("Vui lòng chọn file có kích thước nhỏ hơn giới hạn của hệ thống.")
                .path(path)
                .build();
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(apiError);
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingServletRequestParameter(
            org.springframework.web.bind.MissingServletRequestParameterException ex,
            HttpServletRequest request
    ) {
        String path = request != null ? request.getRequestURI() : "";
        log.warn("Missing request parameter at {}: {}", path, ex.getMessage());
        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.BAD_REQUEST.value())
                .code(ErrorCode.VALIDATION_ERROR.name())
                .message("Thiếu tham số bắt buộc: " + ex.getParameterName())
                .hint("Vui lòng nhập đầy đủ các tham số theo yêu cầu (ví dụ: mã sinh viên và mã tra cứu).")
                .path(path)
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(apiError);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleGenericException(Exception ex, HttpServletRequest request) {
        String errorId = UUID.randomUUID().toString().substring(0, 8);
        String path = request != null ? request.getRequestURI() : "";
        log.error("[ErrorId: {}] Unhandled server error at {}: {}", errorId, path, ex.getMessage(), ex);

        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .code(ErrorCode.INTERNAL_ERROR.name())
                .message("Đã xảy ra lỗi nội bộ trên máy chủ")
                .errorId(errorId)
                .hint("Vui lòng liên hệ Quản trị viên và cung cấp mã vết (Error ID): " + errorId)
                .path(path)
                .build();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(apiError);
    }
}
