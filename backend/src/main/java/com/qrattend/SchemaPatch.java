package com.qrattend.catalog;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.orm.jpa.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/**
 * Bổ sung cột còn thiếu cho DB cũ TRƯỚC khi Hibernate chạy {@code ddl-auto=validate}.
 * Nhờ vậy máy đã có database từ phiên bản trước chỉ cần chạy app, không phải chạy ALTER thủ công.
 * Kiểm tra bằng information_schema nên chạy được trên cả MySQL 8 và MariaDB; đã có cột thì bỏ qua.
 */
@Slf4j
@Component("schemaPatch")
public class SchemaPatch {

    public SchemaPatch(DataSource dataSource) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        try {
            if (!columnExists(jdbc, "class_group", "status")) {
                jdbc.execute("ALTER TABLE class_group ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'TEACHING' AFTER school_year");
                log.info("Đã thêm cột class_group.status");
            }
            if (!columnExists(jdbc, "class_group", "completed_at")) {
                jdbc.execute("ALTER TABLE class_group ADD COLUMN completed_at DATETIME(3) NULL AFTER status");
                log.info("Đã thêm cột class_group.completed_at");
            }
        } catch (Exception e) {
            log.error("Không cập nhật được cấu trúc bảng class_group: {}", e.getMessage());
        }
    }

    private static boolean columnExists(JdbcTemplate jdbc, String table, String column) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?",
                Integer.class, table, column);
        return n != null && n > 0;
    }

    /** Buộc EntityManagerFactory (Hibernate validate) khởi tạo SAU khi bản vá chạy xong. */
    @Component
    static class DependsOn extends EntityManagerFactoryDependsOnPostProcessor {
        DependsOn() {
            super("schemaPatch");
        }
    }
}
