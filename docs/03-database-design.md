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
| Danh mục | `faculty`, `class_group`, `subject`, `student`, `class_student`, `course_section`, `ban_override` | `student` = danh sách SV (roster), không đăng nhập |
| Điểm danh | `attendance_session`, `attendance_record` | unique `(session_id, student_code)`; soft delete session |
| Đề thi | `exam`, `question`, `question_option` | `is_correct` chỉ ở server; soft delete exam |
| Lượt thi | `exam_attempt`, `attempt_question`, `attempt_answer` | unique `(exam_id, student_code)`; snapshot xáo câu |
| Giám sát | `exam_event`, `exam_message` | sự kiện + cảnh báo gửi SV |
| Truy vết | `audit_log`, `activity_log` | `audit_log`: sửa sau chốt, hiện đáp án; `activity_log`: nhật ký hoạt động hệ thống (đăng nhập, thao tác admin, thao tác GV) |

## 3. Nguyên tắc
- **Snapshot tên SV** (`full_name`, `student_code`) trong `attendance_record`/`exam_attempt` — sửa roster sau này không làm đổi lịch sử.
- `student_id` nullable: ~~SV ngoài danh sách (`is_guest=1`)~~ **[Đã bỏ hoàn toàn]** Không còn SV vãng lai ở bất kỳ bảng nào (D22): `is_guest` bị xoá khỏi `attendance_record` và `exam_attempt` ở R1.8 (DB cũ: `SchemaPatch` — xoá bản ghi điểm danh `is_guest=1`, giữ lượt thi cũ, rồi `DROP COLUMN`). `student_id` giữ `nullable` để không phải đổi schema cho dữ liệu cũ.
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

## 5. Đợt R — thay đổi DB đã lên kế hoạch (`PLANNED`, chưa đổi `schema.sql`)
> Nguồn: `AGENT_PROMPT_PHU_LUC_R.md` §4. **Không sửa `schema.sql` cho tới khi làm task tương ứng** (`08` Phase R). Quy tắc DB không đổi: chỉ `schema.sql` + `sample-data.sql` + `SQL-NOTES.md`; không Flyway; `ddl-auto=validate`. Mỗi cột/bảng mới phải đi cùng một khối trong `SchemaPatch` (kiểm `information_schema`, đã có thì bỏ qua) để **DB cũ tự cập nhật khi khởi động** — xem 5.5. Các dòng đánh dấu `[A…]` là phần agent bổ sung/suy ra, chờ chủ dự án xác nhận (`ARCHITECTURE.md` §7).

### 5.1 Cột mới
| Bảng | Cột | Kiểu / mặc định | Task | Ghi chú |
|---|---|---|---|---|
| `attendance_session` | `qr_rotate_seconds` | `INT NOT NULL DEFAULT 30` | R2.5 | `0` = QR cố định; hợp lệ `0` hoặc 10–300 `[A25]` |
| `attendance_session`, `exam` | `allow_manual_code` | `TINYINT(1) NOT NULL DEFAULT 1` | R2.3 | tắt → chỉ vào bằng QR |
| `attendance_session`, `exam` | `room_label` | `VARCHAR(80) NULL` | R2.3 | tên ca/phòng, hiển thị lớn |
| `attendance_session`, `exam` | `desktop_policy` | `VARCHAR(10) NOT NULL DEFAULT 'PENDING'` | R3.3 | `PENDING` \| `RELAXED` \| `BLOCK` |
| `exam` | `face_recheck_count` | `TINYINT NOT NULL DEFAULT 0` | R11.5 | 0–5 `[A26]` — phụ lục nhắc tính năng nhưng chưa liệt kê cột |
| `attendance_record`, `exam_attempt` | `device_class` | `VARCHAR(10) NULL` | R3.1 | `phone` \| `tablet` \| `desktop` \| `unknown`, **server** suy từ User-Agent |
| `attendance_record`, `exam_attempt` | `device_label` | `VARCHAR(60) NULL` | R12.1 | nhãn máy suy từ User-Agent ("iPhone · Safari"); hiển thị ở màn Rà soát |
| `attendance_record`, `exam_attempt` | `device_changed` | `TINYINT(1) NOT NULL DEFAULT 0` | R12.1 | `1` khi `deviceId` khác thiết bị đầu tiên của SV ("Thiết bị đã thay đổi so với lần đầu") |
| `attendance_record`, `exam_attempt` | `version` | `BIGINT NOT NULL DEFAULT 0` | R4.1 | `@Version` |
| `attendance_record`, `exam_attempt` | `face_status` | `VARCHAR(16) NULL` | R11.6 | `OK` \| `ENROLLED` \| `FACE_MISSING` \| `FACE_FAILED` \| `FACE_EXEMPT`; `NULL` khi `app.face.enabled=false` `[A27]` |
| `attendance_record`, `exam_attempt` | `face_score` | `DECIMAL(5,4) NULL` | R11.6 | điểm cosine của lần khớp gần nhất; GV thấy số, **không** thấy ảnh |
| `attendance_record` | `flags` | `VARCHAR(100)` → `VARCHAR(160)` | R1.4 | cờ cộng dồn: `OUT_OF_RANGE_NEAR`, `NO_GPS`, `LOW_ACCURACY`, `DEVICE_DUP`, `DEVICE_CONFLICT`, `NEW_DEVICE`, `NOT_IN_ROSTER`, `OUT_OF_RANGE` |
| `exam_attempt` | `first_join_ip`, `first_join_ua` | `VARCHAR(45)`, `VARCHAR(255)` | R5.3 | lần join đầu, để phát hiện chiếm lượt |
| `exam_attempt` | `lookup_code` | `CHAR(8)` → `CHAR(12)` *(chỉ khi cần)* | R5.4 | tuỳ entropy bộ sinh hiện tại (chưa xác minh) |
| `attempt_answer` | `client_seq` | `BIGINT NOT NULL DEFAULT 0` | R6.4 | chống đảo thứ tự khi gửi lại |

`exam.scoring_mode` **không** thêm (R5.5 đã chốt: `MULTIPLE` tất cả-hoặc-không).
`exam.allow_unlisted`, `exam_attempt.is_guest`, `attendance_record.is_guest` **bị bỏ** (R1.8, A19, D22; chủ dự án chốt 2026-10-27): xoá khỏi `schema.sql`; DB cũ → khối `SchemaPatch` theo thứ tự: (1) `DELETE FROM attendance_record WHERE is_guest=1`; (2) `exam_attempt.is_guest=1` **giữ nguyên**, chỉ log số dòng; (3) `DROP COLUMN` từng cột (`try/catch` riêng, chỉ khi `columnExists`). `DROP` không hoàn tác → `mysqldump` trước lần chạy đầu. Agent xác minh định nghĩa cột thật và mọi chỗ code/FE/tools còn đọc chúng trước khi xoá.

### 5.2 Bảng mới (phác thảo — DDL chính thức viết vào `schema.sql` khi làm task)
```sql
-- R2.2 · mã phòng 6 số duy nhất toàn hệ thống (PK = nguồn bảo đảm duy nhất)
CREATE TABLE IF NOT EXISTS active_join_code (
  code        CHAR(6)     NOT NULL PRIMARY KEY,
  kind        VARCHAR(12) NOT NULL,                 -- ATTENDANCE | EXAM
  ref_id      BIGINT      NOT NULL,
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uq_ajc_ref (kind, ref_id)              -- [A] mỗi buổi/đề đúng một mã
) ENGINE=InnoDB;

-- R11.7 · gắn thiết bị – MSSV xuyên buổi (theo giảng viên, A18)
CREATE TABLE IF NOT EXISTS student_device (
  id               BIGINT AUTO_INCREMENT PRIMARY KEY,
  student_code     VARCHAR(30) NOT NULL,
  teacher_id       BIGINT      NOT NULL,
  device_id        VARCHAR(64) NOT NULL,
  first_session_id BIGINT      NULL,
  device_label     VARCHAR(100) NULL,               -- [A28] "iPhone · Safari" suy từ UA, để GV nhận ra
  last_seen_at     DATETIME(3) NULL,                -- [A28]
  created_at       DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uq_sd (student_code, teacher_id, device_id),
  KEY ix_sd_device (device_id)                      -- tra DEVICE_DUP: 1 thiết bị nhiều MSSV
) ENGINE=InnoDB;

-- R11.1 · mẫu khuôn mặt — KHÔNG có API nào trả ảnh/vector
CREATE TABLE IF NOT EXISTS face_profile (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  student_code  VARCHAR(30)  NOT NULL,
  teacher_id    BIGINT       NOT NULL,
  image_path    VARCHAR(255) NULL,                  -- file .enc (AES-GCM) dưới data/face/; NULL khi DELETED
  template_enc  VARBINARY(4096) NULL,               -- vector đã mã hoá; NULL khi DELETED
  enc_iv        VARBINARY(16)   NULL,
  model_version VARCHAR(40)  NOT NULL,
  status        VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE',   -- ACTIVE | DELETED
  enrolled_at   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uq_fp (student_code, teacher_id)       -- reset = UPDATE về DELETED; đăng ký lại = UPDATE về ACTIVE (dùng lại dòng)
) ENGINE=InnoDB;

-- R11.5 · kết quả từng lần quét (KHÔNG lưu ảnh)
CREATE TABLE IF NOT EXISTS face_check (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  kind          VARCHAR(12) NOT NULL,               -- ATTENDANCE | EXAM | EXAM_RECHECK
  ref_id        BIGINT      NOT NULL,               -- session_id hoặc attempt_id
  student_code  VARCHAR(30) NOT NULL,
  result        VARCHAR(16) NOT NULL,               -- OK | ENROLLED | FAILED | MISSING | EXEMPT | UNAVAILABLE | LOW_QUALITY
  face_score    DECIMAL(5,4) NULL,
  flags         VARCHAR(60) NULL,
  model_version VARCHAR(40) NULL,
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY ix_fc_ref (kind, ref_id, student_code)        -- đếm số lần thử/buổi (max-attempts)
) ENGINE=InnoDB;

-- R11.9 · miễn quét
CREATE TABLE IF NOT EXISTS face_exemption (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  student_code  VARCHAR(30) NOT NULL,
  teacher_id    BIGINT      NOT NULL,
  scope         VARCHAR(16) NOT NULL,               -- UNTIL_REMOVED | SESSION | EXAM  (mặc định theo ngữ cảnh: SESSION/EXAM — A36)
  ref_id        BIGINT      NULL,                   -- session_id / exam_id khi scope != UNTIL_REMOVED
  reason        VARCHAR(255) NOT NULL,
  created_by    BIGINT      NOT NULL,
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  expires_at    DATETIME(3) NULL,
  removed_at    DATETIME(3) NULL,
  KEY ix_fe_student (teacher_id, student_code)
) ENGINE=InnoDB;
```
- `teacher_id` của các bảng khuôn mặt/thiết bị = **`course_section.teacher_id`** của buổi/đề (giảng viên sở hữu lớp học phần) `[A29]`; mẫu **không dùng chung** giữa giảng viên.
- Kiểu `VARBINARY(4096)`: vector 512 chiều × 4 byte = 2048 byte + thẻ GCM 16 byte → đủ chỗ; nếu mô hình chọn có chiều khác thì chỉnh khi làm R11.2.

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

### 5.7 Lịch sử rà soát (B7, R12) — không thêm bảng
Đọc từ: `attendance_record` / `exam_attempt` (`status`, `flags`, `device_label`, `device_changed`, `face_status`, `face_score`) ⨝ `attendance_session` (`session_no`, `course_section_id`) ⨝ `face_check` (**mọi** lần thử) ⨝ `student_device` (thiết bị đầu tiên) + `audit_log` (mốc Reset ảnh/Miễn quét). Index cần: `face_check (student_code, kind, created_at)` và `(kind, ref_id)`; `attendance_session (course_section_id, session_no)` (rà xem đã có). Một truy vấn join cho ma trận, không N+1. Dữ liệu lịch sử **không bị xoá** khi Reset ảnh/Miễn quét. Không có cột/ảnh khuôn mặt nào trong kết quả. Với thi: một dòng/lượt thi (`exam_attempt` ⨝ `face_check` với `kind` thi/quét lại), không có ma trận tăng dần.
