-- =====================================================================
-- sample-data.sql — CHỈ DỮ LIỆU MẪU (INSERT). KHÔNG chứa cấu trúc.
-- Chạy SAU schema.sql. Chạy lại nhiều lần vẫn an toàn (idempotent).
-- Không gõ cứng id: mọi khoá ngoại được tra theo mã (code / username).
-- Mật khẩu tất cả tài khoản mẫu: 123456 (BCrypt)
-- =====================================================================
SET NAMES utf8mb4;
USE qr_attend_exam;

-- 1) Khoa (PHẢI chạy trước users / lớp / môn) ------------------------
INSERT INTO faculty (code, name)
VALUES ('CNTT', 'Công nghệ thông tin')
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- 2) Tài khoản --------------------------------------------------------
-- Chạy lại file này sẽ mở khoá + đặt lại bộ đếm đăng nhập sai (tiện test khoá tài khoản).
INSERT INTO users (username, password_hash, full_name, role, faculty_id, status, must_change_password)
VALUES ('admin', '$2a$10$xdCqIIM4mXRb4MUd9vYUOeJRh8GRROeOxxBXU4h7BLjHtaXf7eXDK',
        'Quản trị viên', 'ADMIN', NULL, 'ACTIVE', 0)
ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), status = 'ACTIVE',
  failed_login_count = 0, lock_level = 0, locked_until = NULL;

INSERT INTO users (username, password_hash, full_name, role, faculty_id, status, must_change_password)
VALUES ('gv01', '$2a$10$xdCqIIM4mXRb4MUd9vYUOeJRh8GRROeOxxBXU4h7BLjHtaXf7eXDK',
        'Giảng viên 01', 'TEACHER', (SELECT id FROM faculty WHERE code = 'CNTT'), 'ACTIVE', 0)
ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), status = 'ACTIVE',
  failed_login_count = 0, lock_level = 0, locked_until = NULL;

-- Giảng viên thứ 2: test phân quyền sở hữu dữ liệu (GV này không được thấy dữ liệu của gv01)
INSERT INTO users (username, password_hash, full_name, role, faculty_id, status, must_change_password)
VALUES ('gv02', '$2a$10$xdCqIIM4mXRb4MUd9vYUOeJRh8GRROeOxxBXU4h7BLjHtaXf7eXDK',
        'Giảng viên 02', 'TEACHER', (SELECT id FROM faculty WHERE code = 'CNTT'), 'ACTIVE', 0)
ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), status = 'ACTIVE',
  failed_login_count = 0, lock_level = 0, locked_until = NULL;

-- Tài khoản mới: bị bắt đổi mật khẩu lần đầu (test must_change_password)
INSERT INTO users (username, password_hash, full_name, role, faculty_id, status, must_change_password)
VALUES ('gv_new', '$2a$10$xdCqIIM4mXRb4MUd9vYUOeJRh8GRROeOxxBXU4h7BLjHtaXf7eXDK',
        'Giảng viên mới', 'TEACHER', (SELECT id FROM faculty WHERE code = 'CNTT'), 'ACTIVE', 1)
ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), status = 'ACTIVE',
  must_change_password = 1, failed_login_count = 0, lock_level = 0, locked_until = NULL;

-- Tài khoản bị admin khoá (test ACCOUNT_LOCKED / mở khoá)
INSERT INTO users (username, password_hash, full_name, role, faculty_id, status, must_change_password)
VALUES ('gv_locked', '$2a$10$xdCqIIM4mXRb4MUd9vYUOeJRh8GRROeOxxBXU4h7BLjHtaXf7eXDK',
        'Giảng viên bị khoá', 'TEACHER', (SELECT id FROM faculty WHERE code = 'CNTT'), 'LOCKED', 0)
ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), status = 'LOCKED';

-- 3) Lớp --------------------------------------------------------------
INSERT INTO class_group (code, name, faculty_id, school_year)
VALUES ('CNTT-K18A', 'CNTT K18A', (SELECT id FROM faculty WHERE code = 'CNTT'), '2023-2027')
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- 4) Môn (3 tín = 15 buổi; 2 tín = 10 buổi) ---------------------------
INSERT INTO subject (code, name, credits, total_sessions, faculty_id)
VALUES ('IT3242', 'Công nghệ Java', 3, 15, (SELECT id FROM faculty WHERE code = 'CNTT'))
ON DUPLICATE KEY UPDATE name = VALUES(name), credits = VALUES(credits), total_sessions = VALUES(total_sessions);

INSERT INTO subject (code, name, credits, total_sessions, faculty_id)
VALUES ('IT3080', 'Mạng máy tính', 2, 10, (SELECT id FROM faculty WHERE code = 'CNTT'))
ON DUPLICATE KEY UPDATE name = VALUES(name), credits = VALUES(credits), total_sessions = VALUES(total_sessions);

-- 5) Sinh viên + gán vào lớp ------------------------------------------
INSERT INTO student (student_code, full_name) VALUES
  ('20230001', 'Nguyễn Văn An'),
  ('20230002', 'Trần Thị Bình'),
  ('20230003', 'Lê Minh Châu'),
  ('20230004', 'Phạm Quốc Dũng'),
  ('20230005', 'Hoàng Thị Hà'),
  ('20230006', 'Vũ Đức Huy'),
  ('20230007', 'Đặng Thu Hương'),
  ('20230008', 'Bùi Quang Khải'),
  ('20230009', 'Ngô Thị Lan'),
  ('20230010', 'Đỗ Hoàng Nam')
ON DUPLICATE KEY UPDATE full_name = VALUES(full_name);

INSERT IGNORE INTO class_student (class_id, student_id)
SELECT c.id, s.id
FROM class_group c
JOIN student s ON s.student_code BETWEEN '20230001' AND '20230010'
WHERE c.code = 'CNTT-K18A';

-- 6) Lớp học phần (môn × lớp × giảng viên × học kỳ) --------------------
-- gv01 dạy Công nghệ Java (15 buổi, nghỉ tối đa 20% => 3 buổi)
INSERT IGNORE INTO course_section (subject_id, class_id, teacher_id, term, total_sessions, max_absent_percent)
SELECT sub.id, c.id, u.id, '2026-2027-K1-D1', 15, 20.00
FROM subject sub, class_group c, users u
WHERE sub.code = 'IT3242' AND c.code = 'CNTT-K18A' AND u.username = 'gv01';

-- gv02 dạy Mạng máy tính (10 buổi, nghỉ tối đa 20% => 2 buổi)
INSERT IGNORE INTO course_section (subject_id, class_id, teacher_id, term, total_sessions, max_absent_percent)
SELECT sub.id, c.id, u.id, '2026-2027-K1-D1', 10, 20.00
FROM subject sub, class_group c, users u
WHERE sub.code = 'IT3080' AND c.code = 'CNTT-K18A' AND u.username = 'gv02';

-- Vị trí điểm danh KHÔNG lưu ở lớp học phần: giảng viên tự đặt GPS cho từng buổi trong "Vào phòng".

-- (Các bảng điểm danh / bài thi / lượt thi / sự kiện do ứng dụng sinh ra.)

-- ---------------------------------------------------------------------
-- Kiểm tra nhanh sau khi chạy (mong đợi: 5 users, 1 khoa, 1 lớp, 2 môn, 10 SV, 10 SV trong lớp, 2 lớp học phần)
-- ---------------------------------------------------------------------
SELECT username, role, status, must_change_password, faculty_id FROM users ORDER BY id;
SELECT (SELECT COUNT(*) FROM faculty)        AS faculty,
       (SELECT COUNT(*) FROM class_group)    AS classes,
       (SELECT COUNT(*) FROM subject)        AS subjects,
       (SELECT COUNT(*) FROM student)        AS students,
       (SELECT COUNT(*) FROM class_student)  AS roster,
       (SELECT COUNT(*) FROM course_section) AS sections;
