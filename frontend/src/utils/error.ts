/**
 * Error description and formatting helper (S6)
 * Analyzes API / Network / Validation errors and returns clear, actionable messages
 */

export interface DescribedError {
  message: string;
  hint: string;
  code: string;
  errorId?: string;
  status?: number;
  formatted: string;
}

export function describeError(err: any, context?: string): DescribedError {
  // If input is a raw string
  if (typeof err === 'string') {
    const msg = context ? `[${context}] ${err}` : err;
    return {
      message: msg,
      hint: 'Vui lòng kiểm tra lại thao tác hoặc liên hệ Quản trị viên.',
      code: 'APP_ERROR',
      formatted: msg,
    };
  }

  const status = err?.status || err?.response?.status;
  const rawCode = err?.code || err?.response?.data?.code;
  const rawMessage = err?.message || err?.response?.data?.message;
  const errorId = err?.errorId || err?.response?.data?.errorId || err?.extra?.errorId;
  const serverHint = err?.hint || err?.response?.data?.hint;

  let code = rawCode || 'UNKNOWN_ERROR';
  let message = rawMessage || '';
  let hint = serverHint || '';

  // 1. Detect completely offline
  if (typeof navigator !== 'undefined' && !navigator.onLine) {
    code = 'OFFLINE';
    message = 'Mất kết nối Internet hoàn toàn.';
    hint = 'Vui lòng kiểm tra lại kết nối Wifi hoặc dữ liệu mạng di động (4G) trên thiết bị.';
  }
  // 2. Detect timeout / network aborted
  else if (code === 'TIMEOUT' || code === 'ECONNABORTED' || rawMessage?.toLowerCase().includes('timeout')) {
    code = 'TIMEOUT';
    message = 'Quá thời gian phản hồi từ máy chủ (Timeout).';
    hint = 'Đường truyền mạng chập chờn hoặc máy chủ đang xử lý tác vụ nặng. Vui lòng bấm Thử lại.';
  }
  // 3. HTTP 401 Unauthorized
  else if (status === 401) {
    code = code !== 'UNKNOWN_ERROR' ? code : 'UNAUTHORIZED';
    message = message || 'Phiên làm việc đã hết hạn hoặc chưa đăng nhập.';
    hint = hint || 'Vui lòng đăng nhập lại để tiếp tục sử dụng hệ thống.';
  }
  // 4. HTTP 403 Forbidden
  else if (status === 403) {
    code = code !== 'UNKNOWN_ERROR' ? code : 'FORBIDDEN';
    message = message || 'Bạn không có quyền thực hiện chức năng này.';
    hint = hint || 'Vui lòng liên hệ Giám thị hoặc Quản trị viên nếu cần cấp quyền truy cập.';
  }
  // 5. HTTP 404 Not Found
  else if (status === 404) {
    code = code !== 'UNKNOWN_ERROR' ? code : 'NOT_FOUND';
    message = message || 'Không tìm thấy dữ liệu hoặc tài nguyên yêu cầu.';
    hint = hint || 'Vui lòng kiểm tra lại mã phòng hoặc đường dẫn vừa truy cập.';
  }
  // 6. HTTP 409 Conflict / State Invalid
  else if (status === 409) {
    code = code !== 'UNKNOWN_ERROR' ? code : 'CONFLICT';
    message = message || 'Dữ liệu bị xung đột hoặc trạng thái bài thi/buổi điểm danh không hợp lệ.';
    hint = hint || 'Dữ liệu có thể đã được cập nhật bởi một thao tác khác. Vui lòng làm mới trang.';
  }
  // 7. HTTP 413 Payload Too Large
  else if (status === 413) {
    code = code !== 'UNKNOWN_ERROR' ? code : 'PAYLOAD_TOO_LARGE';
    message = message || 'File tải lên vượt quá dung lượng tối đa cho phép.';
    hint = hint || 'Vui lòng chọn file có kích thước nhỏ hơn giới hạn của hệ thống.';
  }
  // 8. HTTP 422 Unprocessable Entity
  else if (status === 422) {
    code = code !== 'UNKNOWN_ERROR' ? code : 'IDENTITY_MISMATCH';
    message = message || 'Thông tin dữ liệu gửi lên không đúng định dạng đối chiếu.';
    hint = hint || 'Vui lòng kiểm tra lại Họ tên và Mã số sinh viên chính xác theo danh sách lớp.';
  }
  // 9. HTTP 429 Rate Limited
  else if (status === 429) {
    code = code !== 'UNKNOWN_ERROR' ? code : 'RATE_LIMITED';
    message = message || 'Thao tác quá nhanh! Hệ thống đang tạm thời giới hạn tần suất yêu cầu.';
    const retryAfter = err?.extra?.retryAfterSeconds;
    hint = retryAfter ? `Vui lòng đợi ${retryAfter} giây rồi thử lại.` : 'Vui lòng đợi vài giây rồi bấm thử lại.';
  }
  // 10. HTTP 5xx Server Errors
  else if (status >= 500) {
    code = code !== 'UNKNOWN_ERROR' ? code : 'SERVER_ERROR';
    message = message || 'Máy chủ gặp sự cố trong quá trình xử lý.';
    if (errorId) {
      hint = hint || `Mã vết lỗi (Error ID): [${errorId}]. Hãy sao chép mã này và báo cho Giám thị / Quản trị viên.`;
    } else {
      hint = hint || 'Vui lòng thử lại sau giây lát hoặc báo cho Quản trị viên hệ thống.';
    }
  }
  // 11. Generic fallback
  else if (!message) {
    message = 'Đã xảy ra lỗi không xác định.';
    hint = hint || 'Vui lòng tải lại trang hoặc thử lại sau.';
  }

  // Prepend context if given
  const fullMessage = context ? `[${context}] ${message}` : message;
  const formatted = errorId
    ? `${fullMessage} (Mã lỗi: ${code}, Vết: ${errorId}). ${hint}`
    : `${fullMessage} (Mã: ${code}). ${hint}`;

  return {
    message: fullMessage,
    hint,
    code,
    errorId,
    status,
    formatted,
  };
}
