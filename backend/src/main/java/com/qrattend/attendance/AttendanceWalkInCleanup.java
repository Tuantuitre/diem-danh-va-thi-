package com.qrattend.attendance;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Điểm danh QR không còn chức năng "sinh viên vãng lai" (ngoài danh sách lớp).
 * Mỗi lần khởi động xoá nốt các bản ghi vãng lai còn sót từ dữ liệu cũ; khi không còn gì thì không làm gì cả.
 * (Phần thi/exam có cơ chế riêng và KHÔNG bị ảnh hưởng.)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AttendanceWalkInCleanup implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        try {
            int removed = jdbc.update("DELETE FROM attendance_record WHERE is_guest = 1");
            if (removed > 0) {
                log.info("Đã xoá {} bản ghi điểm danh vãng lai cũ", removed);
            }
        } catch (Exception e) {
            log.warn("Không dọn được bản ghi điểm danh vãng lai cũ: {}", e.getMessage());
        }
    }
}
