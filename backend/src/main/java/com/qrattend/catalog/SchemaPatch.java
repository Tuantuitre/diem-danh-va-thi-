package com.qrattend.catalog;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.orm.jpa.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/**
 * Bổ sung cấu trúc còn thiếu cho DB cũ TRƯỚC khi Hibernate chạy {@code ddl-auto=validate}.
 * Nhờ vậy máy đã có database từ phiên bản trước chỉ cần chạy app, không phải chạy ALTER thủ công.
 * Kiểm tra bằng information_schema nên chạy được trên cả MySQL 8 và MariaDB; đã có rồi thì bỏ qua.
 *
 * <p><b>Quy ước (N1, Đợt R):</b> mỗi bản vá nằm trong {@link #run(String, Runnable)} — một {@code try/catch}
 * RIÊNG, lỗi ở bản vá này chỉ được log và <i>không</i> làm mất các bản vá đứng sau. Mọi bản vá phải idempotent
 * (kiểm tra {@code columnExists/tableExists/indexExists} trước khi đổi). Thay đổi cấu trúc thêm vào đây
 * <b>song song</b> với {@code database/schema.sql} và {@code database/SQL-NOTES.md}.
 */
@Slf4j
@Component("schemaPatch")
public class SchemaPatch {

    private final JdbcTemplate jdbc;

    public SchemaPatch(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);

        run("class_group.status", () -> addColumnIfMissing("class_group", "status",
                "VARCHAR(20) NOT NULL DEFAULT 'TEACHING' AFTER school_year"));
        run("class_group.completed_at", () -> addColumnIfMissing("class_group", "completed_at",
                "DATETIME(3) NULL AFTER status"));

        // R1.4c: cờ cộng dồn có thể vượt 100 ký tự → nới attendance_record.flags lên VARCHAR(160)
        run("attendance_record.flags", () -> widenVarcharIfShorter("attendance_record", "flags", 160, "NULL"));
    }

    // ------------------------------------------------------------------ chạy từng bản vá độc lập

    private void run(String name, Runnable patch) {
        try {
            patch.run();
        } catch (Exception e) {
            log.error("[SchemaPatch] Bản vá '{}' thất bại, bỏ qua và chạy tiếp các bản vá sau: {}", name, e.getMessage());
        }
    }

    // ------------------------------------------------------------------ các thao tác dùng chung (idempotent)

    /** Thêm cột nếu chưa có. {@code definition} gồm kiểu + ràng buộc (+ vị trí {@code AFTER ...}). */
    private void addColumnIfMissing(String table, String column, String definition) {
        if (!tableExists(table)) {
            log.warn("[SchemaPatch] Bảng {} chưa tồn tại, bỏ qua thêm cột {} (hãy chạy database/schema.sql)", table, column);
            return;
        }
        if (columnExists(table, column)) {
            return;
        }
        jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        log.info("Đã thêm cột {}.{}", table, column);
    }

    /** Nới VARCHAR lên {@code length} nếu hiện ngắn hơn (không bao giờ thu hẹp). {@code nullability}: "NULL" | "NOT NULL". */
    private void widenVarcharIfShorter(String table, String column, int length, String nullability) {
        if (!tableExists(table) || !columnExists(table, column)) {
            return;
        }
        Integer current = jdbc.queryForObject(
                "SELECT CHARACTER_MAXIMUM_LENGTH FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?",
                Integer.class, table, column);
        if (current != null && current >= length) {
            return;
        }
        jdbc.execute("ALTER TABLE " + table + " MODIFY COLUMN " + column + " VARCHAR(" + length + ") " + nullability);
        log.info("Đã nới cột {}.{} từ VARCHAR({}) lên VARCHAR({})", table, column, current, length);
    }

    /** Chạy {@code CREATE TABLE IF NOT EXISTS ...} nếu bảng chưa có (dùng cho bảng mới của Đợt R). */
    @SuppressWarnings("unused") // sẽ dùng ở R2.2 (active_join_code), R11 (face_*), R11.7 (student_device)
    private void createTableIfMissing(String table, String createDdl) {
        if (tableExists(table)) {
            return;
        }
        jdbc.execute(createDdl);
        log.info("Đã tạo bảng {}", table);
    }

    // ------------------------------------------------------------------ kiểm tra information_schema

    private boolean tableExists(String table) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class, table);
        return n != null && n > 0;
    }

    private boolean columnExists(String table, String column) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?",
                Integer.class, table, column);
        return n != null && n > 0;
    }

    @SuppressWarnings("unused") // sẽ dùng khi thêm index ở R4.10 / R12.2
    private boolean indexExists(String table, String index) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = ? AND index_name = ?",
                Integer.class, table, index);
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
