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
- [x] P5.2 **Bảo mật đáp án *(cập nhật 2026-11-19)***: DTO phía SV tuyệt đối không bao giờ chứa `isCorrect`/`referenceAnswer`; phía Giảng viên soạn đề (`ExamEditor`, `GET /exams/{id}/questions`) luôn trả đầy đủ đáp án đúng (`forceIncludeAnswers=true`) để nhập Excel và soạn đề trực quan (bỏ cơ chế tự che 15 s phía GV; `answers_hidden` chỉ áp cho `/preview`).
- [x] P5.3 `publish/unpublish` (sinh token, code; **bắt buộc có toạ độ nếu `geo_required`**), `/qr`, `PUT /exams/{id}/location`; bán kính GV chọn khi xuất bản (5–500 m).
- [x] P5.4 FE: danh sách đề (`ExamList`), editor câu (`ExamEditor`, kiểm tra tuần tự Câu 1→N, câu `ESSAY` không bắt buộc đáp án), cấu hình bảo mật, QR.
- [x] P5.5 Xem trước đề kiểu SV (`/preview`) `[AGENT-ADDED]`.
- [x] P5.6 Import câu hỏi từ Excel (validate từng dòng, hiển thị sẵn đáp án đúng sau khi nhập) `[AGENT-ADDED]`.
- **Test**: response cho SV (`/public/attempts/me`) không bao giờ chứa `isCorrect`/`referenceAnswer`; response cho GV soạn đề trả đủ `isCorrect`.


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

---

# Phase R — Đợt R: Review · Vào phòng · Đồng thời · Go-live qua Cloud Tunnel · Khuôn mặt (`COMPLETED` — giữ khoá R9, cập nhật 2026-11-25)

> Nguồn chuẩn: `AGENT_PROMPT_PHU_LUC_R.md` (ghi đè `AGENT_PROMPT.md` §1 "internet", §3.12 "không QR xoay", D1–D6). Bản đồ kiến trúc: `ARCHITECTURE.md` §9–§18. Luật: `02` §7. DB: `03` §5. API: `04` §10. Bảo mật: `05` §7–§8. Frontend: `06` §9. Xuất file: `07` §4. Chạy/kiểm thử: `09` §5–§8.
> Mọi quy tắc cứng `AGENT_PROMPT.md` §3, quy trình tài liệu §4, DoD §5 **vẫn áp dụng**. Chỉ **tick `[x]`** khi code chạy + test đạt + đã cập nhật ARCHITECTURE/CHANGELOG (+ `SQL-NOTES.md`, `schema.sql`, `SchemaPatch` nếu đổi DB).

## Thứ tự làm & phụ thuộc
```
R1 → R2 → R3 → R4 → R5 → R6 → R11 → R7 → R8 → R10          (R9 KHOÁ — chỉ mở khi chủ dự án gõ đúng: KÍCH HOẠT R9)
```
| Phụ thuộc | Lý do |
|---|---|
| R2.4 cần `ClientIpResolver` | làm **bản tối thiểu** ở R2.4 (`getRemoteAddr()`), hoàn thiện ở R7.2 (A14) |
| R6.4 mở rộng upsert của R4.3 | `client_seq` nằm trong câu `INSERT … ON DUPLICATE KEY UPDATE … WHERE` |
| R5.1 dựa R4 | vào lại bài phải khoá attempt (R4.4) |
| R11 dựa R1 (B1), R2.5 (`captureNonce`, `checkInTicket`), R3.2 (màn chặn camera) | thứ tự kiểm tra server: rate limit → token → B1 → GPS → mặt → ghi |
| R7.9 dựa R11.2 | script tunnel khởi động `face-service` |
| R8 sau R1–R7 + R11 | T1–T18; kết quả ghi `docs/09` §8 |

## Việc nền dùng chung (làm kèm task đầu tiên chạm tới — ghi `[AGENT-ADDED]` nếu chưa có trong phụ lục)
| # | Việc | Làm kèm | Vì sao (đã xác minh trong code 2026-10-27) |
|---|---|---|---|
| N1 | Tách `SchemaPatch`: thêm `tableExists`, `indexExists`; **mỗi patch một `try/catch` riêng**; có thể chạy `CREATE TABLE IF NOT EXISTS`; sửa lệch thư mục/package (file nằm `com/qrattend/` nhưng khai báo `package com.qrattend.catalog`) | R1.4 (đổi DB đầu tiên) | hiện chỉ có `columnExists` + 2 `ALTER` cho `class_group`, **một** `try/catch` bao tất cả → lỗi ở patch đầu làm mất các patch sau |
| N2 | `ErrorCode` mới: `IDENTITY_MISMATCH`(422) · `JOIN_CODE_INVALID`(404) · `SERVER_BUSY`(503) · `FACE_BUSY`(503) · `FACE_UNAVAILABLE`(503) · `DEVICE_NOT_ALLOWED`(403); `AppException` hỗ trợ header `Retry-After` + `extra.retryAfterSeconds` | R1.2 / R4.6 | enum hiện không có các mã này; `ApiError` đã có trường `extra` |
| N3 | Mở rộng `AppProperties`: `rateLimit.*`, `qr.*`, `public.*`, `face.*`, `exam.essayMaxChars`, `exam.heartbeatGraceSeconds`, `device.crossSessionEnforce` (D7, mặc định `false`) | R2.4 | hiện `RateLimit` chỉ có `publicPerMinute` |
| N4 | Khung test đồng thời dùng chung (chạy N luồng, đếm mã trả về, đọc `SHOW ENGINE INNODB STATUS`, bật `innodb_print_all_deadlocks`) | R4 (dùng lại ở R8) | tránh viết lại 2 lần |
| N5 | `.gitignore` bổ sung (`runtime/`, `data/face/`, `.env`, `config/keystore.p12`, `face-service/.venv/`, thư mục mô hình) | task đầu tiên tạo thư mục tương ứng (R11.1/R7.9) | hiện `.gitignore` chỉ có 4 dòng (`backend/target/`, `*.jar`, `frontend/node_modules/`, `frontend/dist/`) |

- [x] R10.0 `[AGENT-ADDED]` Tài liệu hoá kế hoạch Đợt R vào `ARCHITECTURE.md` §9–§18 và `docs/01`–`docs/10` (2026-10-27). **Chưa có code.**

## R1 — Định danh & sức chứa (B1, B2, B3)
- [x] R1.1 `common/NameNormalizer`: `normalize(String)` + `matches(a,b)` (luật `02` §7.1). Unit test ≥ 12 ca: có dấu/không dấu, hoa/thường, khoảng trắng đầu/cuối/giữa, tab/NBSP, `Đ`/`đ`, tên nhiều từ, chuỗi rỗng/null (→ không khớp), NFD nhập từ bàn phím Mac (dấu rời) so với NFC, tên chỉ khác một ký tự (không khớp).
- [x] R1.2 `AttendanceCheckInService.checkIn`: `CheckInRequest.fullName` **bắt buộc**; so khớp B1 **trước** mọi truy vấn tạo bản ghi. Thay khối roster hiện tại (đang ném `FORBIDDEN` kèm **chính MSSV** trong message → lộ MSSV có/không trong lớp). Lỗi chung `IDENTITY_MISMATCH` (422, cùng thông báo/hình dạng cho mọi nguyên nhân). Xong khi: T7 đạt.
- [x] R1.3 `ExamAttemptService.joinExam`: cùng B1; nguồn danh sách = logic roster hiện có của đề; **Bỏ hẳn `exam.allow_unlisted`** (A19, chủ dự án chốt 2026-10-27): xoá khỏi entity/DTO/UI/`schema.sql`; DB cũ thêm khối `SchemaPatch` `DROP COLUMN` khi cột còn tồn tại (kiểm tra bằng `information_schema`, `try/catch` riêng); agent xác minh định nghĩa cột thật và mọi chỗ code/FE còn đọc nó trước khi xoá.
- [x] R1.4 (a) **Cờ cộng dồn**: nhánh "nâng cấp" của `checkIn` hiện `record.setFlags(flagsStr)` ghi đè cờ cũ → gộp `Set` rồi ghi. (b) Cùng MSSV, **bản ghi đã có `deviceId` khác** → `409 DEVICE_MISMATCH` + sự kiện WS `DEVICE_ALERT` cho GV + thêm cờ `DEVICE_CONFLICT` vào bản ghi cũ, **không đổi trạng thái** `[ASSUMPTION A32]`. (c) `attendance_record.flags` → `VARCHAR(160)` nếu tổng cờ cộng dồn có thể vượt 100 (đếm: `OUT_OF_RANGE_NEAR`, `NO_GPS`, `LOW_ACCURACY`, `DEVICE_DUP`, `DEVICE_CONFLICT`, `NEW_DEVICE`, `NOT_IN_ROSTER` …). Làm kèm **N1**.
- [x] R1.5 Bất biến B2 + test: không thể có > sĩ số bản ghi (service + `uq_ar`/`uq_attempt` đã có); SV bị xoá khỏi danh sách giữa chừng → bản ghi (buổi chưa `FINALIZED`) gắn cờ `NOT_IN_ROSTER` + WS `ROSTER_CHANGED`, GV thấy banner khi rà soát. Hook ở nơi xoá `class_student`.
- [x] R1.6 `GeoService`: thêm vùng đệm (`02` §7.2). Giữ chữ ký `evaluate(lat,lng,radius,maxAcc,sLat,sLng,acc)`; thêm `LocationStatus.OUT_OF_RANGE_NEAR`; `OUT_OF_RANGE` chỉ khi `d > 2r`. `checkIn`: `OUT_OF_RANGE_NEAR` → `PENDING` + cờ; thi → `HOLD` + `geo_flag=OUT_OF_RANGE_NEAR` (A13). Test: `r=20` → 15/35/60 m; biên `d==r`, `d==2r`, `accuracy==A`; `desktop_policy=RELAXED` chỉ nới sai số (A24). Cập nhật `AttendanceJoin.vue`/`ExamPublicFlow.vue` có màn "hơi xa, chờ GV xác nhận".
- [x] R1.7 Frontend: 2 ô bắt buộc (họ tên, MSSV), `trim`, `autocomplete="off"`, hiện lỗi chung `IDENTITY_MISMATCH` (không chỉ trường nào sai), vô hiệu nút khi trống; **bỏ** logic "tự điền tên khi MSSV có trong roster" (làm lộ danh sách).
- **Xong R1 khi**: `NameNormalizerTest`, `GeoServiceTest` (vùng đệm), integration T7 đạt; `docs/02` §7.1–§7.4 khớp code.

## R2 — Vào phòng: QR + mã 6 số + nhiều ca đồng thời (B4, D2, D3)
- [x] R2.1 `app.join-by-code-enabled=true` mặc định (hiện `false`). Trang công khai `/join` 2 tab (**Quét/Mở link** · **Nhập mã 6 số**); `POST /api/v1/public/join/resolve {code}` → `{kind, token, title, subject, className, roomLabel, status}`; sai/đã đóng/tắt nhập tay → `JOIN_CODE_INVALID` **một thông báo chung**; link ngắn `/j/{code}` ≡ nhập mã (route SPA, `SpaWebMvcConfig` phải fallback `/j/**`, `/join`).
- [x] R2.2 `join/JoinCodeService` + bảng `active_join_code(code CHAR(6) PK, kind, ref_id, created_at)` (+ `UNIQUE (kind, ref_id)`). `SecureRandom`; `INSERT` va chạm PK → sinh lại ≤ 20 lần; **không** `existsBy…` rồi `save`. Cấp: `DRAFT→OPEN` / `publish`; xoá: `OPEN→REVIEW`, xoá mềm, `unpublish`, `end`, xoá; mở lại `REVIEW→OPEN` cố giữ mã cũ (A17); job dọn dòng mồ côi lúc khởi động. Test va chạm: 2 luồng cùng lấy mã (ép trùng bằng RNG giả).
- [x] R2.3 Cột `room_label VARCHAR(80)` + `allow_manual_code TINYINT(1) DEFAULT 1` (điểm danh + đề). GV đặt tên ca/phòng, **hiển thị lớn** cạnh QR/mã (`AttendanceSessionView`, `AttendancePresent`, `ExamRoom`) và trên màn xác nhận SV.
- [x] R2.4 **Rate limit thật** (`ratelimit/RateLimitService`): `ConcurrentHashMap` + dọn định kỳ, không thêm thư viện; khoá theo `clientIp` và theo `code`/token; áp cho `resolve`, `check-in`, `join`, `public/results`; vượt → **429 + `Retry-After`**, khoá luỹ tiến **1/3/5/10 phút**; thông số `app.rate-limit.*` (N3). Kèm `ClientIpResolver` **bản tối thiểu** (A14). Test: T6 (11 lần sai/phút → 429; bậc khoá tăng đúng; hết khoá thì reset).
- [x] R2.5 **QR xoay (điểm danh)**: `join/RotatingQrService` (A15): token `{sessionId}.{slice}.{mac}`; chấp nhận slice hiện tại + liền trước + grace; cột `qr_rotate_seconds INT NOT NULL DEFAULT 30` (`0` = cố định; hợp lệ `0` hoặc 10–300 — A25); `checkInTicket` ký ~3 phút (`app.checkin-ticket-ttl-seconds=180`); `captureNonce` một lần (A16). GV: `GET …/qr` trả `{token, joinUrl, validUntil, serverNow}`; màn GV tự tải token mới tại `validUntil` (REST, không cần WS) + đếm ngược. Test: slice hiện tại/trước hợp lệ; slice cũ hơn / token giả (đổi 1 byte) / `sessionId` khác → `TOKEN_INVALID` (`extra.reason=QR_ROTATED|FORGED`); ticket hết hạn/đã dùng.
- [x] R2.6 **Thi**: `join_token` cố định theo đề (không xoay); chỉ vào được khi `PUBLISHED/RUNNING`; `resolve` trả `joinToken` cho đề.
- **Xong R2 khi**: 2 ca chạy song song bằng 2 mã khác nhau, `resolve` đúng ca (T6); tài liệu ghi rõ "đường vòng có chủ ý" (`02` §7.3).

## R3 — Thích nghi theo thiết bị SV (laptop / Android / iPhone)
- [x] R3.1 `composables/useDeviceProfile`: `os`, `formFactor` (iPad giả Mac → `maxTouchPoints`), `browser`, `inAppBrowser` (Zalo, Facebook, Messenger, Instagram, TikTok, Line), `isSecureContext`, `hasGeolocation`, `fullscreenSupported`, `hasCamera`, quyền vị trí (`navigator.permissions.query`). Gửi bản rút gọn kèm check-in/join. **Server tự phân loại `device_class` từ User-Agent** (`device/UserAgentClassifier`, không tin client) → cột `device_class VARCHAR(10)` ở `attendance_record` và `exam_attempt`. Test bảng UA mẫu (iPhone Safari, iPadOS desktop-mode, Android Chrome, Windows Edge, macOS Safari, Zalo in-app).
- [x] R3.2 **Màn chặn trước form** (`components/DeviceGate.vue`, hướng dẫn theo OS, tiếng Việt, bảng chuỗi ở `06` §9.4): không HTTPS; trình duyệt nhúng → nút **Sao chép link** + "Mở bằng Chrome/Safari" (Android: link `intent://`); quyền vị trí bị từ chối; (R11.8) quyền camera bị từ chối.
- [x] R3.3 `desktop_policy VARCHAR(10) NOT NULL DEFAULT 'PENDING'` (điểm danh + đề): `PENDING` (thi → `HOLD`) · `RELAXED` (sai số tối đa 150 m) · `BLOCK` (`DEVICE_NOT_ALLOWED`). Áp khi `device_class=desktop`; điện thoại/tablet nghiêm ngặt như cũ.
- [x] R3.4 iPhone không có Fullscreen API → bỏ `requireFullscreen` phía SV và **không** tính vi phạm "thoát toàn màn hình"; dựa vào `visibilitychange/blur`. Wake Lock API (nếu có) giữ sáng màn khi thi trên mobile; mất khoá khi tab ẩn → xin lại khi `visible`.
- [x] R3.5 Responsive: bỏ `maximum-scale/user-scalable=no`; thêm `viewport-fit=cover`, `100dvh`, safe-area; 1 cột `<640px`, 2 cột (câu hỏi + bảng điều hướng) `≥1024px`; vùng bấm ≥ 44 px; kiểm thử 360×640, 390×844, 768×1024, 1366×768, 1920×1080.
- [x] R3.6 Laptop không có "quét QR bằng điện thoại": `/join` nhập mã 6 số hoặc **quét webcam** (`BarcodeDetector` nếu có; fallback thư viện nhỏ — chọn, ghi lý do + dung lượng vào ARCHITECTURE §17 trước khi thêm, quy tắc cứng §3.9).
- [x] R3.7 Điểm danh/thi trên mọi thiết bị dùng **cùng** API; khác biệt chỉ ở policy (R3.3) và UI (R3.2/R3.4).

## R4 — Đồng thời & deadlock (backend) — quy ước khoá: **exam → attempt → answer**
- [x] R4.1 `@Version Long version` + `@DynamicUpdate` cho `ExamAttempt`, `AttendanceRecord` (`version BIGINT NOT NULL DEFAULT 0`). Hiện không có `@Version/@Lock/@DynamicUpdate` (theo rà soát trước; xác minh lại khi làm).
- [x] R4.2 `heartbeat`, đếm vi phạm, `lastActivity`, **`ExamAttemptScheduler.checkMissedHeartbeats`** (hiện `findBy… → setOnline(false) → save` cả entity): đổi sang `UPDATE` có điều kiện nguyên tử (`… WHERE id=? AND status IN ('JOINED','IN_PROGRESS')`, `violation_count = violation_count + 1`).
- [x] R4.3 `saveAnswer`: tx ngắn — `PESSIMISTIC_WRITE` attempt → kiểm tra trạng thái/hết giờ → upsert `attempt_answer` (`INSERT … ON DUPLICATE KEY UPDATE`, dựa `uq_answer`). `submitExam` khoá attempt trước → tuần tự với `saveAnswer`.
- [x] R4.4 `getAttemptInfo`: `JOINED→IN_PROGRESS` + xáo trong tx khoá attempt; `startedAt`/`shuffleSeed` chỉ đặt khi còn `null`; xáo một lần (2 tab / F5 liên tiếp không sinh trùng `attempt_question`).
- [x] R4.5 `joinExam`/`checkIn`: bắt `DataIntegrityViolationException` **trong service** → đọc lại và trả bản ghi hiện có (idempotent, B2). Hiện handler toàn cục trả 409 chung cho lỗi này — chỉ là lưới cuối, không phải cách xử lý chính.
- [x] R4.6 `common/TxRetry` (không thêm thư viện): ≤ 3 lần, backoff ngẫu nhiên 10–50 ms với `DeadlockLoserDataAccessException`, `CannotAcquireLockException`, `PessimisticLockingFailureException`; hết lượt → **503 `SERVER_BUSY` + `Retry-After: 1`**; `OptimisticLockingFailureException` → 409. Cập nhật `GlobalExceptionHandler` (hiện các lỗi khoá rơi vào `Exception` → 500).
- [x] R4.7 `endExam` + scheduler tự nộp: lấy `attemptId` **tăng dần**, mỗi bài 1 tx `REQUIRES_NEW` (bean riêng, tránh self-invocation); lỗi → log + danh sách thử lại; không nộp/chấm cả lớp trong một tx. (Scheduler hiện nạp entity rồi gọi `submitExam(entity)` — đổi sang truyền `attemptId`.)
- [x] R4.8 Không gọi WebSocket/IO trong transaction: `@TransactionalEventListener(phase = AFTER_COMMIT)` (hiện `checkIn` publish ngay trong `@Transactional`).
- [x] R4.9 `saveAnswer` kiểm tra: `questionId` ∈ `attempt_question` của lượt; `selectedOptionIds` thuộc câu (SINGLE ≤ 1); `essayText` ≤ `app.exam.essay-max-chars` (20000) → 400. Chấm: đáp án hỏng (parse lỗi) = 0 + log, không làm hỏng cả lần nộp.
- [x] R4.10 Rà index nóng (`attempt` theo token, `answer` theo `(attempt_id, question_id)`, `record` theo `(session_id, student_code)`); chỉnh `hikari.maximum-pool-size` (hiện 60), `connection-timeout` (hiện 20000), `tomcat.threads.max` (hiện 200) **dựa trên số đo R8**; ghi kết luận vào `docs/09` §8.
- **Xong R4 khi**: T3, T4, T5 đạt trên MySQL thật; mục LATEST DETECTED DEADLOCK trống.

## R5 — Luồng thi (nghiệp vụ)
- [x] R5.1 `joinExam` theo B5 (`02` §7.5): (1) đã có lượt → B1, `deviceId`; `SUBMITTED` → báo đã nộp; `IN_PROGRESS` → token mới (vô hiệu token cũ), **bỏ qua `late_join_minutes`**; (2) chỉ lượt **mới** bị `late_join_minutes`.
- [x] R5.2 `DEVICE_MISMATCH`: thông báo rõ + nút "Yêu cầu giáo viên mở khoá thiết bị" (`POST /public/attempts/me/device-unlock-request`) → WS `DEVICE_UNLOCK_REQUESTED`; GV chấp nhận (`unlock-device`) → đặt lại thiết bị + `audit_log`. `[AGENT-ADDED NEW-018]`. **[D20]** Ở thi chỉ phát sinh khi SV đang `FACE_EXEMPT` đổi thiết bị; còn SV thường vào lại được sau B1 + quét mặt lại (cờ `NEW_DEVICE` + `DEVICE_ALERT`).
- [x] R5.3 Lưu `first_join_ip/first_join_ua` (lần join đầu); join lần 2 khác thiết bị → cảnh báo GV (phát hiện chiếm lượt bằng MSSV người khác).
- [x] R5.4 `public/results`: rate limit (R2.4); kiểm tra entropy `lookup_code` (cột `CHAR(8)`; **chưa xác minh bảng ký tự của bộ sinh** — nếu < ~40 bit thì tăng độ dài, đổi `CHAR(12)`).
- [x] R5.5 **Đã chốt**: `MULTIPLE` giữ tất cả-hoặc-không; không `scoring_mode`, không chấm từng phần.
- [x] R5.6 Ngưỡng heartbeat (A33): `app.exam.heartbeat-timeout-seconds` (hiện 20, **scheduler đang hard-code 20 và không đọc property**) → đọc từ cấu hình; thêm `heartbeat-grace-seconds=45`. < 20 s: bình thường; 20–45 s: "mất tín hiệu" (vàng, không ghi gì); > 45 s: offline + sự kiện `NETWORK` (INFO, `counted=0`). Rà `useExamGuard` để chắc **không** có đường nào biến mất mạng thành vi phạm tính điểm.

## R6 — Lưu nháp & chống mất dữ liệu
- [x] R6.1 `localStorage` khoá `qae:attempt:{examId}` = `{attemptToken, deviceId, studentCode, fullName, expiresAt}` (thay `sessionStorage`); hết hạn = `expiresAt + 10 phút`; xoá khi đã nộp.
- [x] R6.2 **Outbox** `qae:draft:{attemptId}` = `{questionId: {value, seq, ts, synced}}`: ghi local **đồng bộ ngay** (essay throttle ~300 ms) → gửi; thành công `synced=true`; lỗi mạng/5xx/503/408/429 → backoff 1→2→4… ≤ 15 s; 4xx khác không thử lại.
- [x] R6.3 Flush: `online`, `visibilitychange→visible`, `pagehide`, `beforeunload` (`fetch(…, {keepalive:true})` kèm `X-Attempt-Token`; **không** `sendBeacon`), mỗi 10 s; bắt buộc flush trước khi đổi câu/nộp.
- [x] R6.4 `clientSeq` đơn điệu theo từng câu; `attempt_answer.client_seq BIGINT NOT NULL DEFAULT 0`; upsert `… WHERE client_seq < :seq`; bản cũ đến muộn → 200 `stale:true`.
- [x] R6.5 Vào lại: gộp draft local chưa `synced` với server theo `seq`; banner "Đã khôi phục bài làm"; chỉ báo `Đã lưu lúc hh:mm:ss` / `Đang lưu…` / `Mất kết nối — bài được lưu tạm trên máy, đừng đóng trang`.
- [x] R6.6 Nộp: còn draft chưa đồng bộ → flush ≤ 10 s; vẫn không được → nộp kèm **toàn bộ `answers[]` + `seq`**; server upsert + chấm trong **cùng tx** (có khoá attempt).
- [x] R6.7 `beforeunload` cảnh báo khi còn draft chưa đồng bộ. Điểm danh: mất mạng khi gửi → nút "Thử lại" (idempotent nhờ R4.5).
- **Xong R6 khi**: T8 đạt (F5, đóng/mở tab, tắt Wi-Fi 30 s, kill trình duyệt Android).

## R11 — Xác minh khuôn mặt (B6, D5) — làm sau R6, trước R7
- [x] R11.1 Lưu trữ ẩn: ảnh đăng ký (file dưới `data/face/`) + vector (DB) **AES-GCM**; khoá `FACE_DATA_KEY` (env) hoặc tự sinh `data/face/.key` (cảnh báo log, gitignore); **không endpoint nào trả ảnh/vector**; DTO không chứa; ảnh không vào file xuất/log; lần quét sau không lưu ảnh (`face_check` chỉ kết quả + điểm). Làm kèm **N5**.
- [x] R11.2 `face-service/` (FastAPI + ONNX Runtime CPU, `127.0.0.1:8099`, secret nội bộ, `app.face.python-workers` worker): `main.py`, `requirements.txt`, `README.md`, `run-face-service.bat/.sh` (tự tạo venv). Đúng 1 mặt (0 hoặc ≥ 2 → từ chối); chất lượng cơ bản; vector; cosine. **Không** liveness. **Agent không tự bịa đường dẫn/link mô hình**; không tải được → ghi hướng dẫn cho chủ dự án trong `README.md`; ghi giấy phép từng mô hình (ARCHITECTURE §13/§17). Spring: `face/FaceClient` timeout ~3 s, `app.face.max-concurrency`, vượt → 503 `FACE_BUSY` + `Retry-After`. `face-service` tắt → `UNAVAILABLE`, điểm danh/thi **vẫn nhận** và ghi `FACE_MISSING`, GV thấy cảnh báo. Benchmark p95 < 500 ms.
- [x] R11.3 Đăng ký tự động: lần đầu của (MSSV, GV), sau B1 + GPS, chất lượng đạt → `face_profile.status=ACTIVE`, `face_status=ENROLLED`; kém quá `max-attempts` → `FACE_MISSING`.
- [x] R11.4 Chụp & gửi (`composables/useFaceCapture`): camera trước, ~3 khung/~2 s, **không yêu cầu hành động**, JPEG ~480 px, gửi cùng request kèm `captureNonce`/`attemptToken` (A16). Server chọn khung tốt nhất.
- [x] R11.5 Xác minh mỗi lần: điểm danh = so với mẫu; thi = bắt buộc khi vào; `face_recheck_count` 0–5 lần ngẫu nhiên trong giờ thi (mặc định 0; thất bại chỉ gắn cờ + báo GV). `match-threshold`: **không tự bịa số** — đặt **giá trị khởi đầu** theo tài liệu mô hình + `[ASSUMPTION]` (chủ dự án chốt cách làm 2026-10-27), hiệu chỉnh ở R11.10. Cột `exam.face_recheck_count` (A26).
- [x] R11.6 Trạng thái & nhãn đúng trên UI/Excel/PDF/Word (`07` §4); `FACE_MISSING/FACE_FAILED` = `PENDING` (GV chọn thủ công mới *Chốt*; thi → `HOLD`); tối đa `app.face.max-attempts` lần/buổi (có giãn cách).
- [x] R11.7 `device/` + bảng `student_device` (`UNIQUE(student_code, device_id)`, không có cột `approved` — **D20**): buổi đầu gắn tự động; khi SV dùng thiết bị mới → tự ghi nhận vào `student_device`, gắn cờ thông tin `NEW_DEVICE` + WS `DEVICE_ALERT`, **không** hạ `PENDING` và **không** có màn duyệt thiết bị; vào lại thi từ thiết bị/URL mới được sau B1 + quét mặt lại; ngoại lệ duy nhất: SV đang `FACE_EXEMPT` đổi thiết bị → cần GV mở khoá (thi: `DEVICE_MISMATCH` + NEW-018; điểm danh: `PENDING` + `NEW_DEVICE` — A35).
- [x] R11.8 UI quét mặt (SV): hướng dẫn ngắn; dùng `DeviceGate` cho HTTPS/trình duyệt nhúng/**quyền camera**; hạ độ phân giải máy yếu; không ghi video; `track.stop()` ngay khi xong; thông báo cố định (`06` §9.4).
- [x] R11.9 Màn **"Khuôn mặt"** cho GV (không ảnh): danh sách SV + trạng thái (*Chưa đăng ký / Đã đăng ký / Đang được miễn*); danh sách `FACE_MISSING/FACE_FAILED` + điểm + đặt trạng thái thủ công (lý do bắt buộc); **Reset ảnh**; **Miễn quét** (`UNTIL_REMOVED|SESSION|EXAM`, lý do, hạn; **mặc định `SESSION`/`EXAM` theo ngữ cảnh, GV chọn `UNTIL_REMOVED` khi cần** — A36) + **Bỏ miễn**; thao tác ngay từ dòng SV; hộp thoại xác nhận (§3.10), `audit_log` (§3.11), realtime (§3.2); chỉ GV chủ lớp, ADMIN không có quyền (§3.6).
- [x] R11.10 Hiệu chỉnh ngưỡng: 1–2 buổi thử với người thật (**LAN/localhost, tự nguyện** — A22), ghi kết quả THẬT vào `docs/09` §8.
- [x] R11.11 Hiệu năng: hàng đợi, "đang xử lý…", tự thử lại khi 503; đo ở T14.
- [x] R11.12 Ghi vào `docs/02` (đã có §7.6; kiểm tra khớp code).
- [x] R11.13 Kiểm thử T11, T12, T14–T18 (không có T13).

## R7 — ⭐ Chạy thật qua Cloudflare Quick Tunnel
> Chỉ Quick Tunnel miễn phí (D6): không tên miền, không tài khoản; URL ngẫu nhiên đổi mỗi lần chạy. **Đường này đưa app ra internet trước khi R9 xong** → đọc `ARCHITECTURE.md` §15 và `05` §8 trước khi bật; **chưa dùng với SV thật, không đăng ký khuôn mặt thật qua internet**.
- [x] R7.1 `application-tunnel.properties` (`server.address=${BIND_ADDRESS:127.0.0.1}`, `ssl.enabled=false`, `remoteip.*` chỉ tin loopback, `server.shutdown=graceful`); test giả mạo `CF-Connecting-IP` từ nguồn khác bị bỏ qua.
- [x] R7.2 `ClientIpResolver` hoàn chỉnh — **một chỗ duy nhất** cho điểm danh, thi, rate limit, audit.
- [x] R7.3 Sửa `AppProperties.getEffectivePublicBaseUrl()` (đang fallback `http://localhost:5173`): `PUBLIC_BASE_URL` → suy từ `X-Forwarded-Proto/Host` của request GV (chỉ khi env trống) → URL LAN. **Không bao giờ localhost**: `warnings:["QR_BASE_URL_LOCALHOST"]`, banner đỏ, chặn nút "Hiện QR cho sinh viên" (công tắc `app.public.allow-localhost-qr` cho dev). `app.public.allowed-hosts` chống giả mạo Host (siết ở R9.3).
- [x] R7.4 Một origin: Spring phục vụ SPA + `/api` + `/ws`; fallback SPA (`/join`, `/j/**`, `/exam/**`, `/diag`…); `Cache-Control`: asset băm `public, max-age=31536000, immutable`, `index.html` `no-cache`, `/api/**` `no-store`; script build copy `frontend/dist` → static.
- [x] R7.5 WebSocket: URL tương đối `/ws`; `wss` suy từ `location.protocol`; STOMP heartbeat ≤ 25 s mỗi chiều (**cấu hình `setHeartbeatValue` + `TaskScheduler` cho simple broker** — hiện chưa có); reconnect có jitter; resync REST; giữ SockJS fallback. **Phương án dự phòng (A31)** nếu T9 cho thấy WS/SockJS hỏng qua Quick Tunnel: SV poll `GET attempts/me` 3 s, GV poll `/monitor` 3 s.
- [x] R7.6 `GET /public/health` (không lộ chi tiết nội bộ), `GET /public/diagnostics`.
- [x] R7.7 Trang `/diag`: HTTPS, định vị (sai số), WS, độ trễ ×5, lệch đồng hồ, `localStorage`, fullscreen, camera, trình duyệt nhúng; nút **Sao chép kết quả**.
- [x] R7.8 Đồng hồ: `useServerClock` (`serverTime` + hiệu chỉnh lệch); `expires_at` do server (§3.4).
- [x] R7.9 `run-tunnel.bat/.sh`: kiểm `cloudflared` trong PATH (thiếu → in hướng dẫn trỏ `docs/10`) → kiểm MySQL → (nếu `app.face.enabled`) `run-face-service.*` → backend profile `tunnel` → chờ `/public/health` → `cloudflared tunnel --url http://localhost:${PORT}` → **đọc URL `trycloudflare.com` từ log, in thật to** + ghi `runtime/public-url.txt` → `Ctrl+C` tắt tất cả. Không ghi bí mật vào repo. Làm kèm **N5**.
- [x] R7.10 Mọi API < 30 s; không long-polling > 60 s; `spring.servlet.multipart.max-file-size=5MB`.
- [x] R7.11 `geo_max_accuracy_m` mặc định trên UI = **2 × bán kính** (đổi bán kính → gợi ý đổi theo; chỉnh tay được; 5–500 m); màn thống kê phân bố `accuracy_m`/`distance_m` của buổi vừa rồi (`GET …/geo-stats`). **Không** tự đổi mặc định ngoài quy tắc này.

## R8 — Kiểm thử đồng thời & tải (kết quả ghi `docs/09` §8)
Mở rộng `tools/load-test.js` (hoặc k6) + integration test trên MySQL thật. Sau **mỗi** kịch bản: kiểm `SHOW ENGINE INNODB STATUS` → *LATEST DETECTED DEADLOCK* phải trống (xem `09` §7.0).
- [x] T1 · [ ] T2 · [ ] T3 · [ ] T4 · [ ] T5 · [ ] T6 · [ ] T7 · [ ] T8 · [ ] T9 · [ ] T10 — đặc tả từng kịch bản ở `docs/09` §7.1.
- [x] T11 · [ ] T12 · [ ] T14 · [ ] T15 · [ ] T16 · [ ] T17 · [ ] T18 — khuôn mặt, `docs/09` §7.2 (**không có T13**).

## R10 — Tài liệu (cuối mỗi phase + tổng rà)
- [x] R10.1 Rà `docs/02` (B1–B6, ngoại lệ QR xoay), `docs/03` §5, `docs/04` §10, `docs/05` §7–§8, `docs/06` §9, `docs/07` §4, `docs/08` (tick), `docs/09` §5–§8, `ARCHITECTURE.md` (§18 bảng hiện trạng đóng lại, bảng `NEW-xxx`), `SQL-NOTES.md`, `CHANGELOG.md`.
- [x] R10.2 `docs/10-tunnel-setup.md`: **chủ dự án sẽ nhận hướng dẫn cài đặt từng bước riêng**; agent chỉ giữ mục lục rỗng, **không tự bịa lệnh cài đặt**.

## R9 — 🔒 GO-LIVE GATE (HOÃN — chỉ làm khi chủ dự án gõ đúng "KÍCH HOẠT R9")
Chi tiết kiểm chứng từng mục ở `docs/05` §8. **Bắt buộc xong trước buổi điểm danh/thi thật.**
- [ ] R9.1 JWT secret từ env (≥ 32 byte ngẫu nhiên); profile `tunnel/prod` **không khởi động** nếu còn giá trị mặc định.
- [ ] R9.2 DB: user riêng quyền tối thiểu (không `root`), mật khẩu mạnh từ env, MySQL chỉ bind `127.0.0.1`; `useSSL` nếu DB khác máy.
- [ ] R9.3 CORS: bỏ `allowedOriginPatterns("*")` + `allowCredentials(true)`; WS `allowedOrigins` đúng host; `app.public.allowed-hosts` (Quick Tunnel: mẫu `*.trycloudflare.com`).
- [ ] R9.4 WebSocket phân quyền: bắt buộc xác thực ở `CONNECT`; kiểm quyền `SUBSCRIBE`; test tự động.
- [ ] R9.5 Bí mật: `.env` + `.gitignore`; xoá `keystore.p12`, mật khẩu `changeit/123456` khỏi repo, xoay khoá nếu đã lộ; đổi mật khẩu tài khoản mẫu; log không ghi token.
- [ ] R9.6 Header bảo mật (`X-Content-Type-Options`, `Referrer-Policy`, `frame-ancestors 'none'`, CSP cơ bản); lỗi API không lộ stack trace; tắt Swagger/actuator nhạy cảm.
- [ ] R9.7 Cloudflare dashboard (rate limiting `/api/v1/public/*`, Bot Fight Mode, tuỳ chọn Turnstile, tuỳ chọn Access cho GV/Admin) — hướng dẫn ở `docs/10`.
- [ ] R9.8 Sao lưu: `mysqldump` hằng ngày + trước mỗi kỳ thi; kịch bản khôi phục đã thử một lần; sao lưu `FACE_DATA_KEY` **tách** khỏi dữ liệu.

---

# Phase S & Đợt hoàn thiện vận hành thực tế (`COMPLETED` — cập nhật 2026-11-25)

## Đợt S — Sửa lỗi thực địa, Chấm điểm, Khóa K & Cloudflare Tunnel (`2026-10-29` → `2026-10-30`)
- [x] S0–S5 Sửa lỗi self-invocation `@Transactional` trong `TxRetry` bằng `TransactionTemplate(REQUIRES_NEW)`; nộp bài retry luỹ tiến kèm toàn bộ `answers[]`, không dừng sớm đồng hồ/heartbeat.
- [x] S1–S2 Chuẩn hoá URL HTTPS từ server (`PUBLIC_BASE_URL` → `runtime/public-url.txt` → `X-Forwarded-*` → LAN IP) + tiện ích `clipboard.ts` đa nền tảng.
- [x] S3–S4 Phát sự kiện `EVENT` sau commit, API `/public/attempts/me/client-error`, bỏ phạt oan `PAGE_RELOAD` (`INFO`, `counted=0`), không dùng `unload`.
- [x] S6–S8 Chuẩn hoá `ApiError` (`errorId`, `hint`, `path`), modal chặn thông báo ép nộp/hết giờ đếm ngược 3 s, `ScoreResolver`, sửa điểm trắc nghiệm (`OVERRIDE_MCQ_SCORE`) & chấm lại hàng loạt (`/regrade-mcq`).
- [x] S9–S13 Tinh gọn bảng Lớp dạy, lọc đa chiều Khoa–Tín chỉ ở Môn học, thêm cột `student.cohort` (Khóa K) + import Excel + lọc đa chiều ở Sinh viên, sửa tải dữ liệu khi chuyển tab `HistoryView`.
- [x] S-Phase2 (P1–P5) Nút lấy GPS trực quan, đồng bộ động URL Cloudflare Tunnel (`/public/tunnel-url`), kênh đôi nhận cảnh báo GV (WS động + heartbeat `pendingMessage`), silent polling 3 s, sao chép mã biên nhận `lookupCode` trên di động.

## Đợt hoàn thiện tháng 11/2026 (`2026-11-07` → `2026-11-25`)
- [x] M11.1 Lưu phiên đăng nhập JWT ở `localStorage` dùng chung giữa các tab; không redirect `/login` trên route công khai.
- [x] M11.2 Sửa lỗi giao tiếp `FaceClient` (`HTTP_1_1` + `/embed-base64`), tinh chỉnh `face-service` (`w600k_mbf.onnx` + fallback `DCT+HOG`, `match-threshold=0.55`), tách trạng thái `UNAVAILABLE`, hỗ trợ chụp lại (`retake`) và cập nhật lại khuôn mặt/GPS tại phòng chờ thi (`HOLD`).
- [x] M11.3 Tự động khởi tạo DB trống (`SchemaPatch` chạy `db/schema.sql` + `db/sample-data.sql`), `AsyncAppender` log chống treo Tomcat, tắt QuickEdit CMD, in QR LAN ra console, `run-tunnel.ps1` tự tải `tools/cloudflared.exe` (`--protocol http2`), bổ sung Maven Wrapper (`mvnw`).
- [x] M11.4 Phân trang 50 dòng/trang cho `ActivityLog.vue`, sửa phân trang `Users.vue`, giữ `checkInTicket` khi F5 trang điểm danh QR, thêm bộ lọc đa chiều 5 tiêu chí **Môn học ↔ Học kỳ ↔ Khóa ↔ Lớp ↔ Buổi** trên `AttendanceList.vue`.
- [x] M11.5 Chuẩn hoá `RotatingQrCard.vue` xuất 1 URL HTTPS sạch duy nhất tự thích nghi thiết bị theo `User-Agent` (bỏ nút chọn thiết bị thủ công `?device=...`) và nối sự kiện `@present` mở màn Chiếu QR điểm danh (`/attendance/:id/present`).
- [x] M11.6 Bỏ hoàn toàn cơ chế ẩn đáp án & đếm ngược 15 s phía Giảng viên soạn đề (`ExamEditor.vue`, `forceIncludeAnswers=true`); kiểm tra câu hỏi tuần tự Câu 1 → N (câu `ESSAY` không bắt buộc đáp án); hỗ trợ đề kết hợp TN + TL.
- [x] M11.7 Khoá cố định cột `Nhật ký vi phạm & Hoạt động` (`340px`, `sticky`) trên `ExamRoom.vue` khi zoom trình duyệt máy tính; hoàn thiện giao diện `ExamGrading.vue` không tràn viền; tự động kết thúc ca thi (`TeacherExamAttemptController.finalizeExam` gọi `endExam`) khi bấm Chốt điểm bài thi đang `RUNNING` mà thí sinh đã nộp hết; đồng bộ trạng thái *Đã chốt điểm* / *Đã hoàn thành* và nút *Xem đề*.



