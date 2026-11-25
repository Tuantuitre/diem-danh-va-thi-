# 03 — Thiết kế cơ sở dữ liệu

> DDL đầy đủ ở `database/schema.sql` (nguồn duy nhất). File này chỉ tóm tắt ý tưởng. Đổi schema → sửa `schema.sql`, rồi cập nhật bảng/ERD ở đây nếu đổi quan hệ.

## 1. ERD
```mermaid
erDiagram
  faculty ||--o{ class_group : has
  faculty ||--o{ subject : has
  faculty ||--o{ users : "teacher thuộc khoa"
  class_group ||--o{ class_student : roster
  student ||--o{ class_student : in
  subject ||--o{ course_section : taught
  class_group ||--o{ course_section : attends
  users ||--o{ course_section : teaches
  course_section ||--o{ attendance_session : has
  attendance_session ||--o{ attendance_record : has
  student ||--o{ attendance_record : "match (nullable)"
  course_section ||--o{ exam : has
  course_section ||--o{ ban_override : exempts
  exam ||--o{ question : has
  question ||--o{ question_option : has
  exam ||--o{ exam_attempt : has
  exam_attempt ||--o{ attempt_question : "thứ tự đã xáo"
  exam_attempt ||--o{ attempt_answer : has
  exam_attempt ||--o{ exam_event : logs
  exam ||--o{ exam_message : sends
```

## 2. Nhóm bảng
| Nhóm | Bảng | Ghi chú |
|---|---|---|
| Tài khoản | `users` | vai trò ADMIN / TEACHER / MANAGER (gắn khoa); SV không có |
| Danh mục | `faculty`, `teacher_faculty`, `class_group`, `subject`, `student`, `class_student`, `course_section`, `ban_override` | `student` = danh sách SV (roster, có `cohort` khóa K), không đăng nhập |
| Điểm danh | `attendance_session`, `attendance_record` | unique `(session_id, student_code)`; soft delete session |
| Đề thi | `exam`, `question`, `question_option` | `is_correct` chỉ ở server (hiển thị cho GV, ẩn tuyệt đối với SV); soft delete exam |
| Lượt thi | `exam_attempt`, `attempt_question`, `attempt_answer` | unique `(exam_id, student_code)`; snapshot xáo câu; `client_seq` chống đảo thứ tự |
| Giám sát | `exam_event`, `exam_message` | sự kiện + cảnh báo gửi SV |
| Vào phòng, Thiết bị & Khuôn mặt | `active_join_code`, `student_device`, `face_profile`, `face_check`, `face_exemption` | mã 6 số toàn cục; thiết bị xuyên buổi; mẫu khuôn mặt AES-GCM ẩn danh |
| Truy vết | `audit_log`, `activity_log` | `audit_log`: sửa sau chốt, mở khoá, reset/miễn quét mặt; `activity_log`: nhật ký hoạt động hệ thống |

## 3. Nguyên tắc
- **Snapshot tên SV** (`full_name`, `student_code`) trong `attendance_record`/`exam_attempt` — sửa roster sau này không làm đổi lịch sử.
- **Không còn SV vãng lai (B1/D21)**: 3 cột vãng lai cũ (`exam.allow_unlisted`, `attendance_record.is_guest`, `exam_attempt.is_guest`) đã bị `DROP COLUMN` hoàn toàn trong `schema.sql` và `SchemaPatch`; `student_id` cho phép `ON DELETE SET NULL` để giữ lịch sử khi xoá SV.
- Xoá cứng bị chặn bằng FK khi đã có dữ liệu con; UI dùng xoá mềm cho `exam`, `attendance_session`.
- Index quan trọng: `attendance_record(session_id,status)`, `exam_attempt(exam_id,status)`, `exam_event(attempt_id,server_ts)`, `exam_event(exam_id,server_ts)`.
- Tải đồng thời lớn: ghi `exam_event` có thể batch (agent cân nhắc `saveAll` theo lô 20 sự kiện/lần từ client).
- Vị trí SV (`lat,lng,accuracy_m,distance_m`) chỉ ghi **lúc điểm danh / lúc vào thi**, không theo dõi liên tục; chỉ GV chủ buổi/bài thi xem được.

## 4. Truy vấn lịch sử (Khoa → Lớp → Môn → Bài thi)
```
exam ─ course_section ─ (subject, class_group ─ faculty)
WHERE exam.created_by = :teacher AND exam.deleted_at IS NULL
```
Nhóm ở tầng service/DTO thành cây; bài thi → danh sách `exam_attempt` kèm `violation_count`, `total_score`.

## 5. Đợt R & Đợt S — Cấu trúc DB mở rộng đã triển khai (`COMPLETED` — đồng bộ `database/schema.sql` & `SchemaPatch.java`, cập nhật 2026-11-25)
> Nguồn duy nhất: `database/schema.sql`. Khi ứng dụng khởi động trên DB mới trống (chưa có bảng `users`), `SchemaPatch.java` tự động tạo cấu trúc từ `db/schema.sql` và nạp `db/sample-data.sql` nếu chưa có tài khoản `gv01`; trên DB cũ đã có dữ liệu, `SchemaPatch` tự kiểm tra `information_schema` và vá từng cột/bảng thiếu (mỗi khối 1 `try/catch` riêng) trước khi Hibernate chạy `ddl-auto=validate`.

### 5.1 Các cột đã bổ sung / gỡ bỏ
| Bảng | Cột | Kiểu / mặc định | Task | Ghi chú |
|---|---|---|---|---|
| `student` | `cohort` | `SMALLINT NULL` | S11 | Khóa tuyển sinh (1–99, hiển thị K18, K19…) |
| `attendance_session` | `qr_rotate_seconds` | `INT NOT NULL DEFAULT 30` | R2.5 | `0` = QR cố định; hợp lệ `0` hoặc 10–300 |
| `attendance_session`, `exam` | `allow_manual_code` | `TINYINT(1) NOT NULL DEFAULT 1` | R2.3 | tắt → chỉ vào bằng QR |
| `attendance_session`, `exam` | `room_label` | `VARCHAR(80) NULL` | R2.3 | tên ca/phòng, hiển thị lớn |
| `attendance_session`, `exam` | `desktop_policy` | `VARCHAR(10) NOT NULL DEFAULT 'PENDING'` | R3.3 | `PENDING` \| `RELAXED` \| `BLOCK` |
| `exam` | `face_recheck_count` | `TINYINT NOT NULL DEFAULT 0` | R11.5 | 0–5 lần quét lại ngẫu nhiên trong giờ thi |
| `attendance_record`, `exam_attempt` | `device_class` | `VARCHAR(10) NULL` | R3.1 | `phone` \| `tablet` \| `desktop` \| `unknown`, **server** suy từ User-Agent |
| `attendance_record`, `exam_attempt` | `version` | `BIGINT NOT NULL DEFAULT 0` | R4.1 | `@Version` optimistic locking |
| `attendance_record`, `exam_attempt` | `face_status` | `VARCHAR(16) NULL` | R11.6 | `OK` \| `ENROLLED` \| `FACE_MISSING` \| `FACE_FAILED` \| `FACE_EXEMPT` |
| `attendance_record`, `exam_attempt` | `face_score` | `DECIMAL(5,4) NULL` | R11.6 | điểm cosine của lần khớp gần nhất; GV thấy số, **không** thấy ảnh |
| `attendance_record` | `flags` | `VARCHAR(160)` | R1.4 | cờ cộng dồn: `OUT_OF_RANGE_NEAR`, `NO_GPS`, `LOW_ACCURACY`, `DEVICE_DUP`, `DEVICE_CONFLICT`, `NEW_DEVICE`, `NOT_IN_ROSTER`, `OUT_OF_RANGE` |
| `exam_attempt` | `first_join_ip`, `first_join_ua` | `VARCHAR(45)`, `VARCHAR(255)` | R5.3 | lần join đầu, phát hiện đổi thiết bị |
| `exam_attempt` | `device_changed` | `TINYINT(1) NOT NULL DEFAULT 0` | R12.2 | `1` khi thiết bị thay đổi so với lần đầu |
| `attempt_answer` | `client_seq` | `BIGINT NOT NULL DEFAULT 0` | R6.4 | chống đảo thứ tự khi gửi lại |
| *(Đã xoá)* | `exam.allow_unlisted`, `attendance_record.is_guest`, `exam_attempt.is_guest` | `DROP COLUMN` | R1.3, R1.8 | Gỡ hoàn toàn chế độ vãng lai qua `SchemaPatch` |

### 5.2 Năm bảng mới thực tế trong `database/schema.sql` (Mục 7)
```sql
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
  template_enc    VARBINARY(2500) NOT NULL,         -- IV + vector 512d mã hoá AES-GCM
  ref_image_enc   VARCHAR(255) NULL,                -- đường dẫn file .enc dưới data/face/
  enrolled_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  enrolled_source VARCHAR(32)  NOT NULL DEFAULT 'FIRST_ATTENDANCE',
  reset_by        BIGINT       NULL,
  reset_at        DATETIME(3)  NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS face_check (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  kind            VARCHAR(16) NOT NULL,             -- ATTENDANCE | EXAM | EXAM_RECHECK
  ref_id          BIGINT      NOT NULL,             -- session_id hoặc attempt_id
  student_code    VARCHAR(32) NOT NULL,
  status          VARCHAR(16) NOT NULL,             -- ENROLLED | VERIFIED | MISMATCH | MISSING | EXEMPT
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
```

### 5.3 Index cần rà (R4.10) và index đã có
Đã có trong `schema.sql`: `uq_ar (session_id, student_code)`, `uq_attempt (exam_id, student_code)`, `uq_answer (attempt_id, question_id)`, `attempt_question PK (attempt_id, question_id)`, `exam_attempt.token_hash UNIQUE`, `ix_ar_status`, `ix_attempt_exam`, `ix_ev_attempt`. Việc của R4.10 là **đo** (T3/T4/T10) rồi mới thêm index; cần chú ý: `attendance_record.device_id` chưa có index (truy vấn `existsOtherStudentWithSameDevice` quét theo `session_id` nên chấp nhận được), `student_device.ix_sd_device` ở trên phục vụ DEVICE_DUP xuyên buổi.

### 5.4 Ràng buộc đồng thời liên quan DB
| Bất biến | Cơ chế DB |
|---|---|
| 1 SV ≤ 1 bản ghi/buổi, ≤ 1 lượt/đề | `uq_ar`, `uq_attempt` |
| 1 đáp án/câu/lượt; không đảo thứ tự | `uq_answer` + `client_seq` (`… WHERE client_seq < :seq`) |
| Mã phòng duy nhất toàn hệ thống | PK `active_join_code.code` (va chạm → sinh lại) |
| Không nâng/hạ trạng thái chồng chéo | `@Version` + `UPDATE … WHERE status IN (…)` |
| Thứ tự khoá | **exam → attempt → answer** (`ARCHITECTURE.md` §10) |

### 5.5 Quy trình cập nhật DB cho mỗi task có đổi schema
1. Sửa **trực tiếp** `database/schema.sql` (cấu trúc mới + cập nhật dòng `Trạng thái: … rev5 (…)`).
2. Ghi 1–2 dòng + câu `ALTER`/`CREATE` vào `database/SQL-NOTES.md` mục *Nhật ký thay đổi schema*.
3. Thêm khối vào `SchemaPatch` (sau khi tách theo N1 ở `08`): `columnExists`/`tableExists`/`indexExists` → `ALTER`/`CREATE TABLE IF NOT EXISTS`; **mỗi khối một `try/catch`**, log rõ khối nào lỗi. Thứ tự: bảng cha trước bảng con; cột trước index.
4. Nếu có bảng/cột mới cần mẫu → cập nhật skeleton `sample-data.sql` (agent **không** tự điền dữ liệu trừ khi được yêu cầu).
5. Chạy ứng dụng trên **DB cũ** (đã có dữ liệu) và trên DB tạo mới từ `schema.sql` — cả hai phải qua `ddl-auto=validate`.

### 5.6 Dữ liệu khuôn mặt — vòng đời (đã chốt 2026-10-27: `ARCHITECTURE.md` §16 câu 5)
| Sự kiện | Hiệu ứng |
|---|---|
| Đăng ký tự động lần đầu | tạo/kích hoạt `face_profile` (ACTIVE) + ghi file ảnh mã hoá + `face_check(ENROLLED)` |
| Quét các lần sau | chỉ `face_check` (kết quả + điểm), **không lưu ảnh** |
| GV *Reset ảnh* | xoá file ảnh + `template_enc`/`enc_iv`/`image_path` = NULL, `status=DELETED`; `audit_log` |
| Mô hình đổi (`model_version` khác) | tính lại vector từ ảnh đăng ký đã mã hoá (lý do giữ ảnh đăng ký) |
| SV ra trường / rút môn | **không có quy trình riêng** — theo chốt §16 câu 5: không màn đồng ý; cơ chế xoá duy nhất là *Reset ảnh* của GV |
