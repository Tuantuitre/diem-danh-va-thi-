package com.qrattend.catalog;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Kho lưu "khoa đang dạy" BỔ SUNG của giảng viên (bảng {@code teacher_faculty}).
 *
 * <p>Khoa CHÍNH của giảng viên vẫn là {@code users.faculty_id} (do quản trị viên gán). Bảng này chỉ chứa
 * các khoa dạy thêm (ví dụ giảng viên môn đại cương dạy nhiều khoa).
 *
 * <p>Dùng {@link JdbcTemplate} thay vì entity JPA và tự {@code CREATE TABLE IF NOT EXISTS} lúc khởi động,
 * nên máy đã có sẵn database cũ KHÔNG cần chạy thêm SQL thủ công và {@code ddl-auto=validate} không bị vỡ.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class TeachingFacultyRepository {

    private final JdbcTemplate jdbc;

    @PostConstruct
    void ensureTable() {
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS teacher_faculty ("
                    + "user_id BIGINT NOT NULL, "
                    + "faculty_id BIGINT NOT NULL, "
                    + "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                    + "PRIMARY KEY (user_id, faculty_id), "
                    + "KEY ix_tf_faculty (faculty_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        } catch (Exception e) {
            // Không làm hỏng việc khởi động; chức năng "khoa đang dạy bổ sung" sẽ báo lỗi khi dùng.
            log.error("Không tạo được bảng teacher_faculty: {}", e.getMessage());
        }
    }

    public List<Long> findExtraFacultyIds(Long userId) {
        return jdbc.queryForList(
                "SELECT faculty_id FROM teacher_faculty WHERE user_id = ? ORDER BY created_at, faculty_id",
                Long.class, userId);
    }

    public boolean exists(Long userId, Long facultyId) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM teacher_faculty WHERE user_id = ? AND faculty_id = ?",
                Integer.class, userId, facultyId);
        return n != null && n > 0;
    }

    public void add(Long userId, Long facultyId) {
        jdbc.update("INSERT IGNORE INTO teacher_faculty (user_id, faculty_id) VALUES (?, ?)", userId, facultyId);
    }

    public void remove(Long userId, Long facultyId) {
        jdbc.update("DELETE FROM teacher_faculty WHERE user_id = ? AND faculty_id = ?", userId, facultyId);
    }

    public void deleteByFacultyId(Long facultyId) {
        jdbc.update("DELETE FROM teacher_faculty WHERE faculty_id = ?", facultyId);
    }
}
