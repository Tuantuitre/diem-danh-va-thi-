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
- `student_id` nullable: SV ngoài danh sách (`is_guest=1`) vẫn có bản ghi; GV có thể "gộp" vào SV thật khi rà soát.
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
