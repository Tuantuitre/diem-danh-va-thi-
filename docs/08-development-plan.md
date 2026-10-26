# 08 — Kế hoạch phát triển cho AI Agent

Agent tick `✅` khi **xong + đã cập nhật ARCHITECTURE.md/CHANGELOG.md/SQL-NOTES (nếu đổi DB)** (xem `AGENT_PROMPT.md` §4). Thứ tự phase là thứ tự làm; trong phase có thể song song backend/frontend.

## Phase 0 — Khởi tạo
- [x] P0.1 Tạo `backend/` (Maven, Java 17, Spring Boot 3, deps ở `AGENT_PROMPT` §2) và `frontend/` (Vite Vue3 TS). Gói gốc `com.qrattend`.
- [x] P0.2 `application.properties` theo `09` (DB root/123456, `ddl-auto=validate`, `server.address=0.0.0.0`, `app.public-base-url` tự dò IP LAN).
- [x] P0.3 Khung chung: `ApiError` + `GlobalExceptionHandler`, `PageResponse`, `TimeUtil`, CORS dev, Vite proxy `/api` `/ws`.
- [x] P0.4 Kiểm tra kết nối DB với schema đã chạy tay; `/api/v1/public/time` trả được; FE gọi được.
- [x] P0.5 HTTPS tự ký: script `tools/gen-cert` (keystore PKCS12, SAN = IP LAN), `server.ssl.*` `[AGENT-ADDED]`. **Spike bắt buộc**: trang thử `navigator.geolocation` trên **iPhone Safari + Android Chrome thật** qua `https://<IP>:8080`. Ghi kết quả vào `ARCHITECTURE.md` §7.1; nếu một nền tảng không lấy được vị trí → dừng, báo người dùng trước khi làm P3.
- **DoD**: `mvn spring-boot:run` + `npm run dev` chạy; mở từ điện thoại cùng Wi-Fi vào được.

## Phase 1 — Tài khoản & phân quyền
- [x] P1.1 Entity/Repo `users`; `BcryptHashTool` `[AGENT-ADDED]`; `JwtService`, `JwtFilter`, `SecurityConfig` (role ADMIN/TEACHER).
- [x] P1.2 `/auth/login|me|change-password`; **khoá tạm luỹ tiến** (`02` §4.2, cấu hình `app.auth.*`, UPDATE nguyên tử); **bắt đổi mật khẩu lần đầu** (claim `pwdChange`, `MUST_CHANGE_PASSWORD`); unit test chuỗi khoá 1→3→5→10→20→20.
- [x] P1.3 Admin: CRUD user, đổi role, **khoá/mở khoá thủ công** (`/status`, `/unlock`), reset mật khẩu (đặt lại `must_change_password`); `JwtFilter` từ chối tài khoản vừa bị khoá; FE `Users` hiện trạng thái khoá tạm + nút mở khoá (bảng live qua `/topic/entities/users`).
- [x] P1.4 FE: Login (đếm ngược khi bị khoá), màn đổi mật khẩu bắt buộc, router guard theo role, layout Admin/Teacher.
- **Test**: TEACHER gọi `/admin/**` → 403; ADMIN gọi `/attendance/**` → 403; sai 5 lần → 423 `ACCOUNT_TEMP_LOCKED`; admin mở khoá → đăng nhập được ngay.

## Phase 2 — Danh mục
- [x] P2.1 CRUD Faculty / ClassGroup / Subject (+ kiểm tra ràng buộc khi xoá).
- [x] P2.2 Student + roster lớp; **import Excel** (validate, báo lỗi từng dòng).
- [x] P2.3 CourseSection CRUD (mặc định `total_sessions = credits × 5`, kiểm tra sở hữu).
- [x] P2.4 FE các trang CRUD (DataTable dùng chung, form dialog, cập nhật tức thì, animation dòng).
- **Test**: GV A không thấy/không sửa course_section của GV B.

## Phase 3 — Điểm danh QR (lõi)
- [x] P3.1 Entity `attendance_session/record`; CRUD session; state machine (`02` §1.5) có unit test chuyển trạng thái hợp lệ/không hợp lệ.
- [x] P3.2 `qr_token` (SecureRandom 16 byte hex) **tĩnh** theo buổi; `join_code` 6 số (không trùng giữa các buổi OPEN); `/qr` trả `joinUrl` (dùng `app.public-base-url`, **https**) + PNG ZXing.
- [x] P3.3 Public check-in (`02` §1.6): roster match, guest, trùng, **geofence** (`GeoService.haversine`; `locationStatus` OK/OUT_OF_RANGE/MISSING/INACCURATE; ngoài phạm vi → `UNEXCUSED` + `OUT_OF_RANGE`; **thiếu GPS/sai số lớn → `PENDING` ô trống**; điểm danh lại nâng trạng thái), LATE/PRESENT, `device_id` + `DEVICE_DUP` `[AGENT-ADDED]`, rate-limit. Unit test haversine, ngưỡng 20 m/30 m và 4 nhánh.
- [x] P3.4 STOMP: `/topic/attendance/{id}` (RECORD_*, SESSION_STATE, COUNTERS).
- [x] P3.5 `complete` (auto UNEXCUSED cho roster chưa quét, giữ `PENDING`) · `reopen` · `finalize` **chặn nếu còn `PENDING`** (409 + `pendingRecordIds`), chốt = cộng buổi vào điểm danh toàn phần · `unlock`+audit `[AGENT-ADDED]`.
- [x] P3.6 CRUD thủ công bản ghi trong REVIEW (kiểm tra trạng thái cho phép sửa); chọn trạng thái cho ô `PENDING`.
- [x] P3.7 `AttendanceScoreService` (`02` §1.2) + endpoint `attendance-summary` + `ban_override` `[AGENT-ADDED]`; **unit test theo bảng ví dụ `02` §1.3**.
- [x] P3.8 FE: danh sách buổi, phòng live (QR + đếm + bảng live), chế độ chiếu, rà soát CRUD, bảng tổng hợp màu vàng/đỏ, trang SV `AttendanceJoin`.
- [x] P3.9 FE vị trí: form tạo buổi (*Lấy vị trí của tôi*, nhập tay toạ độ; bán kính chọn trong hộp thoại *Mở điểm danh* (preset 20/30/50/100 m hoặc nhập 5–500 m, sửa được khi buổi còn OPEN), lưu mặc định lớp học phần, công tắc `geo_required`); trang SV xin quyền vị trí + màn cảnh báo ngoài phạm vi + màn chờ xác nhận khi thiếu GPS; dòng cam/vàng + bộ đếm trên bảng live; banner "còn n ô chưa quyết định" và nút Chốt khoá ở REVIEW.
- **Test E2E**: GV đặt vị trí lớp → mở buổi → điện thoại **trong** 20 m quét → dòng mới < 1 s; điện thoại **ngoài** phạm vi → cảnh báo + ghi vắng; điện thoại **tắt GPS** → ô trống → hoàn thành → bấm Chốt bị chặn → chọn thủ công các ô trống → Chốt thành công và buổi xuất hiện trong bảng điểm danh toàn phần.

## Phase 4 — Xuất điểm danh
- [x] P4.1 Exporter interface + R1 (xlsx/docx/pdf) + font tiếng Việt.
- [x] P4.2 R2 tổng hợp chuyên cần (tô màu).
- [x] P4.3 FE nút xuất + trạng thái tải.
- **Test**: mở 3 định dạng, tiếng Việt đúng.


## Phase 5 — Soạn đề thi
- [x] P5.1 Entity exam/question/option; CRUD exam (soft delete) + câu hỏi bulk + reorder; chỉ sửa khi DRAFT.
- [x] P5.2 **Ẩn đáp án**: DTO GV che `isCorrect` khi `answers_hidden`; `answers/reveal` + audit `[AGENT-ADDED]`; FE tự che lại sau 15 s.
- [x] P5.3 `publish/unpublish` (sinh token, code; **bắt buộc có toạ độ nếu `geo_required`**), `/qr`, `PUT /exams/{id}/location`; bán kính GV chọn khi xuất bản (5–500 m).
- [x] P5.4 FE: danh sách đề, editor câu (kéo-thả), che/hiện đáp án, cấu hình bảo mật, QR.
- [x] P5.5 Xem trước đề kiểu SV (`/preview`) `[AGENT-ADDED]`.
- [x] P5.6 Import câu hỏi từ Excel (validate từng dòng) `[AGENT-ADDED]`.
- **Test**: response cho GV khi `answers_hidden=true` không chứa `isCorrect`.


## Phase 6 — Làm bài
- [x] P6.1 `join` (kiểm tra token, trạng thái, roster, **cấm thi** từ P3.7, thiết bị, **geofence**: không đạt → `HOLD`) → attempt + token (hash); `POST /attempts/me/location`, `allow-entry`, `deny-entry`; lobby live hiện SV `HOLD`.
- [x] P6.2 `AttemptTokenFilter` + Principal STOMP cho SV; lobby live `/topic/exam/{id}/lobby`.
- [x] P6.3 `ShuffleService` (`02` §2.3: Fisher–Yates + `SplittableRandom(seed)`, seed `SecureRandom`, `pin_last`) chạy khi lượt thi vào `IN_PROGRESS`, idempotent → `attempt_question`; `expires_at`; `EXAM_STARTED` broadcast; cho vào muộn tối đa `late_join_minutes`.
- [x] P6.4 `GET /attempts/me` (DTO SV không lộ đáp án) + `PUT answers` autosave idempotent + heartbeat.
- [x] P6.5 `submit` idempotent; scheduler tự nộp quá `expires_at`; `end` exam nộp hết; lượt còn `HOLD` → `DENIED`.
- [x] P6.6 **Chấm MCQ** (`02` §2.4) + trả điểm ngay; ESSAY chỉ "đã nộp". Unit test chấm điểm SINGLE/MULTIPLE/thang điểm.
- [x] P6.7 FE SV: Join → Lobby → Take (đồng hồ server, điều hướng câu, autosave) → Done.
- [x] P6.8 Unit test `ShuffleService` theo `02` §2.3 mục 9 (hợp lệ, cùng seed, đồng đều χ² 20 000 lần, `pin_last`, chấm đúng với thứ tự khác nhau) và `GeoService` cho thi.
- **Test**: reload giữa bài vẫn giữ thứ tự câu + đáp án; 2 SV thấy thứ tự khác nhau; sửa đồng hồ máy không kéo dài thời gian.

## Phase 7 — Chống gian lận & giám sát
- [x] P7.1 `exam_event` + endpoint `events` (batch, validate, debounce `counted`).
- [x] P7.2 `useExamGuard` (FE) đủ sự kiện ở `05` §1 + hàng đợi gửi bù.
- [x] P7.3 Publish `VIOLATION` tới GV + `WARNING` tới máy SV (`/user/queue/exam`) + modal ack.
- [x] P7.4 Màn giám sát GV: bảng attempts live, feed, lọc, timeline SV.
- [x] P7.5 Hành động GV: cảnh báo tuỳ ý, ép nộp 1/tất cả, auto-submit theo `max_violations`, `extend` (1 SV + cả bài `/extend`) + `reset` `[AGENT-ADDED]`.
- [x] P7.6 Phát hiện nhiều tab / đổi thiết bị / heartbeat mất.
- [x] P7.7 Timeline hành động (`05` §1.1): batch 5 s, không lưu nội dung bài làm; GV xem theo SV (realtime + sau khi thi).
- [x] P7.8 Nhóm sự kiện "mềm" chỉ cảnh báo, không tính vi phạm trừ khi `count_soft_events=1`.
- **Test**: SV chuyển tab → GV thấy trong < 1 s, SV thấy modal "n/N"; ép nộp → máy SV nộp ngay và trả về màn Done.

## Phase 8 — Chấm điểm, chốt, lịch sử, xuất
- [x] P8.1 Màn chấm tự luận (điểm từng câu + nhận xét, autosave), tổng điểm tự cộng.
- [x] P8.2 Sửa điểm tổng (lý do + audit); `finalize` (kiểm tra đã chấm đủ); `unlock`.
- [x] P8.3 Lịch sử thi theo GV (cây Khoa→Lớp→Môn→Bài thi→SV) + lịch sử điểm danh; lọc/tìm kiếm.
- [x] P8.4 Xuất R3/R4; `release-results` + `/public/results` `[AGENT-ADDED]`.
- [x] P8.5 Dashboard (ECharts): buổi điểm danh, tỷ lệ có mặt, phân bố điểm, cảnh báo chuyên cần `[AGENT-ADDED]`.
- **Test**: GV A không xem được lịch sử GV B; điểm sau chốt không sửa được nếu chưa unlock.

## Phase 9 — Hoàn thiện
- [x] P9.1 Animation theo `06` §7; `prefers-reduced-motion`; skeleton/empty/error mọi view.
- [x] P9.2 Mobile polish trang SV (cỡ chạm ≥ 44 px, không zoom khi focus input).
- [x] P9.3 Kiểm thử tải: script mô phỏng 150 SV join + autosave + events; đo độ trễ event, CPU/RAM.
- [x] P9.4 Đóng gói: build FE vào `static/`, 1 jar, script `run-local.bat|sh`, hướng dẫn LAN trong `09`.
- [x] P9.5 Rà soát tài liệu: ARCHITECTURE.md đúng code, bảng "Tính năng do agent bổ sung" đầy đủ, CHANGELOG gọn.
- [x] P9.6 E2E 4 luồng: điểm danh, thi MCQ, thi tự luận, vi phạm → ép nộp; chạy checklist nghiệm thu `AGENT_PROMPT.md` §8.

## Phase 10 — Mở rộng & Hoàn thiện thực chiến

### Sub-phase 10.0 — Sửa lỗi khẩn cấp
- [x] P10.0.1 Fix lỗi tạo buổi điểm danh mới bị lỗi 500 Internal Server Error (kiểm tra sequence/unique constraint/validation/geo/FK `created_by`).

### Sub-phase 10.1 — Audit Trail + Thống kê + Tối ưu UI/UX
- [x] P10.1.1 Hệ thống theo dõi hành vi (Activity Log): bảng `activity_log`, `ActivityLogService`, `ActivityLogController` (`/api/v1/admin/activity-log`), trang FE `ActivityLog.vue` (tab Đăng nhập, Admin, Giảng viên).
- [x] P10.1.2 Thống kê báo cáo Giảng viên (cấm thi, đủ điều kiện, điểm số, trung bình lớp) kèm xuất 3 định dạng Excel/PDF/Word (R5, R6) qua `/api/v1/reports/**` và trang FE `Reports.vue`.
- [x] P10.1.3 Sửa UI Khoa (Faculties): bỏ nút Sửa/Xóa; thêm nút "Xem chi tiết" điều hướng sang danh sách môn học của khoa; hỗ trợ Admin gán khoa cho GV.
- [x] P10.1.4 Sửa UI Môn học (Subjects): thêm nút tạo môn học, thêm 2 nút điều hướng tới Lớp học phần và Lớp dạy, drawer xem chi tiết môn học & sinh viên.
- [x] P10.1.5 Sửa UI Lớp & Sinh viên: đổi tên "Lớp sinh hoạt" thành "Lớp dạy", thêm nút Sửa SV trực tiếp trong drawer của Classes; mục Students có đầy đủ Thêm/Sửa/Xóa và hiển thị cột thông tin Lớp.
- [x] P10.1.6 Sửa UI Lớp học phần (CourseSections): sửa lỗi responsive cột "Điểm gốc" (`attendance_base_score`) bị tràn/cắt chữ.

### Sub-phase 10.2 — Vai trò Quản lý khoa (MANAGER) & Dashboard
- [x] P10.2.1 Bổ sung role `MANAGER` vào backend: gắn bắt buộc `faculty_id`, `ManagerController` + `ManagerService` đọc dữ liệu giới hạn theo khoa, cập nhật `WebSecurityConfig`.
- [x] P10.2.2 Frontend Dashboard Khoa (`ManagerLayout.vue`): 4 thẻ thống kê khoa, biểu đồ tròn ECharts (tỷ lệ điểm danh, tỷ lệ cấm thi), biểu đồ cột ECharts (phổ điểm, so sánh các lớp) có drill-down chi tiết danh sách sinh viên.
- [x] P10.2.3 Router guard phân quyền cho MANAGER (`/manager/**`) và cập nhật modal tạo/sửa người dùng của Admin cho phép tạo tài khoản MANAGER gắn Khoa.


