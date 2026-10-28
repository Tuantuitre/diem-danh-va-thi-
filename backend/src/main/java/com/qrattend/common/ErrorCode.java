package com.qrattend.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Chưa xác thực hoặc token không hợp lệ"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Không có quyền thực hiện hành động này"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy tài nguyên yêu cầu"),
    CONFLICT(HttpStatus.CONFLICT, "Dữ liệu đã tồn tại hoặc bị xung đột"),
    STATE_INVALID(HttpStatus.CONFLICT, "Trạng thái hiện tại không cho phép thực hiện hành động này"),
    TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "Mã xác thực không hợp lệ hoặc đã hết hạn"),
    SESSION_CLOSED(HttpStatus.BAD_REQUEST, "Buổi điểm danh đã đóng"),
    EXAM_NOT_OPEN(HttpStatus.BAD_REQUEST, "Bài thi chưa mở hoặc đã kết thúc"),
    EXAM_BANNED(HttpStatus.FORBIDDEN, "Sinh viên bị cấm thi do vượt quá số buổi vắng quy định"),
    ALREADY_SUBMITTED(HttpStatus.BAD_REQUEST, "Bài thi đã được nộp trước đó"),
    DEVICE_MISMATCH(HttpStatus.FORBIDDEN, "Thiết bị không trùng khớp với lượt thi ban đầu"),
    DEVICE_NOT_ALLOWED(HttpStatus.FORBIDDEN, "Buổi này yêu cầu dùng điện thoại."),
    EXAM_LATE_ENTRY(HttpStatus.FORBIDDEN, "Đã hết thời gian cho phép vào thi muộn"),
    ENTRY_DENIED(HttpStatus.FORBIDDEN, "Lượt thi đã bị từ chối"),
    TIME_UP(HttpStatus.BAD_REQUEST, "Thời gian làm bài đã kết thúc"),
    MUST_CHANGE_PASSWORD(HttpStatus.FORBIDDEN, "Bắt buộc đổi mật khẩu trước khi tiếp tục"),
    ACCOUNT_TEMP_LOCKED(HttpStatus.valueOf(423), "Tài khoản bị tạm khoá do nhập sai mật khẩu nhiều lần"),
    ACCOUNT_LOCKED(HttpStatus.FORBIDDEN, "Tài khoản đã bị quản trị viên khoá"),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Bạn thao tác quá nhanh, vui lòng thử lại sau"),
    IDENTITY_MISMATCH(HttpStatus.UNPROCESSABLE_ENTITY, "Thông tin không khớp danh sách lớp"),
    JOIN_CODE_INVALID(HttpStatus.NOT_FOUND, "Mã không đúng hoặc phòng đã đóng. Hãy kiểm tra lại với giảng viên."),
    SERVER_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "Hệ thống đang bận, vui lòng thử lại sau"),
    FACE_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "Hệ thống nhận diện đang bận, đang tự thử lại..."),
    FACE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Dịch vụ xác minh khuôn mặt hiện không khả dụng"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Đã xảy ra lỗi hệ thống, vui lòng thử lại sau");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    ErrorCode(HttpStatus httpStatus, String defaultMessage) {
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }
}
