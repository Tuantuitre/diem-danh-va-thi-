# SQL-NOTES — Ghi chú vận hành Cơ sở dữ liệu

## 1. Lưu ý dữ liệu cũ Đợt S (2026-10-29)

### Hai lượt thi cũ của sinh viên Lê Anh Tuấn (MSSV 20231243)
- **Bản ghi**: `exam_attempt` có `id = 1` và `id = 2`
- **Tình trạng**: Bị lỗi `TransactionRequiredException` trước khi sửa Đợt S, bảng `attempt_answer` không có dòng nào, trạng thái bị ép nộp (`FORCED_BY_TEACHER`), điểm `0.00`. Hai lượt này không còn đáp án nên không thể cứu/chấm lại.
- **Hướng dẫn cho Chủ dự án**:
  - Chủ dự án có thể mở SQLyog / MySQL Workbench chạy lệnh xoá thủ công nếu muốn dọn sạch:
    ```sql
    DELETE FROM exam_event WHERE attempt_id IN (1, 2);
    DELETE FROM attempt_question WHERE attempt_id IN (1, 2);
    DELETE FROM attempt_answer WHERE attempt_id IN (1, 2);
    DELETE FROM exam_attempt WHERE id IN (1, 2);
    ```
  - Hoặc cho sinh viên Lê Anh Tuấn thi lại một lượt mới trên đề thi mới để có kết quả thật.
  - *Lưu ý: Agent tuyệt đối không tự động chạy lệnh xoá trên DB.*

## 2. Bổ sung cột Khóa (cohort) trong bảng student (S11)
- **Cột mới**: `student.cohort SMALLINT NULL` (phạm vi giá trị 1–99, đại diện cho K18, K19,...).
- Đã được cập nhật trong `database/schema.sql`, `database/sample-data.sql`, và tự động áp dụng qua `SchemaPatch.java` khi khởi động backend.
- Nếu triển khai trên DB cũ thủ công:
  ```sql
  ALTER TABLE student ADD COLUMN IF NOT EXISTS cohort SMALLINT NULL AFTER email;
  ```
- **Lưu ý kiểu dữ liệu**: Trong Java Entity `Student.java`, `cohort` được ánh xạ kiểu `Short` để khớp hoàn toàn với `SMALLINT` của MySQL/MariaDB khi Hibernate 6 chạy validation (`SchemaManagementException`).

## 3. Tự động khởi tạo DB 1-click khi chuyển máy mới (2026-11-12 — đồng bộ 2026-11-25)
- Kết nối mặc định trong `backend/src/main/resources/application.properties`: `localhost:3306/qr_attend_exam`, user `root`, mật khẩu mặc định `123456` (`DB_PASSWORD`), bật `createDatabaseIfNotExist=true`.
- Khi khởi chạy ứng dụng trên máy mới chưa có bảng `users`, `DatabaseConfig` và `SchemaPatch` sẽ **tự động thực thi** `db/schema.sql` + `db/sample-data.sql` trước bước `ddl-auto=validate` của Hibernate.
- Nhật ký thay đổi schema chi tiết xem tại `database/SQL-NOTES.md`.

---
