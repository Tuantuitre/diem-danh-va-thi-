-- =====================================================================
-- sample-data.sql — DỮ LIỆU MẪU ĐẦY ĐỦ CHO TẤT CẢ CHỨC NĂNG HỆ THỐNG
-- Chạy SAU schema.sql. Chạy lại nhiều lần vẫn an toàn (idempotent).
-- Mật khẩu tất cả tài khoản: 123456 (BCrypt)
--
-- TÀI KHOẢN MẪU CHÍNH:
--   1. Giảng viên 01 : username = gv01     | pass = 123456 (Dạy môn IT3242 Công nghệ Java)
--   2. Giảng viên 02 : username = gv02     | pass = 123456 (Dạy môn IT3080 Mạng máy tính)
--   3. Quản trị viên : username = admin    | pass = 123456
--   4. Quản lý khoa  : username = qlcntt   | pass = 123456 (Khoa CNTT)
--
-- SINH VIÊN MẪU CHÍNH:
--   - Họ và tên: Lê Anh Tuấn
--   - Mã sinh viên (MSSV): 20231243
--   - Email: 20231243@eaut.edu.vn
--   - Khóa: 18 (K18)
--   - Lớp: CNTT-K18A
--   - Đang học môn kỳ hiện tại: IT3242 - Công nghệ Java (GV: gv01)
--
-- DỮ LIỆU ĐANG MỞ ĐỂ TEST NGAY:
--   - Điểm danh đang MỞ: Buổi 6 môn IT3242 (Mã: 123456, URL: /a/attend-open-test-token-123)
--   - Bài thi đang MỞ : Kiểm tra giữa kỳ Java (Mã: 654321, URL: /e/exam-open-test-token-123)
-- =====================================================================

SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
USE qr_attend_exam;
SET FOREIGN_KEY_CHECKS = 0;

SET @pw = '$2a$10$xdCqIIM4mXRb4MUd9vYUOeJRh8GRROeOxxBXU4h7BLjHtaXf7eXDK';

-- =====================================================================
-- 1) Khoa (Faculties)
-- =====================================================================
INSERT INTO faculty (code, name) VALUES
  ('CNTT',      'Công nghệ thông tin'),
  ('QTKD',      'Quản trị kinh doanh'),
  ('KETOAN',    'Kế toán - Kiểm toán'),
  ('NGOAINGU',  'Ngoại ngữ'),
  ('DTVT',      'Điện tử - Viễn thông')
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- =====================================================================
-- 2) Tài khoản người dùng (Users)
-- =====================================================================
INSERT INTO users (username, password_hash, full_name, role, faculty_id, status, must_change_password)
SELECT v.u, @pw, v.n, v.r, f.id, 'ACTIVE', 0
FROM (
  SELECT 'admin'      u, 'Quản trị viên hệ thống'    n, 'ADMIN'   r, NULL       fc
  UNION ALL SELECT 'qlcntt',    'Quản lý khoa CNTT',          'MANAGER', 'CNTT'
  UNION ALL SELECT 'qlqtkd',    'Quản lý khoa QTKD',          'MANAGER', 'QTKD'
  UNION ALL SELECT 'qlketoan',  'Quản lý khoa Kế toán',       'MANAGER', 'KETOAN'
  UNION ALL SELECT 'qlngoaingu','Quản lý khoa Ngoại ngữ',     'MANAGER', 'NGOAINGU'
  UNION ALL SELECT 'qldtvt',    'Quản lý khoa ĐTVT',          'MANAGER', 'DTVT'
  UNION ALL SELECT 'gv01',      'Giảng viên 01',              'TEACHER', 'CNTT'
  UNION ALL SELECT 'gv02',      'Giảng viên 02',              'TEACHER', 'CNTT'
  UNION ALL SELECT 'gv03',      'Giảng viên 03',              'TEACHER', 'CNTT'
  UNION ALL SELECT 'gv_qtkd01', 'Giảng viên QTKD 01',         'TEACHER', 'QTKD'
  UNION ALL SELECT 'gv_qtkd02', 'Giảng viên QTKD 02',         'TEACHER', 'QTKD'
  UNION ALL SELECT 'gv_kt01',   'Giảng viên Kế toán 01',      'TEACHER', 'KETOAN'
  UNION ALL SELECT 'gv_nn01',   'Giảng viên Ngoại ngữ 01',    'TEACHER', 'NGOAINGU'
  UNION ALL SELECT 'gv_dtvt01', 'Giảng viên ĐTVT 01',         'TEACHER', 'DTVT'
) v
LEFT JOIN faculty f ON f.code = v.fc
ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), full_name = VALUES(full_name),
  role = VALUES(role), faculty_id = VALUES(faculty_id), status = 'ACTIVE',
  failed_login_count = 0, lock_level = 0, locked_until = NULL;

-- Tài khoản test must_change_password
INSERT INTO users (username, password_hash, full_name, role, faculty_id, status, must_change_password)
VALUES ('gv_new', @pw, 'Giảng viên mới (đổi mk lần đầu)', 'TEACHER', (SELECT id FROM faculty WHERE code = 'CNTT'), 'ACTIVE', 1)
ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), status = 'ACTIVE', must_change_password = 1;

-- Tài khoản test bị khoá
INSERT INTO users (username, password_hash, full_name, role, faculty_id, status, must_change_password)
VALUES ('gv_locked', @pw, 'Giảng viên bị khoá', 'TEACHER', (SELECT id FROM faculty WHERE code = 'CNTT'), 'LOCKED', 0)
ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), status = 'LOCKED';

-- Khoa giảng dạy bổ sung
INSERT IGNORE INTO teacher_faculty (user_id, faculty_id)
SELECT u.id, f.id FROM users u, faculty f WHERE u.username = 'gv01' AND f.code = 'CNTT';

INSERT IGNORE INTO teacher_faculty (user_id, faculty_id)
SELECT u.id, f.id FROM users u, faculty f WHERE u.username = 'gv02' AND f.code = 'CNTT';

INSERT IGNORE INTO teacher_faculty (user_id, faculty_id)
SELECT u.id, f.id FROM users u, faculty f WHERE u.username = 'gv_qtkd01' AND f.code = 'KETOAN';

-- =====================================================================
-- 3) Lớp sinh hoạt (Class Groups)
-- =====================================================================
INSERT INTO class_group (code, name, faculty_id, school_year)
SELECT v.c, v.n, f.id, v.y
FROM (
  SELECT 'CNTT-K18A' c, 'CNTT K18A' n, 'CNTT' fc, '2023-2027' y
  UNION ALL SELECT 'QTKD-K18A',   'QTKD K18A',      'QTKD',     '2023-2027'
  UNION ALL SELECT 'KETOAN-K18A', 'Kế toán K18A',   'KETOAN',   '2023-2027'
  UNION ALL SELECT 'NN-K18A',     'Ngoại ngữ K18A', 'NGOAINGU', '2023-2027'
  UNION ALL SELECT 'DTVT-K18A',   'ĐTVT K18A',      'DTVT',     '2023-2027'
) v JOIN faculty f ON f.code = v.fc
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- Lớp đã hoàn thành (khoá cũ - test COMPLETED)
INSERT INTO class_group (code, name, faculty_id, school_year, status, completed_at)
VALUES ('CNTT-K17A', 'CNTT K17A', (SELECT id FROM faculty WHERE code = 'CNTT'), '2022-2026', 'COMPLETED', '2026-07-15 00:00:00')
ON DUPLICATE KEY UPDATE name = VALUES(name), status = 'COMPLETED', completed_at = VALUES(completed_at);

-- =====================================================================
-- 4) Môn học (Subjects)
-- =====================================================================
INSERT INTO subject (code, name, credits, total_sessions, faculty_id)
SELECT v.c, v.n, v.cr, v.cr * 5, f.id
FROM (
  SELECT 'IT3242' c, 'Công nghệ Java' n,             3 cr, 'CNTT' fc
  UNION ALL SELECT 'IT3080', 'Mạng máy tính',            2, 'CNTT'
  UNION ALL SELECT 'IT3090', 'Cơ sở dữ liệu',            3, 'CNTT'
  UNION ALL SELECT 'IT3100', 'Lập trình hướng đối tượng',2, 'CNTT'
  UNION ALL SELECT 'BA2010', 'Quản trị học',             3, 'QTKD'
  UNION ALL SELECT 'BA2020', 'Marketing căn bản',        3, 'QTKD'
  UNION ALL SELECT 'AC2010', 'Nguyên lý kế toán',        3, 'KETOAN'
  UNION ALL SELECT 'FL1010', 'Tiếng Anh 1',              3, 'NGOAINGU'
  UNION ALL SELECT 'ET2010', 'Điện tử số',               3, 'DTVT'
) v JOIN faculty f ON f.code = v.fc
ON DUPLICATE KEY UPDATE name = VALUES(name), credits = VALUES(credits), total_sessions = VALUES(total_sessions);

-- =====================================================================
-- 5) Sinh viên (Students) & Gán vào lớp
-- =====================================================================
-- Sinh viên Lê Anh Tuấn (Yêu cầu trọng tâm)
INSERT INTO student (student_code, full_name, email, cohort)
VALUES ('20231243', 'Lê Anh Tuấn', '20231243@eaut.edu.vn', 18)
ON DUPLICATE KEY UPDATE full_name = VALUES(full_name), email = VALUES(email), cohort = VALUES(cohort);

-- Các sinh viên khác
INSERT INTO student (student_code, full_name, email, cohort) VALUES
  ('20230001', 'Nguyễn Văn An',   'an.nv@eaut.edu.vn',   18),
  ('20230002', 'Trần Thị Bình',   'binh.tt@eaut.edu.vn', 18),
  ('20230003', 'Lê Minh Châu',    'chau.lm@eaut.edu.vn', 18),
  ('20230004', 'Phạm Quốc Dũng',  'dung.pq@eaut.edu.vn', 18),
  ('20230005', 'Hoàng Thị Hà',    'ha.ht@eaut.edu.vn',   18),
  ('20230006', 'Vũ Đức Huy',      'huy.vd@eaut.edu.vn',  18),
  ('20230007', 'Đặng Thu Hương',  'huong.dt@eaut.edu.vn',18),
  ('20230008', 'Bùi Quang Khải',  'khai.bq@eaut.edu.vn', 18),
  ('20230009', 'Ngô Thị Lan',     'lan.nt@eaut.edu.vn',  18),
  ('20230010', 'Đỗ Hoàng Nam',    'nam.dh@eaut.edu.vn',  18),
  -- QTKD
  ('20230101', 'Nguyễn Thị Mai',  'mai.nt@eaut.edu.vn',  18),
  ('20230102', 'Trần Văn Long',   'long.tv@eaut.edu.vn', 18),
  -- K17 hoàn thành
  ('20220001', 'Đặng Văn Phát',   'phat.dv@eaut.edu.vn', 17),
  ('20220002', 'Bùi Thị Quyên',   'quyen.bt@eaut.edu.vn',17)
ON DUPLICATE KEY UPDATE full_name = VALUES(full_name), email = VALUES(email), cohort = VALUES(cohort);

-- Gán sinh viên vào lớp
INSERT IGNORE INTO class_student (class_id, student_id)
SELECT c.id, s.id
FROM class_group c
JOIN student s ON (s.student_code BETWEEN '20230001' AND '20230010' OR s.student_code = '20231243')
WHERE c.code = 'CNTT-K18A';

INSERT IGNORE INTO class_student (class_id, student_id)
SELECT c.id, s.id
FROM class_group c
JOIN student s ON s.student_code BETWEEN '20230101' AND '20230102'
WHERE c.code = 'QTKD-K18A';

INSERT IGNORE INTO class_student (class_id, student_id)
SELECT c.id, s.id
FROM class_group c
JOIN student s ON s.student_code BETWEEN '20220001' AND '20220002'
WHERE c.code = 'CNTT-K17A';

-- =====================================================================
-- 6) Lớp học phần (Course Sections)
-- =====================================================================
-- 6a) KỲ HIỆN TẠI: 2026-2027-K1-D1
-- gv01 dạy Công nghệ Java (IT3242) cho lớp CNTT-K18A (có SV Lê Anh Tuấn 20231243)
INSERT IGNORE INTO course_section (subject_id, class_id, teacher_id, term, total_sessions, max_absent_percent)
SELECT sub.id, c.id, u.id, '2026-2027-K1-D1', 15, 20.00
FROM subject sub, class_group c, users u
WHERE sub.code = 'IT3242' AND c.code = 'CNTT-K18A' AND u.username = 'gv01';

-- gv02 dạy Mạng máy tính (IT3080) cho lớp CNTT-K18A
INSERT IGNORE INTO course_section (subject_id, class_id, teacher_id, term, total_sessions, max_absent_percent)
SELECT sub.id, c.id, u.id, '2026-2027-K1-D1', 10, 20.00
FROM subject sub, class_group c, users u
WHERE sub.code = 'IT3080' AND c.code = 'CNTT-K18A' AND u.username = 'gv02';

-- 6b) KỲ ĐÃ QUA: 2025-2026-K2-D2
-- gv01 dạy Cơ sở dữ liệu (IT3090) cho lớp CNTT-K18A
INSERT IGNORE INTO course_section (subject_id, class_id, teacher_id, term, total_sessions, max_absent_percent)
SELECT sub.id, c.id, u.id, '2025-2026-K2-D2', 15, 20.00
FROM subject sub, class_group c, users u
WHERE sub.code = 'IT3090' AND c.code = 'CNTT-K18A' AND u.username = 'gv01';

-- =====================================================================
-- 7) Điểm danh (Attendance Sessions & Records)
-- =====================================================================
-- 7a) 5 Buổi điểm danh ĐÃ KẾT THÚC (FINALIZED) của môn IT3242 (gv01)
CREATE TEMPORARY TABLE IF NOT EXISTS tmp_n (n INT PRIMARY KEY);
INSERT IGNORE INTO tmp_n (n) VALUES (1),(2),(3),(4),(5);

INSERT IGNORE INTO attendance_session
  (course_section_id, session_no, title, status, geo_required, opened_at, completed_at, finalized_at, created_by)
SELECT cs.id, t.n, CONCAT('Buổi ', t.n, ': Chuyên đề Java căn bản & OOP'), 'FINALIZED', 0,
       DATE_ADD('2026-09-07 07:00:00', INTERVAL (t.n - 1) WEEK),
       DATE_ADD('2026-09-07 09:30:00', INTERVAL (t.n - 1) WEEK),
       DATE_ADD('2026-09-07 10:00:00', INTERVAL (t.n - 1) WEEK),
       cs.teacher_id
FROM course_section cs
JOIN tmp_n t ON t.n <= 5
WHERE cs.term = '2026-2027-K1-D1' AND cs.teacher_id = (SELECT id FROM users WHERE username = 'gv01');

DROP TEMPORARY TABLE IF EXISTS tmp_n;

-- 7b) 1 Buổi điểm danh ĐANG MỞ (OPEN) — Để gv01 và Lê Anh Tuấn test ngay!
INSERT INTO attendance_session
  (course_section_id, session_no, title, status, geo_required, geo_lat, geo_lng, geo_radius_m, geo_max_accuracy_m, room_label, qr_token, join_code, created_by, opened_at)
SELECT cs.id, 6, 'Buổi 6: Spring Boot & RESTful API (ĐANG MỞ TEST)', 'OPEN', 1, 10.776900, 106.700900, 50, 40, 'Phòng Lab 302', 'attend-open-test-token-123', '123456', cs.teacher_id, CURRENT_TIMESTAMP(3)
FROM course_section cs
WHERE cs.term = '2026-2027-K1-D1' AND cs.teacher_id = (SELECT id FROM users WHERE username = 'gv01')
ON DUPLICATE KEY UPDATE status = 'OPEN', geo_required = 1, geo_lat = 10.776900, geo_lng = 106.700900, geo_radius_m = 50, geo_max_accuracy_m = 40, qr_token = VALUES(qr_token), join_code = VALUES(join_code);

-- 7c) Gán mã tham gia vào active_join_code để tra cứu mã 6 số
INSERT INTO active_join_code (code, kind, ref_id)
SELECT '123456', 'ATTENDANCE', s.id
FROM attendance_session s
WHERE s.qr_token = 'attend-open-test-token-123'
ON DUPLICATE KEY UPDATE ref_id = VALUES(ref_id);

-- 7d) Bản ghi điểm danh cho các buổi 1..5 đã kết thúc
-- Sinh viên Lê Anh Tuấn (20231243) CÓ MẶT ĐẦY ĐỦ 5 BUỔI
INSERT IGNORE INTO attendance_record
  (session_id, student_id, student_code, full_name, status, source, checked_in_at)
SELECT s.id, sv.id, sv.student_code, sv.full_name, 'PRESENT', 'QR', DATE_ADD(s.opened_at, INTERVAL 5 MINUTE)
FROM attendance_session s
JOIN course_section cs ON cs.id = s.course_section_id
JOIN student sv ON sv.student_code = '20231243'
WHERE cs.term = '2026-2027-K1-D1' AND s.session_no <= 5;

-- Các sinh viên khác trong lớp CNTT-K18A
INSERT IGNORE INTO attendance_record
  (session_id, student_id, student_code, full_name, status, source, checked_in_at, note)
SELECT s.id, sv.id, sv.student_code, sv.full_name,
  CASE
    WHEN sv.student_code = '20230004' AND s.session_no IN (2, 4) THEN 'UNEXCUSED'
    WHEN sv.student_code = '20230005' AND s.session_no = 3 THEN 'EXCUSED'
    WHEN sv.student_code = '20230006' AND s.session_no = 2 THEN 'LATE'
    ELSE 'PRESENT'
  END,
  'QR',
  DATE_ADD(s.opened_at, INTERVAL 7 MINUTE),
  IF(sv.student_code = '20230005' AND s.session_no = 3, 'Xin phép nghỉ ốm', NULL)
FROM attendance_session s
JOIN course_section cs ON cs.id = s.course_section_id
JOIN class_student k ON k.class_id = cs.class_id
JOIN student sv ON sv.id = k.student_id AND sv.student_code <> '20231243'
WHERE cs.term = '2026-2027-K1-D1' AND s.session_no <= 5;

-- =====================================================================
-- 8) Bài thi mẫu (Exams)
-- =====================================================================
-- 8a) BÀI THI 1: ĐANG MỞ / PUBLISHED (Kiểm tra giữa kỳ Java)
-- Sẵn sàng cho Lê Anh Tuấn (20231243) vào thi bằng mã 654321 hoặc URL /e/exam-open-test-token-123
INSERT INTO exam (
  course_section_id, title, description, type, status, duration_minutes, max_score,
  join_token, join_code, allow_manual_code, room_label, shuffle_questions, shuffle_options,
  answers_hidden, show_score_immediately, require_fullscreen, max_violations, auto_submit_on_max,
  geo_required, geo_lat, geo_lng, geo_radius_m, geo_max_accuracy_m, desktop_policy,
  created_by, open_at, close_at
)
SELECT cs.id,
  'Kiểm tra giữa kỳ - Công nghệ Java & Spring Boot (ĐANG MỞ TEST)',
  'Đề kiểm tra giữa kỳ gồm 4 câu hỏi (3 trắc nghiệm, 1 tự luận). Thời gian làm bài 45 phút.',
  'MCQ', 'PUBLISHED', 45, 10.00,
  'exam-open-test-token-123', '654321', 1, 'Phòng Lab 302', 1, 1,
  1, 1, 1, 3, 0,
  1, 10.776900, 106.700900, 50, 40, 'PENDING',
  cs.teacher_id, CURRENT_TIMESTAMP(3), DATE_ADD(CURRENT_TIMESTAMP(3), INTERVAL 2 HOUR)
FROM course_section cs
WHERE cs.term = '2026-2027-K1-D1' AND cs.teacher_id = (SELECT id FROM users WHERE username = 'gv01')
ON DUPLICATE KEY UPDATE status = 'PUBLISHED', geo_required = 1, geo_lat = 10.776900, geo_lng = 106.700900, geo_radius_m = 50, geo_max_accuracy_m = 40, desktop_policy = 'PENDING', join_token = VALUES(join_token), join_code = VALUES(join_code);

-- Gán mã 654321 vào active_join_code
INSERT INTO active_join_code (code, kind, ref_id)
SELECT '654321', 'EXAM', e.id
FROM exam e
WHERE e.join_token = 'exam-open-test-token-123'
ON DUPLICATE KEY UPDATE ref_id = VALUES(ref_id);

-- 8b) BÀI THI 2: ĐÃ THI XONG / ENDED (Cơ sở dữ liệu - gv01)
-- Dùng để test màn hình Chấm thi (ExamGrading), Sửa điểm trắc nghiệm (S8), Chốt điểm, Xuất báo cáo R3/R4
INSERT INTO exam (
  course_section_id, title, description, type, status, duration_minutes, max_score,
  join_token, join_code, allow_manual_code, room_label, shuffle_questions, shuffle_options,
  answers_hidden, show_score_immediately, require_fullscreen, max_violations, auto_submit_on_max,
  geo_required, created_by, started_at, ended_at
)
SELECT cs.id,
  'Thi kết thúc học phần - Cơ sở dữ liệu (ĐÃ THI - TEST CHẤM ĐIỂM)',
  'Bài thi kết thúc học phần gồm 3 câu trắc nghiệm và 1 câu tự luận. Đã nộp bài đầy đủ.',
  'MCQ', 'ENDED', 60, 10.00,
  'exam-ended-test-token-456', '789012', 1, 'Phòng thi P101', 1, 1,
  1, 1, 1, 3, 0,
  0, cs.teacher_id, '2026-06-15 08:00:00', '2026-06-15 09:00:00'
FROM course_section cs
WHERE cs.term = '2025-2026-K2-D2' AND cs.teacher_id = (SELECT id FROM users WHERE username = 'gv01')
ON DUPLICATE KEY UPDATE status = 'ENDED', join_token = VALUES(join_token);

-- 8c) BÀI THI 3: BẢN NHÁP / DRAFT (Để GV test soạn đề, thêm câu hỏi, xóa câu hỏi)
INSERT INTO exam (
  course_section_id, title, description, type, status, duration_minutes, max_score,
  join_token, join_code, allow_manual_code, room_label, shuffle_questions, shuffle_options,
  answers_hidden, show_score_immediately, require_fullscreen, max_violations, auto_submit_on_max,
  geo_required, geo_lat, geo_lng, geo_radius_m, geo_max_accuracy_m, created_by
)
SELECT cs.id,
  'Đề thi thử Lập trình hướng đối tượng (BẢN NHÁP - DRAFT)',
  'Đề thi nháp dùng để thử nghiệm tính năng soạn thảo đề thi và import câu hỏi từ Excel.',
  'MCQ', 'DRAFT', 30, 10.00,
  'exam-draft-test-token-789', '112233', 1, 'Phòng Lab 301', 1, 1,
  1, 1, 1, 3, 0,
  1, 10.776900, 106.700900, 50, 40, cs.teacher_id
FROM course_section cs
WHERE cs.term = '2026-2027-K1-D1' AND cs.teacher_id = (SELECT id FROM users WHERE username = 'gv01')
ON DUPLICATE KEY UPDATE status = 'DRAFT', join_token = VALUES(join_token), geo_required = 1, geo_lat = 10.776900, geo_lng = 106.700900, geo_radius_m = 50, geo_max_accuracy_m = 40;

-- =====================================================================
-- 9) Câu hỏi & Đáp án cho các đề thi
-- =====================================================================
-- 9a) Câu hỏi cho Bài thi 1 (Kiểm tra giữa kỳ Java - Đang mở)
-- Xoá câu hỏi cũ nếu chạy lại
DELETE FROM question WHERE exam_id IN (SELECT id FROM exam WHERE join_token = 'exam-open-test-token-123');

SET @ex1_id = (SELECT id FROM exam WHERE join_token = 'exam-open-test-token-123');

INSERT INTO question (exam_id, kind, content, points, order_no, reference_answer) VALUES
  (@ex1_id, 'SINGLE', 'Trong ngôn ngữ Java, từ khóa nào sau đây được sử dụng để một lớp kế thừa từ một lớp cha?', 2.50, 1, NULL),
  (@ex1_id, 'SINGLE', 'Kiểu dữ liệu nào sau đây là kiểu dữ liệu nguyên thủy (primitive type) trong Java?', 2.50, 2, NULL),
  (@ex1_id, 'MULTIPLE', 'Những interface nào sau đây thuộc Java Collections Framework? (Chọn nhiều đáp án)', 2.50, 3, NULL),
  (@ex1_id, 'ESSAY', 'Hãy trình bày sự khác nhau giữa ArrayList và LinkedList trong Java. Khi nào nên ưu tiên sử dụng từng loại?', 2.50, 4, 'ArrayList dựa trên mảng động, truy cập phần tử nhanh O(1), chèn/xoá ở giữa chậm O(n). LinkedList dựa trên danh sách liên kết kép, chèn/xoá nhanh O(1) nếu đã ở vị trí, truy cập chậm O(n). Ưu tiên ArrayList khi đọc nhiều; LinkedList khi thêm/bớt ở đầu/giữa nhiều.');

-- Đáp án cho Câu 1 (Single)
SET @q1_id = (SELECT id FROM question WHERE exam_id = @ex1_id AND order_no = 1);
INSERT INTO question_option (question_id, content, is_correct, pin_last, order_no) VALUES
  (@q1_id, 'extends', 1, 0, 1),
  (@q1_id, 'implements', 0, 0, 2),
  (@q1_id, 'inherits', 0, 0, 3),
  (@q1_id, 'super', 0, 0, 4);

-- Đáp án cho Câu 2 (Single)
SET @q2_id = (SELECT id FROM question WHERE exam_id = @ex1_id AND order_no = 2);
INSERT INTO question_option (question_id, content, is_correct, pin_last, order_no) VALUES
  (@q2_id, 'int', 1, 0, 1),
  (@q2_id, 'String', 0, 0, 2),
  (@q2_id, 'Integer', 0, 0, 3),
  (@q2_id, 'Object', 0, 0, 4);

-- Đáp án cho Câu 3 (Multiple)
SET @q3_id = (SELECT id FROM question WHERE exam_id = @ex1_id AND order_no = 3);
INSERT INTO question_option (question_id, content, is_correct, pin_last, order_no) VALUES
  (@q3_id, 'java.util.List', 1, 0, 1),
  (@q3_id, 'java.util.Set', 1, 0, 2),
  (@q3_id, 'java.util.Map', 1, 0, 3),
  (@q3_id, 'java.lang.Runnable', 0, 0, 4);

-- 9b) Câu hỏi cho Bài thi 2 (Cơ sở dữ liệu - Đã kết thúc)
DELETE FROM question WHERE exam_id IN (SELECT id FROM exam WHERE join_token = 'exam-ended-test-token-456');

SET @ex2_id = (SELECT id FROM exam WHERE join_token = 'exam-ended-test-token-456');

INSERT INTO question (exam_id, kind, content, points, order_no, reference_answer) VALUES
  (@ex2_id, 'SINGLE', 'Ràng buộc PRIMARY KEY (Khóa chính) trong SQL đảm bảo những đặc tính nào sau đây?', 2.50, 1, NULL),
  (@ex2_id, 'SINGLE', 'Trong câu lệnh truy vấn SQL, mệnh đề nào được sử dụng để lọc kết quả sau khi thực hiện GROUP BY?', 2.50, 2, NULL),
  (@ex2_id, 'MULTIPLE', 'Những thuộc tính nào sau đây thuộc về tính chất ACID của một Transaction trong hệ quản trị CSDL?', 2.50, 3, NULL),
  (@ex2_id, 'ESSAY', 'Hãy giải thích khái niệm Khóa ngoại (FOREIGN KEY) và cơ chế CASCADE khi xóa dữ liệu bảng cha?', 2.50, 4, 'Khóa ngoại là một hoặc tập hợp cột tham chiếu đến khóa chính của bảng khác để đảm bảo toàn vẹn tham chiếu. ON DELETE CASCADE tự động xóa các dòng con tương ứng khi dòng cha bị xóa.');

SET @q21_id = (SELECT id FROM question WHERE exam_id = @ex2_id AND order_no = 1);
INSERT INTO question_option (question_id, content, is_correct, pin_last, order_no) VALUES
  (@q21_id, 'Giá trị là DUY NHẤT (UNIQUE) và KHÔNG ĐƯỢC PHÉP NULL', 1, 0, 1),
  (@q21_id, 'Chỉ cần giá trị không được phép NULL', 0, 0, 2),
  (@q21_id, 'Chỉ cần giá trị là duy nhất, được phép chứa 1 giá trị NULL', 0, 0, 3),
  (@q21_id, 'Tự động tăng dần và không kiểm tra duy nhất', 0, 0, 4);

SET @q22_id = (SELECT id FROM question WHERE exam_id = @ex2_id AND order_no = 2);
INSERT INTO question_option (question_id, content, is_correct, pin_last, order_no) VALUES
  (@q22_id, 'HAVING', 1, 0, 1),
  (@q22_id, 'WHERE', 0, 0, 2),
  (@q22_id, 'ORDER BY', 0, 0, 3),
  (@q22_id, 'FILTER', 0, 0, 4);

SET @q23_id = (SELECT id FROM question WHERE exam_id = @ex2_id AND order_no = 3);
INSERT INTO question_option (question_id, content, is_correct, pin_last, order_no) VALUES
  (@q23_id, 'Atomicity (Tính nguyên tử)', 1, 0, 1),
  (@q23_id, 'Consistency (Tính nhất quán)', 1, 0, 2),
  (@q23_id, 'Isolation (Tính cô lập)', 1, 0, 3),
  (@q23_id, 'Availability (Tính khả dụng)', 0, 0, 4);

-- =====================================================================
-- 10) Lượt thi & Bài nộp mẫu (Exam Attempts & Answers) cho Bài thi 2 (Ended)
-- Để GV test chấm điểm tự luận, sửa điểm trắc nghiệm (S8), chốt điểm, xuất báo cáo
-- =====================================================================
DELETE FROM exam_attempt WHERE exam_id = @ex2_id;

INSERT INTO exam_attempt (
  exam_id, student_id, student_code, full_name, status, submit_reason,
  token_hash, lookup_code, answered_count, mcq_score, essay_score, total_score, grading_status,
  joined_at, started_at, submitted_at
)
SELECT @ex2_id, s.id, s.student_code, s.full_name, 'SUBMITTED', 'MANUAL',
  SHA2(CONCAT('att-token-', s.student_code), 256),
  SUBSTRING(MD5(s.student_code), 1, 8),
  4,
  v.mcq, v.essay, (v.mcq + IFNULL(v.essay, 0)), v.gst,
  '2026-06-15 08:00:00', '2026-06-15 08:02:00', '2026-06-15 08:45:00'
FROM (
  SELECT '20230001' sc, 7.50 mcq, NULL essay, 'PENDING' gst
  UNION ALL SELECT '20230002', 5.00, NULL, 'PENDING'
  UNION ALL SELECT '20230003', 7.50, 2.00, 'GRADED'
  UNION ALL SELECT '20230004', 2.50, NULL, 'PENDING'
  UNION ALL SELECT '20230005', 5.00, 2.50, 'GRADED'
) v
JOIN student s ON s.student_code = v.sc;

-- Điền câu trả lời mẫu cho sinh viên 20230001 (đúng 3 câu trắc nghiệm, tự luận đang chờ chấm)
SET @att1_id = (SELECT id FROM exam_attempt WHERE exam_id = @ex2_id AND student_code = '20230001');

INSERT INTO attempt_answer (attempt_id, question_id, selected_option_ids, essay_text, is_correct, score) VALUES
  (@att1_id, @q21_id, CAST((SELECT id FROM question_option WHERE question_id = @q21_id AND is_correct = 1) AS CHAR), NULL, 1, 2.50),
  (@att1_id, @q22_id, CAST((SELECT id FROM question_option WHERE question_id = @q22_id AND is_correct = 1) AS CHAR), NULL, 1, 2.50),
  (@att1_id, @q23_id, (SELECT GROUP_CONCAT(id) FROM question_option WHERE question_id = @q23_id AND is_correct = 1), NULL, 1, 2.50),
  (@att1_id, (SELECT id FROM question WHERE exam_id = @ex2_id AND order_no = 4), NULL, 'Khóa ngoại giúp liên kết hai bảng dữ liệu chặt chẽ. Khi khai báo ON DELETE CASCADE, nếu một bản ghi cha bị xoá, tất cả bản ghi con trỏ đến nó sẽ tự động bị xoá theo để tránh dữ liệu mồ côi.', NULL, NULL);

-- Điền câu trả lời mẫu cho sinh viên 20230003 (đã chấm tự luận: 2.0đ)
SET @att3_id = (SELECT id FROM exam_attempt WHERE exam_id = @ex2_id AND student_code = '20230003');

INSERT INTO attempt_answer (attempt_id, question_id, selected_option_ids, essay_text, is_correct, score, teacher_comment, graded_by, graded_at) VALUES
  (@att3_id, @q21_id, CAST((SELECT id FROM question_option WHERE question_id = @q21_id AND is_correct = 1) AS CHAR), NULL, 1, 2.50, NULL, NULL, NULL),
  (@att3_id, @q22_id, CAST((SELECT id FROM question_option WHERE question_id = @q22_id AND is_correct = 1) AS CHAR), NULL, 1, 2.50, NULL, NULL, NULL),
  (@att3_id, @q23_id, (SELECT GROUP_CONCAT(id) FROM question_option WHERE question_id = @q23_id AND is_correct = 1), NULL, 1, 2.50, NULL, NULL, NULL),
  (@att3_id, (SELECT id FROM question WHERE exam_id = @ex2_id AND order_no = 4), NULL, 'Khóa ngoại là trường dữ liệu liên kết bảng. Cascade là xóa tự động dữ liệu liên quan ở bảng con.', NULL, 2.00, 'Bài làm tốt, nêu đúng bản chất của cơ chế cascade.', (SELECT id FROM users WHERE username = 'gv01'), NOW());

-- =====================================================================
-- KIỂM TRA TỔNG QUAN SAU KHI NẠP DỮ LIỆU MẪU
-- =====================================================================
SELECT 'USERS' AS entity, COUNT(*) AS count FROM users
UNION ALL SELECT 'FACULTY', COUNT(*) FROM faculty
UNION ALL SELECT 'CLASS_GROUP', COUNT(*) FROM class_group
UNION ALL SELECT 'SUBJECT', COUNT(*) FROM subject
UNION ALL SELECT 'STUDENT', COUNT(*) FROM student
UNION ALL SELECT 'COURSE_SECTION', COUNT(*) FROM course_section
UNION ALL SELECT 'ATTENDANCE_SESSION', COUNT(*) FROM attendance_session
UNION ALL SELECT 'ATTENDANCE_RECORD', COUNT(*) FROM attendance_record
UNION ALL SELECT 'EXAM', COUNT(*) FROM exam
UNION ALL SELECT 'QUESTION', COUNT(*) FROM question
UNION ALL SELECT 'EXAM_ATTEMPT', COUNT(*) FROM exam_attempt;

-- Kiểm tra riêng sinh viên Lê Anh Tuấn
SELECT s.student_code, s.full_name, s.email, s.cohort, c.code AS class_code, sub.name AS current_subject, u.username AS teacher
FROM student s
JOIN class_student cs ON cs.student_id = s.id
JOIN class_group c ON c.id = cs.class_id
JOIN course_section sec ON sec.class_id = c.id AND sec.term = '2026-2027-K1-D1'
JOIN subject sub ON sub.id = sec.subject_id
JOIN users u ON u.id = sec.teacher_id
WHERE s.student_code = '20231243';

SET FOREIGN_KEY_CHECKS = 1;
