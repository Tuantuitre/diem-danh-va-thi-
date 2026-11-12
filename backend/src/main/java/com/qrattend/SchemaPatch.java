package com.qrattend;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.orm.jpa.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;

/**
 * Bổ sung cột/bảng còn thiếu cho DB cũ TRƯỚC khi Hibernate chạy {@code ddl-auto=validate}.
 * Nhờ vậy máy đã có database từ phiên bản trước chỉ cần chạy app, không phải chạy ALTER thủ công.
 * Mỗi khối DDL nằm trong try/catch riêng (N1) để một bước lỗi không làm mất các bước sau.
 */
@Slf4j
@Component("schemaPatch")
public class SchemaPatch {

    public SchemaPatch(DataSource dataSource) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        // 0. Tự động khởi tạo database nếu database hoàn toàn mới (chưa có bảng users)
        if (!tableExists(jdbc, "users")) {
            log.info("[SchemaPatch] Database qr_attend_exam chưa có bảng users (DB mới). Bắt đầu tự động tạo schema từ schema.sql...");
            initDatabaseSchema(dataSource);
            log.info("[SchemaPatch] Khởi tạo schema thành công!");
        }

        // Tự động nạp dữ liệu mẫu ban đầu nếu bảng users chưa có tài khoản gv01 (để đảm bảo có tài khoản đăng nhập gv01 / admin)
        if (tableExists(jdbc, "users") && !hasUser(jdbc, "gv01")) {
            log.info("[SchemaPatch] Database chưa có tài khoản giảng viên mẫu gv01. Bắt đầu tự động nạp dữ liệu mẫu từ sample-data.sql...");
            initSampleData(dataSource);
            log.info("[SchemaPatch] Tự động nạp dữ liệu mẫu thành công!");
        }

        // P11.5: class_group.status & completed_at
        runPatch("class_group.status", () -> {
            if (!columnExists(jdbc, "class_group", "status")) {
                jdbc.execute("ALTER TABLE class_group ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'TEACHING' AFTER school_year");
                log.info("Đã thêm cột class_group.status");
            }
            if (!columnExists(jdbc, "class_group", "completed_at")) {
                jdbc.execute("ALTER TABLE class_group ADD COLUMN completed_at DATETIME(3) NULL AFTER status");
                log.info("Đã thêm cột class_group.completed_at");
            }
        });

        // R2.3, R2.5, R3.3: attendance_session new columns
        runPatch("attendance_session.phase_r_columns", () -> {
            if (!columnExists(jdbc, "attendance_session", "qr_rotate_seconds")) {
                jdbc.execute("ALTER TABLE attendance_session ADD COLUMN qr_rotate_seconds INT NOT NULL DEFAULT 30 AFTER join_code");
            }
            if (!columnExists(jdbc, "attendance_session", "allow_manual_code")) {
                jdbc.execute("ALTER TABLE attendance_session ADD COLUMN allow_manual_code TINYINT(1) NOT NULL DEFAULT 1 AFTER qr_rotate_seconds");
            }
            if (!columnExists(jdbc, "attendance_session", "room_label")) {
                jdbc.execute("ALTER TABLE attendance_session ADD COLUMN room_label VARCHAR(80) NULL AFTER allow_manual_code");
            }
            if (!columnExists(jdbc, "attendance_session", "desktop_policy")) {
                jdbc.execute("ALTER TABLE attendance_session ADD COLUMN desktop_policy VARCHAR(10) NOT NULL DEFAULT 'PENDING' AFTER geo_max_accuracy_m");
            }
        });

        // R1.3, R2.3, R3.3, R11.5: exam columns & drop allow_unlisted
        runPatch("exam.phase_r_columns", () -> {
            if (!columnExists(jdbc, "exam", "allow_manual_code")) {
                jdbc.execute("ALTER TABLE exam ADD COLUMN allow_manual_code TINYINT(1) NOT NULL DEFAULT 1 AFTER join_code");
            }
            if (!columnExists(jdbc, "exam", "room_label")) {
                jdbc.execute("ALTER TABLE exam ADD COLUMN room_label VARCHAR(80) NULL AFTER allow_manual_code");
            }
            if (!columnExists(jdbc, "exam", "desktop_policy")) {
                jdbc.execute("ALTER TABLE exam ADD COLUMN desktop_policy VARCHAR(10) NOT NULL DEFAULT 'PENDING' AFTER geo_max_accuracy_m");
            }
            if (!columnExists(jdbc, "exam", "face_recheck_count")) {
                jdbc.execute("ALTER TABLE exam ADD COLUMN face_recheck_count TINYINT NOT NULL DEFAULT 0 AFTER desktop_policy");
            }
        });

        runPatch("exam.drop_allow_unlisted", () -> {
            if (columnExists(jdbc, "exam", "allow_unlisted")) {
                jdbc.execute("ALTER TABLE exam DROP COLUMN allow_unlisted");
                log.info("Đã xoá cột exam.allow_unlisted (R1.3/R1.8)");
            }
        });

        // R1.8: Gỡ vãng lai trên DB cũ (xoá attendance_record vãng lai, giữ exam_attempt, rồi DROP COLUMN is_guest)
        runPatch("walk_in.cleanup_and_drop_is_guest", () -> {
            if (columnExists(jdbc, "attendance_record", "is_guest")) {
                int removed = jdbc.update("DELETE FROM attendance_record WHERE is_guest = 1");
                if (removed > 0) {
                    log.info("Đã xoá {} bản ghi điểm danh vãng lai cũ trước khi gỡ cột (R1.8)", removed);
                }
                jdbc.execute("ALTER TABLE attendance_record DROP COLUMN is_guest");
                log.info("Đã xoá cột attendance_record.is_guest (R1.8)");
            }
            if (columnExists(jdbc, "exam_attempt", "is_guest")) {
                jdbc.execute("ALTER TABLE exam_attempt DROP COLUMN is_guest");
                log.info("Đã xoá cột exam_attempt.is_guest, giữ nguyên dữ liệu bài thi cũ (R1.8)");
            }
        });

        // R1.4, R3.1, R4.1, R11.6: attendance_record columns
        runPatch("attendance_record.phase_r_columns", () -> {
            if (columnExists(jdbc, "attendance_record", "flags")) {
                Integer maxLen = getColumnMaxLength(jdbc, "attendance_record", "flags");
                if (maxLen != null && maxLen < 160) {
                    jdbc.execute("ALTER TABLE attendance_record MODIFY COLUMN flags VARCHAR(160) NULL");
                }
            }
            if (!columnExists(jdbc, "attendance_record", "device_class")) {
                jdbc.execute("ALTER TABLE attendance_record ADD COLUMN device_class VARCHAR(10) NULL AFTER user_agent");
            }
            if (!columnExists(jdbc, "attendance_record", "face_status")) {
                jdbc.execute("ALTER TABLE attendance_record ADD COLUMN face_status VARCHAR(16) NULL AFTER flags");
            }
            if (!columnExists(jdbc, "attendance_record", "face_score")) {
                jdbc.execute("ALTER TABLE attendance_record ADD COLUMN face_score DECIMAL(5,4) NULL AFTER face_status");
            }
            if (!columnExists(jdbc, "attendance_record", "version")) {
                jdbc.execute("ALTER TABLE attendance_record ADD COLUMN version BIGINT NOT NULL DEFAULT 0 AFTER updated_by");
            }
        });

        // R3.1, R4.1, R5.3, R11.6: exam_attempt columns
        runPatch("exam_attempt.phase_r_columns", () -> {
            if (!columnExists(jdbc, "exam_attempt", "device_class")) {
                jdbc.execute("ALTER TABLE exam_attempt ADD COLUMN device_class VARCHAR(10) NULL AFTER user_agent");
            }
            if (!columnExists(jdbc, "exam_attempt", "first_join_ip")) {
                jdbc.execute("ALTER TABLE exam_attempt ADD COLUMN first_join_ip VARCHAR(45) NULL AFTER device_class");
            }
            if (!columnExists(jdbc, "exam_attempt", "first_join_ua")) {
                jdbc.execute("ALTER TABLE exam_attempt ADD COLUMN first_join_ua VARCHAR(255) NULL AFTER first_join_ip");
            }
            if (!columnExists(jdbc, "exam_attempt", "device_changed")) {
                jdbc.execute("ALTER TABLE exam_attempt ADD COLUMN device_changed TINYINT(1) NOT NULL DEFAULT 0 AFTER first_join_ua");
            }
            if (!columnExists(jdbc, "exam_attempt", "face_status")) {
                jdbc.execute("ALTER TABLE exam_attempt ADD COLUMN face_status VARCHAR(16) NULL AFTER geo_override");
            }
            if (!columnExists(jdbc, "exam_attempt", "face_score")) {
                jdbc.execute("ALTER TABLE exam_attempt ADD COLUMN face_score DECIMAL(5,4) NULL AFTER face_status");
            }
            if (!columnExists(jdbc, "exam_attempt", "version")) {
                jdbc.execute("ALTER TABLE exam_attempt ADD COLUMN version BIGINT NOT NULL DEFAULT 0 AFTER grading_status");
            }
        });

        // R6.4: attempt_answer.client_seq
        runPatch("attempt_answer.client_seq", () -> {
            if (!columnExists(jdbc, "attempt_answer", "client_seq")) {
                jdbc.execute("ALTER TABLE attempt_answer ADD COLUMN client_seq BIGINT NOT NULL DEFAULT 0 AFTER answered_at");
            }
        });

        // R2.2: active_join_code table
        runPatch("table.active_join_code", () -> {
            if (!tableExists(jdbc, "active_join_code")) {
                jdbc.execute("""
                        CREATE TABLE IF NOT EXISTS active_join_code (
                          code        CHAR(6)     NOT NULL PRIMARY KEY,
                          kind        VARCHAR(12) NOT NULL,
                          ref_id      BIGINT      NOT NULL,
                          created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                          UNIQUE KEY uq_ajc_ref (kind, ref_id)
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                        """);
            }
        });

        // R11.7 (D7 cập nhật 2026-10-28): student_device table (không có cột status/approved)
        runPatch("table.student_device", () -> {
            if (!tableExists(jdbc, "student_device")) {
                jdbc.execute("""
                        CREATE TABLE IF NOT EXISTS student_device (
                          id            BIGINT AUTO_INCREMENT PRIMARY KEY,
                          student_code  VARCHAR(32) NOT NULL,
                          device_id     VARCHAR(64) NOT NULL,
                          device_class  VARCHAR(16) NOT NULL DEFAULT 'unknown',
                          user_agent    VARCHAR(255) NULL,
                          first_seen_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                          last_seen_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                          note          VARCHAR(255) NULL,
                          UNIQUE KEY uq_student_device_code_dev (student_code, device_id),
                          KEY ix_sd_device (device_id)
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                        """);
            } else {
                if (!columnExists(jdbc, "student_device", "device_class")) {
                    jdbc.execute("DROP TABLE student_device");
                    jdbc.execute("""
                            CREATE TABLE student_device (
                              id            BIGINT AUTO_INCREMENT PRIMARY KEY,
                              student_code  VARCHAR(32) NOT NULL,
                              device_id     VARCHAR(64) NOT NULL,
                              device_class  VARCHAR(16) NOT NULL DEFAULT 'unknown',
                              user_agent    VARCHAR(255) NULL,
                              first_seen_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                              last_seen_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                              note          VARCHAR(255) NULL,
                              UNIQUE KEY uq_student_device_code_dev (student_code, device_id),
                              KEY ix_sd_device (device_id)
                            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                            """);
                } else {
                    if (columnExists(jdbc, "student_device", "status")) {
                        jdbc.execute("ALTER TABLE student_device DROP COLUMN status");
                    }
                    if (columnExists(jdbc, "student_device", "approved")) {
                        jdbc.execute("ALTER TABLE student_device DROP COLUMN approved");
                    }
                    if (columnExists(jdbc, "student_device", "approved_by")) {
                        jdbc.execute("ALTER TABLE student_device DROP COLUMN approved_by");
                    }
                    if (columnExists(jdbc, "student_device", "approved_at")) {
                        jdbc.execute("ALTER TABLE student_device DROP COLUMN approved_at");
                    }
                }
            }
        });

        // R11.1: face_profile table
        runPatch("table.face_profile", () -> {
            if (!tableExists(jdbc, "face_profile")) {
                jdbc.execute("""
                        CREATE TABLE IF NOT EXISTS face_profile (
                          id              BIGINT AUTO_INCREMENT PRIMARY KEY,
                          student_code    VARCHAR(32)  NOT NULL UNIQUE,
                          template_enc    VARBINARY(2500) NOT NULL,
                          ref_image_enc   VARCHAR(255) NULL,
                          enrolled_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                          enrolled_source VARCHAR(32)  NOT NULL DEFAULT 'FIRST_ATTENDANCE',
                          reset_by        BIGINT       NULL,
                          reset_at        DATETIME(3)  NULL
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                        """);
            } else if (!columnExists(jdbc, "face_profile", "enrolled_source")) {
                jdbc.execute("DROP TABLE face_profile");
                jdbc.execute("""
                        CREATE TABLE face_profile (
                          id              BIGINT AUTO_INCREMENT PRIMARY KEY,
                          student_code    VARCHAR(32)  NOT NULL UNIQUE,
                          template_enc    VARBINARY(2500) NOT NULL,
                          ref_image_enc   VARCHAR(255) NULL,
                          enrolled_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                          enrolled_source VARCHAR(32)  NOT NULL DEFAULT 'FIRST_ATTENDANCE',
                          reset_by        BIGINT       NULL,
                          reset_at        DATETIME(3)  NULL
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                        """);
            }
        });

        // R11.5: face_check table
        runPatch("table.face_check", () -> {
            if (!tableExists(jdbc, "face_check")) {
                jdbc.execute("""
                        CREATE TABLE IF NOT EXISTS face_check (
                          id              BIGINT AUTO_INCREMENT PRIMARY KEY,
                          kind            VARCHAR(16) NOT NULL,
                          ref_id          BIGINT      NOT NULL,
                          student_code    VARCHAR(32) NOT NULL,
                          status          VARCHAR(16) NOT NULL,
                          score           DECIMAL(5,4) NULL,
                          reason          VARCHAR(64) NULL,
                          override_by     BIGINT      NULL,
                          override_action VARCHAR(16) NULL,
                          override_note   VARCHAR(255) NULL,
                          checked_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                          KEY ix_fc_ref (kind, ref_id, student_code)
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                        """);
            } else if (!columnExists(jdbc, "face_check", "checked_at")) {
                jdbc.execute("DROP TABLE face_check");
                jdbc.execute("""
                        CREATE TABLE face_check (
                          id              BIGINT AUTO_INCREMENT PRIMARY KEY,
                          kind            VARCHAR(16) NOT NULL,
                          ref_id          BIGINT      NOT NULL,
                          student_code    VARCHAR(32) NOT NULL,
                          status          VARCHAR(16) NOT NULL,
                          score           DECIMAL(5,4) NULL,
                          reason          VARCHAR(64) NULL,
                          override_by     BIGINT      NULL,
                          override_action VARCHAR(16) NULL,
                          override_note   VARCHAR(255) NULL,
                          checked_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                          KEY ix_fc_ref (kind, ref_id, student_code)
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                        """);
            }
        });

        // R11.9: face_exemption table
        runPatch("table.face_exemption", () -> {
            if (!tableExists(jdbc, "face_exemption")) {
                jdbc.execute("""
                        CREATE TABLE IF NOT EXISTS face_exemption (
                          id                BIGINT AUTO_INCREMENT PRIMARY KEY,
                          student_code      VARCHAR(32) NOT NULL,
                          course_section_id BIGINT      NOT NULL,
                          scope             VARCHAR(16) NOT NULL DEFAULT 'SEMESTER',
                          expires_at        DATETIME(3) NULL,
                          reason            VARCHAR(255) NOT NULL,
                          created_by        BIGINT      NOT NULL,
                          created_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                          UNIQUE KEY uq_face_exemption (student_code, course_section_id)
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                        """);
            } else if (!columnExists(jdbc, "face_exemption", "course_section_id")) {
                jdbc.execute("DROP TABLE face_exemption");
                jdbc.execute("""
                        CREATE TABLE face_exemption (
                          id                BIGINT AUTO_INCREMENT PRIMARY KEY,
                          student_code      VARCHAR(32) NOT NULL,
                          course_section_id BIGINT      NOT NULL,
                          scope             VARCHAR(16) NOT NULL DEFAULT 'SEMESTER',
                          expires_at        DATETIME(3) NULL,
                          reason            VARCHAR(255) NOT NULL,
                          created_by        BIGINT      NOT NULL,
                          created_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                          UNIQUE KEY uq_face_exemption (student_code, course_section_id)
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                        """);
            }
        });

        // S11: student.cohort (Khóa tuyển sinh: K18 -> 18, 1..99)
        runPatch("student.cohort", () -> {
            if (!columnExists(jdbc, "student", "cohort")) {
                jdbc.execute("ALTER TABLE student ADD COLUMN cohort SMALLINT NULL AFTER full_name");
                log.info("Đã thêm cột student.cohort");
            }
        });
    }

    public static boolean hasUser(JdbcTemplate jdbc, String username) {
        try {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE username = ?", Integer.class, username);
            return count != null && count > 0;
        } catch (Exception e) {
            return false;
        }
    }

    public static int countUsers(JdbcTemplate jdbc) {
        try {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
            return count != null ? count : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private void initDatabaseSchema(DataSource dataSource) {
        executeSqlResource(dataSource, "db/schema.sql", "database/schema.sql");
    }

    private void initSampleData(DataSource dataSource) {
        executeSqlResource(dataSource, "db/sample-data.sql", "database/sample-data.sql");
    }

    private void executeSqlResource(DataSource dataSource, String classpathLocation, String fallbackFileLocation) {
        Resource resource = new ClassPathResource(classpathLocation);
        if (!resource.exists()) {
            resource = new FileSystemResource(fallbackFileLocation);
            if (!resource.exists()) {
                resource = new FileSystemResource("../" + fallbackFileLocation);
            }
        }

        if (!resource.exists()) {
            log.warn("[SchemaPatch] Không tìm thấy file SQL tại {} hoặc {}", classpathLocation, fallbackFileLocation);
            return;
        }

        try (Connection conn = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(conn,
                    new EncodedResource(resource, StandardCharsets.UTF_8),
                    true,
                    true,
                    ScriptUtils.DEFAULT_COMMENT_PREFIX,
                    ScriptUtils.DEFAULT_STATEMENT_SEPARATOR,
                    ScriptUtils.DEFAULT_BLOCK_COMMENT_START_DELIMITER,
                    ScriptUtils.DEFAULT_BLOCK_COMMENT_END_DELIMITER);
        } catch (Exception e) {
            log.error("[SchemaPatch] Lỗi khi thực thi SQL script {}: {}", resource.getDescription(), e.getMessage(), e);
        }
    }

    private static void runPatch(String name, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            log.error("Không cập nhật được cấu trúc DB [{}]: {}", name, e.getMessage());
        }
    }

    public static boolean tableExists(JdbcTemplate jdbc, String table) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class, table);
        return n != null && n > 0;
    }

    public static boolean columnExists(JdbcTemplate jdbc, String table, String column) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?",
                Integer.class, table, column);
        return n != null && n > 0;
    }

    public static boolean indexExists(JdbcTemplate jdbc, String table, String indexName) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = ? AND index_name = ?",
                Integer.class, table, indexName);
        return n != null && n > 0;
    }

    private static Integer getColumnMaxLength(JdbcTemplate jdbc, String table, String column) {
        return jdbc.queryForObject(
                "SELECT CHARACTER_MAXIMUM_LENGTH FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?",
                Integer.class, table, column);
    }

    /** Buộc EntityManagerFactory (Hibernate validate) khởi tạo SAU khi bản vá chạy xong. */
    @Component
    static class DependsOn extends EntityManagerFactoryDependsOnPostProcessor {
        DependsOn() {
            super("schemaPatch");
        }
    }
}
