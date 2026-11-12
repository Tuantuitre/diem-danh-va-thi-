-- =====================================================================
-- schema.sql — NGUỒN DUY NHẤT cho cấu trúc DB. CHỈ CODE, KHÔNG DỮ LIỆU.
-- MySQL 8 · utf8mb4 · InnoDB · chạy THỦ CÔNG (ứng dụng chỉ validate).
-- Quy tắc: sửa trực tiếp file này; ghi thay đổi ngắn ở database/SQL-NOTES.md.
--          KHÔNG tạo schema_v2.sql / 1.sql / 2.sql.
-- Trạng thái: rev6 (2026-10-28, Đợt R): QR xoay, mã phòng active_join_code, thiết bị student_device, khuôn mặt face_*, version, client_seq, bỏ exam.allow_unlisted
-- =====================================================================

-- DROP DATABASE IF EXISTS qr_attend_exam;   -- bỏ comment nếu muốn tạo lại từ đầu (MẤT DỮ LIỆU)
CREATE DATABASE IF NOT EXISTS qr_attend_exam CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE qr_attend_exam;

-- ---------- 1. Danh mục & tài khoản ----------
CREATE TABLE IF NOT EXISTS faculty (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  code        VARCHAR(30)  NOT NULL UNIQUE,
  name        VARCHAR(150) NOT NULL,
  created_by  BIGINT NULL,
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS users (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  username       VARCHAR(50)  NOT NULL UNIQUE,
  password_hash  VARCHAR(100) NOT NULL,                 -- BCrypt
  full_name      VARCHAR(100) NOT NULL,
  email          VARCHAR(100) NULL,
  role           VARCHAR(20)  NOT NULL,                 -- ADMIN | MANAGER | TEACHER
  faculty_id     BIGINT NULL,
  status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',-- ACTIVE | LOCKED
  must_change_password TINYINT(1) NOT NULL DEFAULT 1,   -- bắt đổi mật khẩu lần đầu / sau reset
  failed_login_count   INT NOT NULL DEFAULT 0,          -- số lần sai trong chu kỳ hiện tại (tối đa 5)
  lock_level           INT NOT NULL DEFAULT 0,          -- cấp khoá tạm đã dùng: 0..; phút = 1,3,5,10,20 (giữ 20)
  locked_until         DATETIME(3) NULL,                -- khoá tạm đến thời điểm này (NULL = không khoá)
  last_login_at  DATETIME(3) NULL,
  created_at     DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at     DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_users_faculty FOREIGN KEY (faculty_id) REFERENCES faculty(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS class_group (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  code         VARCHAR(30)  NOT NULL UNIQUE,
  name         VARCHAR(150) NOT NULL,
  faculty_id   BIGINT NOT NULL,
  school_year  VARCHAR(20) NULL,
  status       VARCHAR(20) NOT NULL DEFAULT 'TEACHING',   -- TEACHING = đang dạy · COMPLETED = đã hoàn thành (chốt, không xoá được)
  completed_at DATETIME(3) NULL,
  created_by   BIGINT NULL,
  created_at   DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at   DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_class_faculty FOREIGN KEY (faculty_id) REFERENCES faculty(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS subject (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  code        VARCHAR(30)  NOT NULL UNIQUE,
  name        VARCHAR(150) NOT NULL,
  credits     TINYINT NOT NULL,
  total_sessions INT NOT NULL DEFAULT 15,       -- tổng số buổi mặc định của môn (nhập tay); lớp học phần lấy giá trị này khi tạo
  faculty_id  BIGINT NOT NULL,
  created_by  BIGINT NULL,
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_subject_faculty FOREIGN KEY (faculty_id) REFERENCES faculty(id)
) ENGINE=InnoDB;

-- Khoa đang dạy BỔ SUNG của giảng viên (khoa chính vẫn là users.faculty_id do quản trị viên gán).
-- Ứng dụng cũng tự tạo bảng này khi khởi động nên máy đã có DB cũ không cần chạy tay.
CREATE TABLE IF NOT EXISTS teacher_faculty (
  user_id    BIGINT   NOT NULL,
  faculty_id BIGINT   NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, faculty_id),
  KEY ix_tf_faculty (faculty_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS student (            -- KHÔNG phải tài khoản đăng nhập, chỉ là danh sách SV
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  student_code  VARCHAR(30)  NOT NULL UNIQUE,   -- MSSV (chuẩn hoá UPPER)
  full_name     VARCHAR(100) NOT NULL,
  cohort        SMALLINT NULL,                  -- Khóa tuyển sinh (K18 -> 18, 1..99) (S11)
  email         VARCHAR(100) NULL,
  phone         VARCHAR(20)  NULL,
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS class_student (
  class_id    BIGINT NOT NULL,
  student_id  BIGINT NOT NULL,
  PRIMARY KEY (class_id, student_id),
  CONSTRAINT fk_cs_class   FOREIGN KEY (class_id)   REFERENCES class_group(id) ON DELETE CASCADE,
  CONSTRAINT fk_cs_student FOREIGN KEY (student_id) REFERENCES student(id)     ON DELETE CASCADE
) ENGINE=InnoDB;

-- Lớp học phần = môn × lớp × giảng viên × học kỳ
CREATE TABLE IF NOT EXISTS course_section (
  id                     BIGINT AUTO_INCREMENT PRIMARY KEY,
  subject_id             BIGINT NOT NULL,
  class_id               BIGINT NOT NULL,
  teacher_id             BIGINT NOT NULL,
  term                   VARCHAR(20) NOT NULL,                  -- {năm học}-K1-D1|D2 · {năm học}-K2-D1|D2 · {năm học}-HE (kỳ hè không có đợt), vd 2025-2026-K1-D1
  total_sessions         INT NOT NULL,                          -- mặc định lấy từ subject.total_sessions
  max_absent_percent     DECIMAL(5,2) NOT NULL DEFAULT 20.00,   -- 20–30
  count_excused_in_ban   TINYINT(1) NOT NULL DEFAULT 0,
  attendance_base_score  DECIMAL(4,2) NOT NULL DEFAULT 10.00,
  created_at             DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at             DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uq_cs (subject_id, class_id, teacher_id, term),
  KEY ix_cs_teacher (teacher_id),
  CONSTRAINT fk_cse_subject FOREIGN KEY (subject_id) REFERENCES subject(id),
  CONSTRAINT fk_cse_class   FOREIGN KEY (class_id)   REFERENCES class_group(id),
  CONSTRAINT fk_cse_teacher FOREIGN KEY (teacher_id) REFERENCES users(id)
) ENGINE=InnoDB;

-- [AGENT-ADDED] ngoại lệ cấm thi
CREATE TABLE IF NOT EXISTS ban_override (
  id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
  course_section_id  BIGINT NOT NULL,
  student_id         BIGINT NOT NULL,
  reason             VARCHAR(255) NOT NULL,
  created_by         BIGINT NOT NULL,
  created_at         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uq_ban_override (course_section_id, student_id),
  CONSTRAINT fk_bo_cs      FOREIGN KEY (course_section_id) REFERENCES course_section(id) ON DELETE CASCADE,
  CONSTRAINT fk_bo_student FOREIGN KEY (student_id)        REFERENCES student(id)        ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------- 2. Điểm danh ----------
CREATE TABLE IF NOT EXISTS attendance_session (
  id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
  course_section_id  BIGINT NOT NULL,
  session_no         INT NOT NULL,
  title              VARCHAR(150) NULL,
  status             VARCHAR(20) NOT NULL DEFAULT 'DRAFT',   -- DRAFT|OPEN|REVIEW|FINALIZED
  qr_token           CHAR(32) NULL UNIQUE,
  join_code          CHAR(6)  NULL,                           -- mã phòng 6 số (duy nhất toàn hệ thống khi đang mở, quản lý qua active_join_code)
  qr_rotate_seconds  INT NOT NULL DEFAULT 30,                 -- chu kỳ xoay QR điểm danh (giây; 0 = QR cố định)
  allow_manual_code  TINYINT(1) NOT NULL DEFAULT 1,           -- 1 = cho phép nhập mã 6 số thủ công; 0 = chỉ quét QR
  room_label         VARCHAR(80) NULL,                        -- tên ca/phòng hiển thị lớn cạnh QR
  late_after         DATETIME(3) NULL,
  geo_required       TINYINT(1) NOT NULL DEFAULT 1,           -- bắt buộc kiểm tra vị trí khi điểm danh
  geo_lat            DECIMAL(9,6) NULL,                       -- toạ độ phòng học của BUỔI NÀY (giảng viên tự đặt trong "Vào phòng")
  geo_lng            DECIMAL(9,6) NULL,
  geo_radius_m       INT NOT NULL DEFAULT 20,                 -- bán kính cho phép (m)
  geo_max_accuracy_m INT NOT NULL DEFAULT 30,                 -- sai số GPS tối đa chấp nhận (m); lớn hơn → PENDING
  desktop_policy     VARCHAR(10) NOT NULL DEFAULT 'PENDING',  -- PENDING | RELAXED | BLOCK cho máy tính/laptop
  opened_at          DATETIME(3) NULL,
  completed_at       DATETIME(3) NULL,
  finalized_at       DATETIME(3) NULL,
  deleted_at         DATETIME(3) NULL,
  created_by         BIGINT NOT NULL,
  created_at         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uq_as_no (course_section_id, session_no),
  KEY ix_as_code (join_code, status),
  CONSTRAINT fk_as_cs      FOREIGN KEY (course_section_id) REFERENCES course_section(id),
  CONSTRAINT fk_as_creator FOREIGN KEY (created_by)        REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS attendance_record (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  session_id     BIGINT NOT NULL,
  student_id     BIGINT NULL,
  student_code   VARCHAR(30)  NOT NULL,
  full_name      VARCHAR(100) NOT NULL,
  status         VARCHAR(20)  NOT NULL,                 -- PRESENT|LATE|EXCUSED|UNEXCUSED|PENDING (PENDING = ô trống chờ GV quyết định)
  source         VARCHAR(20)  NOT NULL,                 -- QR|MANUAL|AUTO_ABSENT
  checked_in_at  DATETIME(3) NULL,
  device_id      VARCHAR(64) NULL,
  ip_address     VARCHAR(45) NULL,
  user_agent     VARCHAR(255) NULL,
  device_class   VARCHAR(10) NULL,                      -- phone | tablet | desktop | unknown (server suy từ User-Agent)
  lat            DECIMAL(9,6) NULL,                     -- vị trí SV lúc điểm danh (không theo dõi liên tục)
  lng            DECIMAL(9,6) NULL,
  accuracy_m     INT NULL,
  distance_m     INT NULL,                              -- khoảng cách tới lớp học
  flags          VARCHAR(160) NULL,                     -- DEVICE_DUP | DEVICE_CONFLICT | NEW_DEVICE | OUT_OF_RANGE_NEAR | OUT_OF_RANGE | NO_GPS | LOW_ACCURACY | NOT_IN_ROSTER
  face_status    VARCHAR(16) NULL,                      -- OK | ENROLLED | FACE_MISSING | FACE_FAILED | FACE_EXEMPT
  face_score     DECIMAL(5,4) NULL,
  note           VARCHAR(255) NULL,
  updated_by     BIGINT NULL,
  version        BIGINT NOT NULL DEFAULT 0,             -- @Version optimistic locking
  created_at     DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at     DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uq_ar (session_id, student_code),
  KEY ix_ar_status (session_id, status),
  KEY ix_ar_student (student_id),
  CONSTRAINT fk_ar_session FOREIGN KEY (session_id) REFERENCES attendance_session(id) ON DELETE CASCADE,
  CONSTRAINT fk_ar_student FOREIGN KEY (student_id) REFERENCES student(id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- ---------- 3. Bài thi ----------
CREATE TABLE IF NOT EXISTS exam (
  id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
  course_section_id       BIGINT NOT NULL,
  title                   VARCHAR(200) NOT NULL,
  description             TEXT NULL,
  type                    VARCHAR(10) NOT NULL,                 -- MCQ | ESSAY
  status                  VARCHAR(20) NOT NULL DEFAULT 'DRAFT', -- DRAFT|PUBLISHED|RUNNING|ENDED|GRADING|FINALIZED
  duration_minutes        INT NOT NULL,
  max_score               DECIMAL(5,2) NOT NULL DEFAULT 10.00,
  open_at                 DATETIME(3) NULL,
  close_at                DATETIME(3) NULL,
  join_token              CHAR(32) NULL UNIQUE,
  join_code               CHAR(6)  NULL,
  allow_manual_code       TINYINT(1) NOT NULL DEFAULT 1,
  room_label              VARCHAR(80) NULL,
  shuffle_questions       TINYINT(1) NOT NULL DEFAULT 1,
  shuffle_options         TINYINT(1) NOT NULL DEFAULT 1,
  answers_hidden          TINYINT(1) NOT NULL DEFAULT 1,
  show_score_immediately  TINYINT(1) NOT NULL DEFAULT 1,
  results_released        TINYINT(1) NOT NULL DEFAULT 0,        -- [AGENT-ADDED]
  require_fullscreen      TINYINT(1) NOT NULL DEFAULT 1,
  max_violations          INT NOT NULL DEFAULT 3,
  auto_submit_on_max      TINYINT(1) NOT NULL DEFAULT 0,
  count_soft_events       TINYINT(1) NOT NULL DEFAULT 0,        -- 1 = blur/copy/paste... cũng tính vi phạm
  late_join_minutes       INT NOT NULL DEFAULT 5,
  geo_required            TINYINT(1) NOT NULL DEFAULT 1,        -- kiểm tra vị trí lúc vào thi
  geo_lat                 DECIMAL(9,6) NULL,
  geo_lng                 DECIMAL(9,6) NULL,
  geo_radius_m            INT NOT NULL DEFAULT 20,
  geo_max_accuracy_m      INT NOT NULL DEFAULT 30,
  desktop_policy          VARCHAR(10) NOT NULL DEFAULT 'PENDING',
  face_recheck_count      TINYINT NOT NULL DEFAULT 0,           -- 0..5 lần quét lại ngẫu nhiên trong giờ thi
  started_at              DATETIME(3) NULL,
  ended_at                DATETIME(3) NULL,
  finalized_at            DATETIME(3) NULL,
  deleted_at              DATETIME(3) NULL,
  created_by              BIGINT NOT NULL,
  created_at              DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at              DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  KEY ix_exam_cs (course_section_id),
  KEY ix_exam_creator (created_by, status),
  CONSTRAINT fk_exam_cs      FOREIGN KEY (course_section_id) REFERENCES course_section(id),
  CONSTRAINT fk_exam_creator FOREIGN KEY (created_by)        REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS question (
  id                BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id           BIGINT NOT NULL,
  kind              VARCHAR(10) NOT NULL,          -- SINGLE | MULTIPLE | ESSAY
  content           TEXT NOT NULL,
  points            DECIMAL(6,2) NOT NULL DEFAULT 1.00,
  order_no          INT NOT NULL,
  reference_answer  TEXT NULL,                     -- gợi ý chấm tự luận (không gửi SV)
  created_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  KEY ix_q_exam (exam_id, order_no),
  CONSTRAINT fk_q_exam FOREIGN KEY (exam_id) REFERENCES exam(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS question_option (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  question_id  BIGINT NOT NULL,
  content      TEXT NOT NULL,
  is_correct   TINYINT(1) NOT NULL DEFAULT 0,      -- KHÔNG BAO GIỜ gửi tới SV
  pin_last     TINYINT(1) NOT NULL DEFAULT 0,      -- [AGENT-ADDED] giữ ở cuối khi xáo (vd "Tất cả đáp án trên")
  order_no     INT NOT NULL,
  KEY ix_opt_q (question_id, order_no),
  CONSTRAINT fk_opt_q FOREIGN KEY (question_id) REFERENCES question(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------- 4. Lượt thi ----------
CREATE TABLE IF NOT EXISTS exam_attempt (
  id               BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id          BIGINT NOT NULL,
  student_id       BIGINT NULL,
  student_code     VARCHAR(30)  NOT NULL,
  full_name        VARCHAR(100) NOT NULL,
  status           VARCHAR(20) NOT NULL DEFAULT 'JOINED',  -- JOINED|IN_PROGRESS|SUBMITTED|HOLD|DENIED
  submit_reason    VARCHAR(20) NULL,                       -- MANUAL|TIME_UP|FORCED_BY_TEACHER|VIOLATION_LIMIT|EXAM_ENDED
  token_hash       CHAR(64) NOT NULL UNIQUE,               -- SHA-256 của attempt token
  lookup_code      CHAR(8) NULL,                           -- [AGENT-ADDED] tra cứu kết quả
  device_id        VARCHAR(64) NULL,
  ip_address       VARCHAR(45) NULL,
  user_agent       VARCHAR(255) NULL,
  device_class     VARCHAR(10) NULL,                        -- phone | tablet | desktop | unknown
  first_join_ip    VARCHAR(45) NULL,
  first_join_ua    VARCHAR(255) NULL,
  device_changed   TINYINT(1) NOT NULL DEFAULT 0,          -- 1 = thiết bị đã thay đổi so với lần đầu (R12.2)
  lat              DECIMAL(9,6) NULL,                      -- vị trí lúc vào thi
  lng              DECIMAL(9,6) NULL,
  accuracy_m       INT NULL,
  distance_m       INT NULL,
  geo_flag         VARCHAR(20) NULL,                       -- NULL=OK | NO_GPS | LOW_ACCURACY | OUT_OF_RANGE_NEAR | OUT_OF_RANGE (HOLD)
  geo_override     TINYINT(1) NOT NULL DEFAULT 0,          -- GV cho phép vào dù chưa đạt vị trí
  face_status      VARCHAR(16) NULL,                       -- OK | ENROLLED | FACE_MISSING | FACE_FAILED | FACE_EXEMPT
  face_score       DECIMAL(5,4) NULL,
  shuffle_seed     BIGINT NULL,
  joined_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  started_at       DATETIME(3) NULL,
  expires_at       DATETIME(3) NULL,
  submitted_at     DATETIME(3) NULL,
  extra_minutes    INT NOT NULL DEFAULT 0,                 -- [AGENT-ADDED]
  answered_count   INT NOT NULL DEFAULT 0,
  violation_count  INT NOT NULL DEFAULT 0,
  online           TINYINT(1) NOT NULL DEFAULT 0,
  last_heartbeat_at DATETIME(3) NULL,
  mcq_score        DECIMAL(7,2) NULL,
  essay_score      DECIMAL(7,2) NULL,
  total_score      DECIMAL(7,2) NULL,
  grading_status   VARCHAR(20) NOT NULL DEFAULT 'NONE',    -- NONE|PENDING|GRADED|FINAL
  version          BIGINT NOT NULL DEFAULT 0,              -- @Version optimistic locking
  UNIQUE KEY uq_attempt (exam_id, student_code),
  KEY ix_attempt_exam (exam_id, status),
  CONSTRAINT fk_att_exam    FOREIGN KEY (exam_id)    REFERENCES exam(id),
  CONSTRAINT fk_att_student FOREIGN KEY (student_id) REFERENCES student(id) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS attempt_question (          -- snapshot thứ tự đã xáo
  attempt_id    BIGINT NOT NULL,
  question_id   BIGINT NOT NULL,
  order_no      INT NOT NULL,
  option_order  VARCHAR(255) NULL,                     -- "id,id,id" theo thứ tự hiển thị
  PRIMARY KEY (attempt_id, question_id),
  KEY ix_aq_order (attempt_id, order_no),
  CONSTRAINT fk_aq_attempt  FOREIGN KEY (attempt_id)  REFERENCES exam_attempt(id) ON DELETE CASCADE,
  CONSTRAINT fk_aq_question FOREIGN KEY (question_id) REFERENCES question(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS attempt_answer (
  id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
  attempt_id           BIGINT NOT NULL,
  question_id          BIGINT NOT NULL,
  selected_option_ids  VARCHAR(255) NULL,
  essay_text           MEDIUMTEXT NULL,
  is_correct           TINYINT(1) NULL,
  score                DECIMAL(6,2) NULL,
  teacher_comment      VARCHAR(1000) NULL,
  graded_by            BIGINT NULL,
  graded_at            DATETIME(3) NULL,
  answered_at          DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  client_seq           BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uq_answer (attempt_id, question_id),
  CONSTRAINT fk_ans_attempt  FOREIGN KEY (attempt_id)  REFERENCES exam_attempt(id) ON DELETE CASCADE,
  CONSTRAINT fk_ans_question FOREIGN KEY (question_id) REFERENCES question(id)
) ENGINE=InnoDB;

-- ---------- 5. Giám sát ----------
CREATE TABLE IF NOT EXISTS exam_event (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id    BIGINT NOT NULL,
  attempt_id BIGINT NOT NULL,
  type       VARCHAR(30) NOT NULL,
  severity   VARCHAR(10) NOT NULL,                     -- INFO|WARN|CRITICAL
  counted    TINYINT(1) NOT NULL DEFAULT 0,            -- có tính vào violation_count
  meta       TEXT NULL,
  client_ts  DATETIME(3) NULL,
  server_ts  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY ix_ev_attempt (attempt_id, server_ts),
  KEY ix_ev_exam (exam_id, server_ts),
  CONSTRAINT fk_ev_attempt FOREIGN KEY (attempt_id) REFERENCES exam_attempt(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS exam_message (              -- cảnh báo/thông báo gửi tới máy SV
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id     BIGINT NOT NULL,
  attempt_id  BIGINT NULL,                             -- NULL = broadcast
  sender_type VARCHAR(10) NOT NULL,                    -- SYSTEM|TEACHER
  sender_id   BIGINT NULL,
  kind        VARCHAR(20) NOT NULL,                    -- WARNING|INFO|FORCE_SUBMIT
  message     VARCHAR(500) NOT NULL,
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  ack_at      DATETIME(3) NULL,
  KEY ix_msg_attempt (attempt_id, created_at),
  CONSTRAINT fk_msg_exam FOREIGN KEY (exam_id) REFERENCES exam(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------- 6. Audit ----------
CREATE TABLE IF NOT EXISTS audit_log (                 -- [AGENT-ADDED]
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  actor_id   BIGINT NULL,
  action     VARCHAR(40) NOT NULL,
  entity     VARCHAR(40) NOT NULL,
  entity_id  BIGINT NULL,
  detail     TEXT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY ix_audit_entity (entity, entity_id),
  KEY ix_audit_actor (actor_id, created_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS activity_log (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id     BIGINT NOT NULL,
  username    VARCHAR(50) NOT NULL,
  role        VARCHAR(20) NOT NULL,
  action      VARCHAR(50) NOT NULL,
  entity_type VARCHAR(40) NULL,
  entity_id   BIGINT NULL,
  detail      TEXT NULL,
  ip_address  VARCHAR(45) NULL,
  user_agent  VARCHAR(255) NULL,
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY ix_al_user (user_id, created_at),
  KEY ix_al_action (action, created_at),
  KEY ix_al_entity (entity_type, entity_id)
) ENGINE=InnoDB;

-- ---------- 7. Đợt R: Mã phòng toàn cục, Thiết bị & Khuôn mặt ----------
CREATE TABLE IF NOT EXISTS active_join_code (
  code        CHAR(6)     NOT NULL PRIMARY KEY,
  kind        VARCHAR(12) NOT NULL,                 -- ATTENDANCE | EXAM
  ref_id      BIGINT      NOT NULL,
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uq_ajc_ref (kind, ref_id)
) ENGINE=InnoDB;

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
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS face_profile (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  student_code    VARCHAR(32)  NOT NULL UNIQUE,
  template_enc    VARBINARY(2500) NOT NULL,
  ref_image_enc   VARCHAR(255) NULL,
  enrolled_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  enrolled_source VARCHAR(32)  NOT NULL DEFAULT 'FIRST_ATTENDANCE',
  reset_by        BIGINT       NULL,
  reset_at        DATETIME(3)  NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS face_check (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  kind            VARCHAR(16) NOT NULL,               -- ATTENDANCE | EXAM | EXAM_RECHECK
  ref_id          BIGINT      NOT NULL,
  student_code    VARCHAR(32) NOT NULL,
  status          VARCHAR(16) NOT NULL,               -- ENROLLED | VERIFIED | MISMATCH | MISSING | EXEMPT
  score           DECIMAL(5,4) NULL,
  reason          VARCHAR(64) NULL,
  override_by     BIGINT      NULL,
  override_action VARCHAR(16) NULL,
  override_note   VARCHAR(255) NULL,
  checked_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY ix_fc_ref (kind, ref_id, student_code)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS face_exemption (
  id                BIGINT AUTO_INCREMENT PRIMARY KEY,
  student_code      VARCHAR(32) NOT NULL,
  course_section_id BIGINT      NOT NULL,
  scope             VARCHAR(16) NOT NULL DEFAULT 'SEMESTER', -- TODAY | SEMESTER
  expires_at        DATETIME(3) NULL,
  reason            VARCHAR(255) NOT NULL,
  created_by        BIGINT      NOT NULL,
  created_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uq_face_exemption (student_code, course_section_id)
) ENGINE=InnoDB;
-- Kết thúc schema.sql
