# SQL-NOTES — ghi chú SQL (1 file duy nhất)

## Quy tắc (agent PHẢI tuân thủ)
1. Chỉ có **2 file SQL**: `schema.sql` (chỉ cấu trúc/code) và `sample-data.sql` (chỉ dữ liệu mẫu). Mọi thay đổi **sửa tại chỗ** hai file này. Cấm `schema_v2.sql`, `1.sql`, `2.sql`, thư mục migration.
2. Ứng dụng **không** tự tạo/sửa bảng và **không** tự nạp dữ liệu: `spring.jpa.hibernate.ddl-auto=validate`, không Flyway/Liquibase, không `data.sql`.
3. Bạn (chủ dự án) tự chạy SQL thủ công. Agent chỉ giữ hai file khớp với entity JPA; không tự điền dữ liệu mẫu trừ khi được yêu cầu.
4. Mỗi lần đổi schema: (a) sửa `schema.sql`; (b) thêm 1 dòng vào *Nhật ký thay đổi schema* bên dưới kèm câu `ALTER` để áp dụng lên DB đang có dữ liệu; (c) cập nhật skeleton `sample-data.sql` nếu cột/bảng mới cần dữ liệu mẫu; (d) ghi `CHANGELOG.md` (DB: có).

## Kết nối
| Mục | Giá trị |
|---|---|
| Host / Port | `localhost:3306` |
| Database | `qr_attend_exam` |
| User | `root` |
| Password | `1234566` |
| URL | `jdbc:mysql://localhost:3306/qr_attend_exam?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Ho_Chi_Minh&allowPublicKeyRetrieval=true&useSSL=false` |

## Cách chạy thủ công
```bash
mysql -u root -p < database/schema.sql          # tạo DB + bảng
mysql -u root -p < database/sample-data.sql     # nạp dữ liệu mẫu (sau khi bạn điền)
```
Làm lại từ đầu (local): bỏ comment dòng `DROP DATABASE` đầu `schema.sql`, chạy lại cả hai file.

## Tạo tài khoản ADMIN đầu tiên (thủ công)
Mật khẩu lưu **BCrypt**. Sinh hash bằng `tools/BcryptHashTool` (agent tạo ở P1.1, `[AGENT-ADDED]`) hoặc công cụ BCrypt bất kỳ (cost 10), rồi `INSERT` vào `users` trong `sample-data.sql` với `role='ADMIN'`.

## Quy ước dữ liệu
- Khoá chính `BIGINT AUTO_INCREMENT`; thời gian `DATETIME(3)`; enum lưu `VARCHAR` (JPA `@Enumerated(STRING)`); chuỗi tiếng Việt `utf8mb4`.
- MSSV luôn **UPPER + trim** trước khi lưu/so sánh.
- Danh sách giá trị enum nằm trong comment từng cột ở `schema.sql`.

## Nhật ký thay đổi schema (mới nhất ở trên)
| Ngày | Thay đổi | Câu ALTER cho DB đang có dữ liệu |
|---|---|---|
| 2026-10-28 (rev6) | `attendance_record.flags` nới `VARCHAR(100)` → `VARCHAR(160)` (R1.4c): cờ **cộng dồn** `OUT_OF_RANGE_NEAR, NO_GPS, LOW_ACCURACY, DEVICE_DUP, DEVICE_CONFLICT, NEW_DEVICE, NOT_IN_ROSTER, OUT_OF_RANGE` có thể dài ~102 ký tự. Ứng dụng TỰ nới khi khởi động (`SchemaPatch`, nếu cột đang ngắn hơn 160). Cũng trong đợt này `SchemaPatch` được tách mỗi bản vá một `try/catch` (N1). | `ALTER TABLE attendance_record MODIFY COLUMN flags VARCHAR(160) NULL;` *(tự chạy khi khởi động)* |
| 2026-10-26 (rev5) | `class_group`: thêm `status` (TEACHING/COMPLETED, mặc định TEACHING) và `completed_at` — trạng thái Đang dạy / Đã hoàn thành của lớp dạy. Ứng dụng TỰ thêm cột khi khởi động nếu thiếu (trước khi Hibernate validate). | `ALTER TABLE class_group ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'TEACHING' AFTER school_year, ADD COLUMN completed_at DATETIME(3) NULL AFTER status;` *(tự chạy khi khởi động)* |
| 2026-10-26 (rev4) | `attendance_session`: **bỏ** `allow_unlisted` (không còn SV vãng lai ở điểm danh QR; cột cũ có DEFAULT 1 nên để nguyên cũng không lỗi); thêm bảng `teacher_faculty` (khoa đang dạy bổ sung của giảng viên — ứng dụng TỰ tạo khi khởi động). Ứng dụng cũng tự xoá các `attendance_record` có `is_guest=1` còn sót. | `ALTER TABLE attendance_session DROP COLUMN allow_unlisted;` *(tuỳ chọn)* `DELETE FROM attendance_record WHERE is_guest = 1;` *(tự chạy khi khởi động)* — bảng `teacher_faculty` xem `schema.sql` nếu muốn tạo tay. |
| 2026-10-25 (rev3) | `subject`: thêm `total_sessions` (tổng số buổi nhập tay, mặc định 15); `course_section`: **bỏ** `geo_lat/geo_lng/geo_radius_m` (vị trí chỉ đặt theo từng buổi điểm danh), `term` đổi quy ước `{năm}-K1-D1`… (vẫn VARCHAR(20), dữ liệu cũ dạng `2026-1` vẫn hiển thị được). | `ALTER TABLE subject ADD COLUMN total_sessions INT NOT NULL DEFAULT 15 AFTER credits; UPDATE subject SET total_sessions = credits * 5; ALTER TABLE course_section DROP COLUMN geo_lat, DROP COLUMN geo_lng, DROP COLUMN geo_radius_m;` |
| 2026-10-24 (rev2) | `users`: `must_change_password`, `failed_login_count`, `lock_level`, `locked_until`; `course_section`/`attendance_session`/`exam`: `geo_*` (bán kính mặc định 20 m, sai số tối đa 30 m; bỏ `attendance_session.qr_rotate_seconds`); `attendance_record`: `lat/lng/accuracy_m/distance_m`, status `PENDING`; `exam_attempt`: `lat/lng/accuracy_m/distance_m/geo_flag/geo_override`, status `HOLD/DENIED`; `exam`: `count_soft_events`, `late_join_minutes`, `allow_unlisted` mặc định 0; `question_option.pin_last`. *(Chưa chạy schema rev1 thì chỉ cần chạy `schema.sql` mới, bỏ qua ALTER.)* | `ALTER TABLE users ADD COLUMN must_change_password TINYINT(1) NOT NULL DEFAULT 1 AFTER status, ADD COLUMN failed_login_count INT NOT NULL DEFAULT 0 AFTER must_change_password, ADD COLUMN lock_level INT NOT NULL DEFAULT 0 AFTER failed_login_count, ADD COLUMN locked_until DATETIME(3) NULL AFTER lock_level; ALTER TABLE course_section ADD COLUMN geo_lat DECIMAL(9,6) NULL AFTER attendance_base_score, ADD COLUMN geo_lng DECIMAL(9,6) NULL AFTER geo_lat, ADD COLUMN geo_radius_m INT NOT NULL DEFAULT 20 AFTER geo_lng; ALTER TABLE attendance_session DROP COLUMN qr_rotate_seconds, ADD COLUMN geo_required TINYINT(1) NOT NULL DEFAULT 1 AFTER allow_unlisted, ADD COLUMN geo_lat DECIMAL(9,6) NULL AFTER geo_required, ADD COLUMN geo_lng DECIMAL(9,6) NULL AFTER geo_lat, ADD COLUMN geo_radius_m INT NOT NULL DEFAULT 20 AFTER geo_lng, ADD COLUMN geo_max_accuracy_m INT NOT NULL DEFAULT 30 AFTER geo_radius_m; ALTER TABLE attendance_record ADD COLUMN lat DECIMAL(9,6) NULL AFTER user_agent, ADD COLUMN lng DECIMAL(9,6) NULL AFTER lat, ADD COLUMN accuracy_m INT NULL AFTER lng, ADD COLUMN distance_m INT NULL AFTER accuracy_m; ALTER TABLE exam ADD COLUMN count_soft_events TINYINT(1) NOT NULL DEFAULT 0 AFTER auto_submit_on_max, ADD COLUMN late_join_minutes INT NOT NULL DEFAULT 5 AFTER count_soft_events, ADD COLUMN geo_required TINYINT(1) NOT NULL DEFAULT 1 AFTER late_join_minutes, ADD COLUMN geo_lat DECIMAL(9,6) NULL AFTER geo_required, ADD COLUMN geo_lng DECIMAL(9,6) NULL AFTER geo_lat, ADD COLUMN geo_radius_m INT NOT NULL DEFAULT 20 AFTER geo_lng, ADD COLUMN geo_max_accuracy_m INT NOT NULL DEFAULT 30 AFTER geo_radius_m, ALTER COLUMN allow_unlisted SET DEFAULT 0; ALTER TABLE exam_attempt ADD COLUMN lat DECIMAL(9,6) NULL AFTER user_agent, ADD COLUMN lng DECIMAL(9,6) NULL AFTER lat, ADD COLUMN accuracy_m INT NULL AFTER lng, ADD COLUMN distance_m INT NULL AFTER accuracy_m, ADD COLUMN geo_flag VARCHAR(20) NULL AFTER distance_m, ADD COLUMN geo_override TINYINT(1) NOT NULL DEFAULT 0 AFTER geo_flag; ALTER TABLE question_option ADD COLUMN pin_last TINYINT(1) NOT NULL DEFAULT 0 AFTER is_correct;` |
| 2026-10-24 | Khởi tạo schema bản nháp (19 bảng) | — (tạo mới) |
