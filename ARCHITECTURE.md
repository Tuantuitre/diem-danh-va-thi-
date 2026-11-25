# ARCHITECTURE (tài liệu sống)

> Agent cập nhật file này **tại chỗ** sau mỗi chức năng. Trạng thái hiện tại: `COMPLETED` — đã nghiệm thu toàn diện P0–P11, **Đợt R** (`R1–R8`, `R10–R12`), **Đợt S** (`S0–S13`, `S-Phase2`) và **Đợt hoàn thiện vận hành thực tế tháng 11/2026** (chỉ giữ khoá `R9` Go-live Security Gate chờ lệnh `"KÍCH HOẠT R9"`). Cập nhật gần nhất: 2026-11-25.

## 1. Tổng quan
```
 Điện thoại / Laptop SV ──quét QR / mã 6 số──► https://<tunnel-hoặc-LAN>/a/{token} | /e/{token}
        │                                                    │
        ▼                                                    ▼
 ┌──────────────┐  REST /api/v1   ┌──────────────────────────────┐   JPA   ┌─────────┐
 │ Vue 3 SPA    │◄───────────────►│ Spring Boot 3.3.5 (Java 17+) │◄───────►│ MySQL 8 │
 │ (Vite, EP)   │  STOMP /ws      │ security · domain · realtime │         └─────────┘
 └──────────────┘◄───────────────►│ export · audit · grading     │              ▲
   GV / Admin / Manager / SV      └──────────────┬───────────────┘              │
                                                 │ HTTP/1.1 + X-Face-Secret     │
                                                 ▼                              │
                                  ┌──────────────────────────────┐  SchemaPatch ┘
                                  │ face-service (FastAPI+ONNX)  │  (tự tạo schema/sample
                                  │ 127.0.0.1:8099 (CPU, RAM)    │   & vá cột idempotent)
                                  └──────────────────────────────┘
```
- 1 Fat JAR Spring Boot phục vụ cả API và SPA build (`static/`), cổng `8088` (cấu hình qua `${PORT:8088}`), bind `0.0.0.0` (profile `tunnel` bind `127.0.0.1`), in mã QR URL LAN trực tiếp ra console CMD khi khởi động. Dev: Vite `5173` proxy `/api`, `/ws` đến `8088`.
- Xác thực: **JWT** (lưu `localStorage`, đồng bộ giữa các tab) cho ADMIN/TEACHER/MANAGER; **Attempt/Check-in token** (opaque, SHA-256 hash lưu DB) cho sinh viên.
- Cơ sở dữ liệu: `SchemaPatch` + `DatabaseConfig` tự động tạo database (`createDatabaseIfNotExist=true`), tự nạp `db/schema.sql` & `db/sample-data.sql` nếu DB mới trống, và tự chạy các bản vá `ALTER TABLE` idempotent trước khi Hibernate chạy `ddl-auto=validate`.
- Realtime: STOMP over SockJS (`/ws`) kết hợp cơ chế dự phòng kênh đôi (silent polling 3s + heartbeat 5s); REST là nguồn sự thật, event đẩy UI sau khi commit (`AFTER_COMMIT`).
- Scheduler (`@Scheduled`): tự nộp bài quá `expires_at` (mỗi bài 1 tx `REQUIRES_NEW`), đánh dấu SV mất tín hiệu (> 20 s) / offline (> 45 s, ghi `NETWORK` INFO).
- **Triển khai Internet (Đợt R & S — đã hoạt động)**: chạy qua **Cloudflare Quick Tunnel** (`run-tunnel.ps1` tự tải `tools/cloudflared.exe` nếu thiếu, chạy `--protocol http2`, tự ghi `runtime/public-url.txt` và đồng bộ động sang Spring Boot qua `/api/v1/public/tunnel-url`) — xem §9.2, §14, §20. Trước khi mở khoá R9, chỉ dùng kiểm thử nội bộ (§15).

### 1.1 Luồng chính
```mermaid
sequenceDiagram
  participant GV as Giảng viên
  participant BE as Server
  participant SV as Sinh viên (điện thoại)
  GV->>BE: Tạo buổi → Mở điểm danh
  BE-->>GV: QR + mã số hiển thị + vị trí của buổi (geofence, GV tự đặt trong "Vào phòng")
  SV->>BE: Quét QR → /a/{token} → nhập MSSV + tên + cho phép GPS → check-in
  BE-->>SV: Trong phạm vi: PRESENT/LATE · Ngoài phạm vi: cảnh báo + ghi vắng
  BE-->>GV: WS RECORD_CREATED (dòng mới trượt vào)
  GV->>BE: Hoàn thành → REVIEW (CRUD tay) → Chốt → xuất file
```
```mermaid
sequenceDiagram
  participant SV as Sinh viên
  participant BE as Server
  participant GV as Giảng viên
  SV->>BE: join (kiểm tra roster + cấm thi) → attemptToken
  GV->>BE: Bắt đầu
  BE-->>SV: WS EXAM_STARTED (đề đã xáo, expiresAt)
  SV->>BE: autosave đáp án · heartbeat 5 s · events (ACTION/violation)
  BE-->>GV: WS ATTEMPT_UPDATED / VIOLATION
  BE-->>SV: WS WARNING (modal n/N)
  GV->>BE: Cảnh báo / Ép nộp
  BE-->>SV: WS FORCE_SUBMIT → nộp, MCQ: điểm / ESSAY: "đã nộp"
```

## 2. Cấu trúc thư mục dự kiến
```
backend/src/main/java/com/qrattend/
├─ config/        # Security, WebSocket, Cors, Jackson, AppProperties, SpaWebMvcConfig
├─ common/        # ApiError, exceptions, PageResponse, TimeUtil, TokenUtil, HashUtil
├─ security/      # JwtService, JwtFilter, CurrentUser
├─ user/          # users, auth, admin user mgmt
├─ activity/      # activity_log (hành vi hệ thống, lịch sử đăng nhập) [P10]
├─ catalog/       # faculty, classGroup, subject, student, courseSection
├─ attendance/    # session, record, scoring (AttendanceScoreService), public check-in, geo
├─ exam/          # exam, question, option, publish/start/end, Excel question import
├─ attempt/       # join, start, answer, submit, shuffle, autograde, grading, monitoring
├─ dashboard/     # KPIs, attendance trends, score distribution, risk students
├─ report/        # thống kê cấm thi, điểm số, xuất R5, R6 [P10]
├─ manager/       # API khoa dành cho vai trò MANAGER, biểu đồ & thống kê khoa [P10]
├─ history/       # hierarchical tree & flat history search for teacher
├─ realtime/      # StompPublisher, event DTOs, handshake/channel interceptors
├─ export/        # Excel/Pdf/Word exporters (R1, R2, R3, R4, R5, R6)
├─ audit/         # audit_log
├─ join/          # [R2] JoinCodeService (active_join_code), resolve mã 6 số, RotatingQrService (QR xoay), checkInTicket
├─ ratelimit/     # [R2.4] bộ đếm in-memory theo IP / mã phòng, khoá luỹ tiến 1/3/5/10 phút
├─ device/        # [R1.4/R11.7] student_device (không có cột approved), cờ NEW_DEVICE/DEVICE_DUP, phân loại device_class từ User-Agent
├─ face/          # [R11/R12] FaceClient (gọi face-service), face_profile, face_check, face_exemption, lịch sử rà soát B7/R12, AES-GCM — KHÔNG có controller trả ảnh/vector
└─ diagnostics/   # [R7.6] /public/health, /public/diagnostics
   (common/ thêm: NameNormalizer R1.1 · ClientIpResolver R7.2 · TxRetry R4.6)
frontend/src/{api,stores,composables,router,layouts,views,components,styles}
   (R: composables useDeviceProfile, useAnswerOutbox, useServerClock, useFaceCapture · views public/Join, public/Diag · màn chặn thiết bị)
database/  docs/  tools/
face-service/   # [R11.2] FastAPI + ONNX Runtime CPU (Python), chỉ nghe 127.0.0.1:8099 — thư mục mới
runtime/        # [R7.9] public-url.txt (gitignore) · data/face/ = ảnh đăng ký mã hoá (gitignore)
```
Mỗi package theo mẫu: `controller · service · repository · entity · dto · mapper`.

## 3. Sơ đồ module
| Module | Trách nhiệm | Phụ thuộc |
|---|---|---|
| user | tài khoản, vai trò (ADMIN/TEACHER/MANAGER), login JWT, lockout, đổi MK | security |
| activity | nhật ký hoạt động hệ thống, lịch sử đăng nhập mọi tài khoản | user |
| catalog | khoa, lớp dạy, môn, SV (roster), lớp học phần, import SV Excel | user |
| attendance | buổi điểm danh, QR, check-in, rà soát, chốt, điểm chuyên cần/cấm thi | catalog, realtime, export |
| exam | đề, câu hỏi & đáp án (hiển thị đầy đủ cho GV soạn đề, hỗ trợ đề kết hợp TN+TL; ẩn tuyệt đối với SV), publish, QR, vòng đời, import đề Excel, preview | catalog |
| attempt | SV vào thi, xáo câu, lưu bài, nộp, chấm trắc nghiệm, chấm tự luận, công bố điểm | exam, attendance (ban check), realtime |
| monitor | nhận sự kiện vi phạm, cảnh báo, ép nộp, gia hạn, đặt lại lượt thi | attempt, realtime |
| dashboard | thống kê KPI, biểu đồ ECharts xu hướng & phổ điểm, cảnh báo chuyên cần | attendance, exam |
| report | thống kê cấm thi, điểm thi, trung bình lớp, xuất file R5, R6 | attendance, attempt, export |
| manager | API & dashboard quản lý khoa, phân tích biểu đồ tròn/cột, danh sách khoa | catalog, attendance, attempt, export |
| history | tra cứu phân cấp và bảng phẳng lịch sử thi/điểm danh của GV | attendance, exam |
| export | Excel/PDF/Word (R1-R6) font Arial Unicode | attendance, attempt, report, manager |
| realtime | publish STOMP, auth kênh | all |
| join *(R2)* | mã phòng 6 số duy nhất toàn hệ thống (`active_join_code`), `resolve`, QR xoay, `checkInTicket` | attendance, exam |
| ratelimit *(R2.4)* | giới hạn tần suất theo IP/mã, khoá luỹ tiến, 429 + `Retry-After` | common (`ClientIpResolver`) |
| device *(R1/R11.7)* | gắn thiết bị–MSSV xuyên buổi, `NEW_DEVICE`/`DEVICE_DUP`, `device_class` | attendance, attempt |
| face *(R11)* | đăng ký / xác minh khuôn mặt, miễn quét, reset ảnh; gọi `face-service` | attendance, attempt, device |
| diagnostics *(R7.6)* | health + diagnostics công khai cho `/diag` | — |

## 4. Bản đồ endpoint / topic (rút gọn — chi tiết ở `docs/04-api-design.md`)

| Nhóm | Prefix | Quyền | Trạng thái |
|---|---|---|---|
| Auth | `/api/v1/auth` | public/any | ✅ |
| Admin users | `/api/v1/admin/users` | ADMIN | ✅ |
| Admin Faculties (CRUD khoa) | `/api/v1/admin/faculties` | ADMIN | ✅ |
| Admin Activity Log | `/api/v1/admin/activity-log` | ADMIN | ✅ |
| Catalog | `/api/v1/{faculties,classes,subjects,students,course-sections,teaching-faculties}` | TEACHER | ✅ |
| Faceted filter options | `/api/v1/{classes,students,subjects,attendance/sessions}/filter-options` | TEACHER | ✅ |
| Attendance | `/api/v1/attendance` | TEACHER | ✅ |
| Attendance public | `/api/v1/public/attendance` | token | ✅ |
| Export Attendance | `/api/v1/attendance/sessions/{id}/export`, `/course-sections/{id}/export` | TEACHER | ✅ |
| Exams | `/api/v1/exams` | TEACHER | ✅ |
| Exam public/attempt | `/api/v1/public/exams`, `/public/attempts/me` | attempt token | ✅ |
| Exam grading | `/api/v1/exams/{id}/attempts`, `/grading` | TEACHER | ✅ |
| Exam Report Export | `/api/v1/exams/{id}/export`, `/attempts/{aid}/export` | TEACHER | ✅ |
| Dashboard | `/api/v1/dashboard` | TEACHER | ✅ |
| Teacher Reports | `/api/v1/reports` | TEACHER | ✅ |
| Faculty Manager | `/api/v1/manager` | MANAGER | ✅ |
| History | `/api/v1/history` | TEACHER | ✅ |
| Public Result Lookup| `/api/v1/public/results` | public (MSSV + Mã biên nhận) | ✅ |
| WebSocket | `/ws` | JWT / attempt token | ✅ |
| Public join resolve | `/api/v1/public/join/resolve` (+ link ngắn `/j/{code}`) | public + rate limit | ✅ |
| Public health / diagnostics / tunnel | `/api/v1/public/{health,diagnostics,config,tunnel-url,time}` | public | ✅ |
| Face & Review History (GV) | `/api/v1/face/**`, `/api/v1/exams/{id}/review-history`: trạng thái đăng ký, đặt trạng thái thủ công, reset ảnh, miễn quét, lịch sử rà soát điểm danh + thi (B7/R12). **Không có endpoint ảnh/vector** | TEACHER (chủ lớp) | ✅ R11.9 / R12 |
| Face capture (SV) | khung ảnh gửi kèm check-in / join; `POST /public/attempts/me/face-recheck` | attempt token | ✅ R11.4–5 |

## 5. Quyết định thiết kế (ADR rút gọn)
| # | Quyết định | Lý do |
|---|---|---|
| D1 | Thêm bảng `course_section` (Lớp học phần = môn × lớp × GV × học kỳ) | Điểm danh/cấm thi/đề thi phụ thuộc đồng thời môn (số tín chỉ), lớp (roster) và GV |
| D2 | SV quét QR bằng camera điện thoại → mở URL SPA; **không** cần quét trong app | Dùng app Camera mặc định; **cần HTTPS** vì Geolocation API chỉ chạy ở secure context (xem D10) |
| D3 | Đáp án đúng chỉ ở bảng `question_option.is_correct`, DTO SV không có | Chống lộ đáp án |
| D4 | Xáo câu/đáp án **mỗi lượt thi** (`attempt_question`), lưu snapshot | Mỗi SV một thứ tự; reload vẫn giữ nguyên |
| D5 | `ddl-auto=validate`, không migration tool | Yêu cầu: 1 file `schema.sql` duy nhất, người dùng chạy tay |
| D6 | Thời gian do server (`expires_at`) | Chống sửa đồng hồ |
| D7 | Soft delete (`deleted_at`) cho `exam`, `attendance_session` | Giữ lịch sử thi/điểm danh |
| D8 *(bị D12 thay thế 2026-10-27)* | Mã số 6 chữ số dưới QR chỉ **hiển thị**; endpoint nhập mã tắt bằng `app.join-by-code-enabled=false` | Yêu cầu: "để cho có, chủ yếu quét QR" |
| D9 *(QR tĩnh bị D11 thay thế; GPS vẫn giữ, vùng đệm theo D13)* | QR điểm danh **tĩnh** theo buổi; chống điểm danh hộ bằng **GPS geofence** (server tính haversine) + `device_id` + rà soát của GV | Chủ dự án chọn GPS thay QR xoay: ảnh QR có bị chia sẻ cũng không điểm danh được nếu ở xa |
| D10 *(vẫn dùng cho LAN; đường internet = D14)* | Server HTTPS với chứng chỉ tự ký (SAN = IP LAN) hoặc HTTP qua LAN | Geolocation cần secure context; hỗ trợ cấu hình SSL tự ký qua `SERVER_SSL_ENABLED` |
| D11 | Điểm danh dùng **QR xoay vòng** (HMAC theo `slice`), `qr_rotate_seconds` mặc định 30, `0` = tắt. **Thi giữ link/QR cố định** | Chủ dự án quyết định 2026-10-27 (ghi đè D9 và §3.12 cũ). QR chụp màn hình gửi nhau hết hạn sau ≤ 2 chu kỳ |
| D12 | Mã 6 số là **mã phòng nhập tay**, duy nhất toàn hệ thống nhờ bảng `active_join_code` (PK va chạm → sinh lại); công tắc `allow_manual_code` | Nhiều ca cùng lúc (B4). Mã **không xoay** nên chống chia sẻ dựa vào B1 + B3 + GPS + rate limit + khuôn mặt (đường vòng có chủ ý) |
| D13 | Geofence có **vùng đệm gấp đôi**: `d ≤ r` đạt · `r < d ≤ 2r` PENDING + `OUT_OF_RANGE_NEAR` · `d > 2r` UNEXCUSED; `geo_max_accuracy_m` mặc định = 2×r | Chủ dự án chốt (R1.6, R7.11); GPS trong nhà nhiễu hàng chục mét |
| D14 | Go-live qua **Cloudflare Quick Tunnel** (miễn phí, không tên miền): một origin, TLS ở Cloudflare, profile `tunnel` bind `127.0.0.1` | Không mở port router; HTTPS thật cho GPS + camera. URL đổi mỗi lần chạy → chỉ phát QR/mã sau khi tunnel đã chạy |
| D15 | Cấu hình bảo mật (JWT secret, DB root, CORS, phân quyền WS…) **hoãn tới R9**; R9 là cổng chặn trước khi dùng dữ liệu thật | Chủ dự án chốt (đang demo). Rủi ro trong khoảng R7→R9: §15 |
| D16 | **Khuôn mặt = biện pháp răn đe**: `face-service` Python tách tiến trình; ảnh/vector mã hoá AES-GCM, **không endpoint nào trả ra**; không liveness; sai sót do GV sửa tay | Chủ dự án chốt (D5). Chi tiết §13 |
| D17 | Đồng thời: thứ tự khoá **exam → attempt → answer**; UPDATE nguyên tử cho heartbeat/đếm; upsert đáp án; `@Version`; `TxRetry` + 503 `Retry-After` | Chống deadlock / lost-update khi 200+ SV. Chi tiết §10 |
| D18 | Outbox đáp án ở `localStorage` + `clientSeq` đơn điệu từng câu | Reload / mất mạng / tunnel chập chờn không mất bài (R6) |
| D19 | Một SV – một thiết bị xuyên buổi: `student_device` là **tín hiệu**, khuôn mặt là **lớp chính** | `deviceId` ở `localStorage` đổi/giả được (B3) |
| D20 | **(D7 cập nhật 2026-10-28)** Bỏ hẳn nhánh duyệt thiết bị (`cross-session-enforce`, `DeviceApprovalList`, `/devices/**`, cột `student_device.approved`). Khi SV dùng thiết bị khác lần đầu: chỉ gắn cờ thông tin `NEW_DEVICE` (“Thiết bị đã thay đổi so với lần đầu”), gửi WS `DEVICE_ALERT` cho GV và ghi vào lịch sử rà soát (B7/R12). **Ngoại lệ duy nhất giữ lại**: SV **đang được miễn quét mặt (`FACE_EXEMPT`)** mà đổi thiết bị thì cần GV mở khoá (vì không còn khuôn mặt để kiểm) | Quick Tunnel đổi URL mỗi lần chạy → `localStorage` (gồm `deviceId`) bị xoá → giữ nhánh duyệt thiết bị là dư thừa vì không dùng. Khuôn mặt theo MSSV ở server nên không bị ảnh hưởng |
| D21 | **(D8, 2026-10-28)** Gỡ hẳn 3 cột vãng lai trên DB cũ (`SchemaPatch`): xoá dòng `attendance_record` có `is_guest=1`, giữ lại dòng `exam_attempt` cũ (để không mất bài/điểm), rồi `DROP COLUMN` cả 3 cột `exam.allow_unlisted`, `attendance_record.is_guest`, `exam_attempt.is_guest`; xoá `AttendanceWalkInCleanup` | Thống nhất luật B1/B2 (không còn SV ngoài danh sách) mà không làm mất bài thi lịch sử |
| D22 | **(D9 / B7 / R12, 2026-10-28)** Lịch sử rà soát thiết bị & khuôn mặt áp dụng cho **cả điểm danh và thi** (gồm cả `EXAM_RECHECK`), hiển thị ở màn chấm điểm trước khi *Chốt điểm* và trong ngăn kéo chi tiết SV ("Các bài thi"). Khi lớp `COMPLETED` (Đã hoàn thành), màn rà soát **chỉ đọc, không ẩn đi** | Phục vụ GV đối chiếu trước khi chốt điểm thi và tra cứu khi SV khiếu nại điểm danh/thi sau học kỳ |

## 6. Tính năng do agent bổ sung (`[AGENT-ADDED]`)
Agent **bắt buộc** thêm dòng vào bảng này khi tự bổ sung chức năng (mã `NEW-xxx` kế tiếp). Trạng thái: `Đã làm (CHANGELOG ngày ...)`.

| Mã | Chức năng | Lý do | Module / bảng | DB | Ngày | Trạng thái |
|---|---|---|---|---|---|---|
| NEW-001 | Ngoại lệ cấm thi (`ban_override`) kèm lý do | GV cho SV thi bù dù đã đỏ | attendance | bảng `ban_override` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-24) |
| NEW-002 | Mã biên nhận + tra cứu kết quả (MSSV + mã biên nhận) | SV không tài khoản vẫn nhận điểm tự luận sau khi GV công bố | attempt | `exam.results_released`, `exam_attempt.lookup_code` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-003 | ~~QR xoay vòng~~ | Chủ dự án từ chối (2026-10-24); thay bằng GPS geofence (FR-28) | — | — | 2026-10-24 | Đã bỏ |
| NEW-004 | `device_id` + cờ `DEVICE_DUP` (1 thiết bị – nhiều MSSV) | Giảm điểm danh hộ | attendance | `attendance_record.flags` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-24) |
| NEW-005 | Gia hạn thời gian cho 1 SV / cả bài | Sự cố mạng/phòng thi | monitor, exam | `exam_attempt.extra_minutes` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-006 | Cho vào lại / đặt lại lượt thi (kèm lý do) | SV đóng trình duyệt, mất token | monitor | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-007 | `audit_log` (sửa sau chốt, mở khoá, ngoại lệ, ép nộp, reset/miễn quét mặt) | Truy vết, tránh tranh cãi điểm | audit | bảng `audit_log` | 2026-10-24 | Đã làm (cơ chế tự ẩn đáp án 15s phía GV soạn đề đã gỡ ngày 2026-11-19) |
| NEW-008 | `BcryptHashTool` | Bạn tự tạo admin đầu tiên bằng SQL tay | tools | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-24) |
| NEW-009 | Import danh sách SV từ Excel | Tránh nhập tay cả lớp | catalog | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-24) |
| NEW-010 | Import hàng loạt câu hỏi từ Excel | Soạn đề nhanh | exam | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-011 | Xem trước đề dưới góc nhìn SV | Kiểm tra đề trước khi xuất bản | exam | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-012 | Dashboard (ECharts): số buổi, tỷ lệ có mặt, phân bố điểm, cảnh báo chuyên cần | Tổng quan cho GV | dashboard | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-013 | ~~Bắt đổi mật khẩu lần đầu~~ | Đã thành yêu cầu gốc FR-03 | auth | `users.must_change_password` | 2026-10-24 | Chuyển thành yêu cầu |
| NEW-014 | Đáp án ghim cuối (`question_option.pin_last`) khi xáo | Tránh vỡ câu "Tất cả đáp án trên" | exam | `question_option.pin_last` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-015 | Báo cáo R5 (Cấm thi/Đủ ĐK) & R6 (Phổ điểm) kèm xuất 3 định dạng | GV báo cáo chuyên cần & điểm thi | report, export | — | 2026-10-25 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-016 | Vai trò & Dashboard Quản lý Khoa (MANAGER) kèm biểu đồ ECharts | Ban chủ nhiệm khoa theo dõi số liệu | manager | role `MANAGER` | 2026-10-25 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-017 | Hệ thống Activity Log toàn diện cho Admin (phân trang 50 dòng/trang) | Giám sát lịch sử đăng nhập & hành vi hệ thống | activity | bảng `activity_log` | 2026-10-25 | Đã làm (CHANGELOG ngày 2026-10-25, cập nhật 2026-11-14) |
| NEW-018 | Nút "Yêu cầu giáo viên mở khoá thiết bị" khi `DEVICE_MISMATCH` + sự kiện realtime cho GV; GV chấp nhận → đặt lại thiết bị (R5.2) | SV đổi/mất thiết bị giữa bài vẫn vào lại được mà không bỏ qua kiểm soát | attempt, monitor | — (dùng `audit_log`) | 2026-10-27 | Đã làm (CHANGELOG ngày 2026-10-28); chỉ phát sinh trong 1 bài thi hoặc khi SV đang `FACE_EXEMPT` (D20) |
| NEW-019 | Duyệt hàng loạt bản ghi điểm danh `PENDING` 1-Click kèm lý do & Audit Log (`POST /attendance/sessions/{id}/records/batch-resolve`) | Giảng viên xử lý nhanh 15–30 SV chờ duyệt trong 1 transaction để chốt sổ buổi học | attendance | — (dùng `audit_log`) | 2026-10-28 | Đã làm (CHANGELOG ngày 2026-10-28) |
| NEW-020 | Chế độ Máy chiếu toàn màn hình (`Full-screen Projector Mode`) trong `RotatingQrCard.vue` | Sinh viên cuối giảng đường 100 chỗ quét QR xoay & đọc mã phòng 6 số cỡ `72px` rõ nét | attendance, exam | — | 2026-10-28 | Đã làm (CHANGELOG ngày 2026-10-28) |
| NEW-021 | Duyệt hàng loạt thí sinh `HOLD` 1-Click (`POST /exams/{id}/monitor/hold/approve-all`) + Mẫu câu nhắc nhở nhanh phòng thi | Giảng viên coi thi mở cổng cho cả nhóm SV sóng GPS yếu trong 2 giây | attempt, monitor | — (dùng `audit_log`) | 2026-10-28 | Đã làm (CHANGELOG ngày 2026-10-28) |
| NEW-022 | Mốc chấm nhanh Tự luận (`0đ / 25% / 50% / 75% / 100%`) + Điều hướng `← SV trước / SV kế tiếp →` & `Lưu & Chuyển SV tiếp →` | Tăng tốc độ chấm bài tự luận gấp 3 lần trên `ExamGrading.vue` | grading | — | 2026-10-28 | Đã làm (CHANGELOG ngày 2026-10-28) |

## 7. Giả định (`[ASSUMPTION]`) — đã kiểm chứng
- A1: Số buổi học của môn = `số tín chỉ × 5` (3 tín = 15 buổi), mặc định lấy từ `subject.total_sessions` (nhập tay khi tạo môn), GV sửa được ở `course_section.total_sessions`. Vị trí điểm danh nằm ở `attendance_session.geo_*` (từng buổi), KHÔNG còn ở `course_section`. Học kỳ lưu dạng `{năm}-K1|K2-D1|D2` hoặc `{năm}-HE`.
- A2: Ngưỡng cấm thi mặc định 20% (cấu hình 20–30% theo lớp học phần).
- A3: Điểm chuyên cần = `10 − tổng điểm trừ` (min 0); điểm gốc `attendance_base_score` cấu hình được.
- A4: Số buổi nghỉ để tính màu vàng/đỏ mặc định chỉ tính **nghỉ không phép**; bật `count_excused_in_ban` để tính cả nghỉ có phép.
- A5 *(cập nhật 2026-11-07 / 2026-11-25)*: Bài thi có hình thức chính `MCQ` hoặc `ESSAY`, đồng thời **cho phép kết hợp cả câu trắc nghiệm (`SINGLE`, `MULTIPLE`) và câu tự luận (`ESSAY`) trong cùng một đề thi**. Khi nộp bài, phần trắc nghiệm được tự chấm ngay; nếu đề có câu tự luận thì `grading_status=PENDING` chờ GV chấm tự luận rồi cộng tổng điểm quy đổi theo `max_score`.
- A6: Trắc nghiệm mặc định 1 đáp án đúng (`SINGLE`); `MULTIPLE` chấm all-or-nothing. **Đã chốt (R5.5, 2026-10-27)**: giữ tất cả-hoặc-không; không thêm `scoring_mode`, không chấm từng phần.
- A7: Thi đồng loạt: GV bấm Bắt đầu; cho vào muộn tối đa `late_join_minutes` (mặc định 5 phút).
- A8 *(cập nhật S4)*: Chỉ `TAB_HIDDEN`, `FULLSCREEN_EXIT`, `MULTI_TAB`, `DEVICE_CHANGED` tính vào ngưỡng vi phạm cứng (`PAGE_RELOAD` chỉ ghi mức `INFO`, `counted=0`, không phạt oan khi SV tải lại trang); nhóm "mềm" (blur, copy/paste, chuột phải, phím tắt, DevTools) chỉ ghi + cảnh báo, bật `exam.count_soft_events` để tính.
- A9: Điểm danh: SV ngoài roster luôn bị từ chối (đã bỏ chức năng vãng lai, 2026-10-26); bài thi chỉ cho SV trong roster; **[R1.3 — đã chốt 2026-10-27]** cột `exam.allow_unlisted` bị bỏ hẳn (A19), không còn chế độ cho SV tự do vào thi.
- A10: Khoá đăng nhập: mỗi chu kỳ 5 lần sai → khoá 1 → 3 → 5 → 10 → 20 phút (sau đó giữ 20); hết khoá được thêm 5 lần; đăng nhập đúng reset. Admin mở khoá xoá cả khoá tạm.
- A11: Geofence điểm danh: bán kính **do GV chọn khi mở QR** (mặc định 20 m, giới hạn 5–500 m, sửa được khi buổi còn OPEN), sai số GPS tối đa **30 m**. Trong phạm vi → ghi nhận; ngoài phạm vi → `UNEXCUSED` + `OUT_OF_RANGE`. **[Bị thay thế từ R1.6 / R7.11]**: vùng đệm gấp đôi + sai số tối đa mặc định 2×r (D13, A13).
- A12: Bài thi cũng kiểm tra vị trí **lúc vào thi** (cùng ngưỡng 20 m/30 m); không đạt → lượt thi `HOLD` (không nhận đề) chờ GV *Cho phép vào* / *Từ chối*; còn `HOLD` khi kết thúc → `DENIED`.
- A13 *(đợt R, **đã chốt 2026-10-27**)*: Vùng đệm GPS áp cho **thi** như sau: `d ≤ r` → `JOINED`; `r < d ≤ 2r` → `HOLD` + `geo_flag=OUT_OF_RANGE_NEAR`; `d > 2r` → `HOLD` + `OUT_OF_RANGE` (thi không có `UNEXCUSED`; mọi trường hợp không đạt đều chờ GV *Cho phép vào / Từ chối*). Phụ lục R1.6 chỉ nói về điểm danh.
- A14: `ClientIpResolver` (R7.2) được **làm bản tối thiểu ở R2.4** (một chỗ cắm duy nhất, tạm trả `getRemoteAddr()`) vì R2.4 cần IP trước khi tới R7; R7.2 hoàn thiện (CF-Connecting-IP chỉ tin khi nguồn là loopback).
- A15: QR xoay: `token = {sessionId}.{slice}.{mac}`, `mac = base64url(HMAC-SHA256(key, sessionId + "." + slice))` cắt 128 bit; `key = HMAC(serverSecret, session.qr_token)` (mỗi buổi một khoá; `qr_token` thành muối bí mật khi xoay). `serverSecret` tạm dẫn xuất từ `app.jwt.secret`, **tách secret riêng ở R9.1**. Chấp nhận slice hiện tại + liền trước + `app.qr.grace-seconds` (mặc định 5). GV tải token mới bằng REST tại mốc `validUntil` (không cần WS). Nhập mã 6 số → `resolve` cấp token của slice hiện tại (đường vòng có chủ ý, D12).
- A16: Khung ảnh khuôn mặt gửi **cùng một request** với check-in/join (JSON base64, ~3 khung JPEG ≤ ~480 px, tổng ≪ `multipart.max-file-size=5MB`), kèm `captureNonce` một lần (cấp bởi `GET /public/attendance/{token}` / `GET /public/exams/{joinToken}`, lưu in-memory, TTL ~5 phút) để chống phát lại. Thứ tự server: rate limit → token → **B1** → GPS → **mặt** → ghi bản ghi (một lần ghi, idempotent). Lần quét lại giữa giờ thi dùng `attemptToken`.
- A17: `active_join_code`: buổi mở lại (REVIEW→OPEN) cố gắng giữ mã cũ, va chạm thì cấp mã mới; khi khởi động chạy job dọn dòng mồ côi (tham chiếu buổi/đề không còn hoạt động). `join_code` ở bảng gốc chỉ là bản sao để hiển thị; nguồn bảo đảm duy nhất là `active_join_code`.
- A18 *(cập nhật theo `schema.sql` thực tế)*: `student_device` lưu theo cặp `UNIQUE(student_code, device_id)` với các cột `device_class`, `user_agent`, `first_seen_at`, `last_seen_at`, `note` (không có cột `approved`). `DEVICE_DUP` xét khi cùng `device_id` dùng cho nhiều `student_code`.
- A19: **B1 áp cho mọi SV vào thi** → `exam.allow_unlisted=1` không còn cho SV ngoài danh sách (không có họ tên để so khớp). **Đã chốt (2026-10-27 & 2026-10-28): bỏ hẳn 3 cột vãng lai** (`exam.allow_unlisted`, `attendance_record.is_guest`, `exam_attempt.is_guest`) — xoá khỏi entity/DTO/UI/`schema.sql`; DB cũ (`SchemaPatch`): xoá dòng `attendance_record WHERE is_guest = 1`, giữ dòng `exam_attempt`, rồi `DROP COLUMN` cả 3 cột (`try/catch` riêng); xoá `AttendanceWalkInCleanup` (R1.3, R1.8).
- A20: Lượt thi chưa có cột `flags`; cờ `NEW_DEVICE`/`DEVICE_DUP` của thi ghi bằng `exam_event` (`counted=0`) và thêm cột `exam_attempt.device_changed TINYINT(1) NOT NULL DEFAULT 0` (R12.2) để hiện ở bảng giám sát, màn chấm điểm và lịch sử rà soát. Với điểm danh, `attendance_record.flags` là `VARCHAR(160)` (R1.4).
- A21: Mã lỗi mới (đặt tên, chờ xác nhận): `IDENTITY_MISMATCH` (409/422, thông báo chung), `SERVER_BUSY` (503 + `Retry-After`), `FACE_UNAVAILABLE`/`FACE_BUSY` (503). `RATE_LIMITED` đã có (429 + `Retry-After`).
- A22: R11.10 (hiệu chỉnh ngưỡng mặt với người thật) chạy trên **LAN/localhost, người tham gia tự nguyện**, vì trước R9 chưa được nhận ảnh khuôn mặt thật qua internet (§15).
- A23: Thứ tự ưu tiên khi gộp tín hiệu GPS / mặt / thiết bị: tính `status` từ GPS + giờ trước; `PRESENT/LATE` mà mặt lỗi (`FACE_MISSING/FACE_FAILED`) hoặc SV đang `FACE_EXEMPT` mà đổi thiết bị → hạ thành `PENDING`; đã `PENDING/UNEXCUSED` thì giữ nguyên nhưng vẫn ghi `face_status`/cờ; cờ luôn cộng dồn (`docs/02` §7.9).
- A24: `desktop_policy=RELAXED` chỉ nới giới hạn sai số lên 150 m; các ngưỡng khoảng cách (`r`, `2r`) giữ nguyên.
- A25: `qr_rotate_seconds` hợp lệ: `0` hoặc 10–300 giây.
- A26: Thêm cột `exam.face_recheck_count TINYINT NOT NULL DEFAULT 0` (0–5) — bảng DB ở phụ lục §4 đã bổ sung cột này (R11.5).
- A27: `face_status = NULL` khi `app.face.enabled=false` (và với bản ghi cũ trước R11).
- A28 *(cập nhật theo `schema.sql`)*: `student_device` lưu `device_class`, `user_agent`, `first_seen_at` và `last_seen_at` để GV nhận diện thiết bị trong lịch sử rà soát.
- A29 *(cập nhật theo `schema.sql`)*: `face_profile` lưu mẫu theo `student_code` duy nhất (`UNIQUE(student_code)`), còn `face_exemption` lưu theo cặp `UNIQUE(student_code, course_section_id)` với phạm vi `TODAY | SEMESTER`; mọi thao tác xem/reset/miễn quét trên API `/api/v1/face/**` vẫn bắt buộc kiểm tra quyền sở hữu `course_section.teacher_id` của GV đăng nhập.
- A30: `handled` ở `GET /face/issues` = GV đã đặt trạng thái thủ công (`source=MANUAL` hoặc `geo_override`).
- A31 *(cập nhật S3/S-Phase2)*: Dự phòng polling 3 s chạy ngầm tự động ở `ExamRoom.vue` và `AttendanceSessionView.vue` kết hợp kênh heartbeat 5 s ở `ExamPublicFlow.vue` để giao diện luôn đồng bộ ngay cả khi kết nối WebSocket qua Quick Tunnel bị gián đoạn.
- A32: Điểm danh: cùng MSSV, bản ghi đã có `deviceId` khác → `409 DEVICE_MISMATCH` + cờ `DEVICE_CONFLICT` vào bản ghi cũ + WS `DEVICE_ALERT`, **không đổi** `status`.
- A33: Heartbeat: đọc `app.exam.heartbeat-timeout-seconds` từ cấu hình (scheduler hiện hard-code 20) và thêm `heartbeat-grace-seconds=45`: < 20 s bình thường · 20–45 s "mất tín hiệu" · > 45 s offline + sự kiện `NETWORK` (INFO, `counted=0`).
- A34: **Đã bỏ công tắc `app.device.cross-session-enforce`** (cập nhật 2026-10-28, D7/D20): không còn nhánh `enforce=true`, không có màn/API duyệt thiết bị (`DeviceApprovalList`, `/devices/**`), không có cột `approved` trong `student_device`.
- A35: Khi SV dùng thiết bị khác lần đầu: tự ghi nhận thiết bị mới vào `student_device`, gắn cờ thông tin `NEW_DEVICE` (“Thiết bị đã thay đổi so với lần đầu”) + WS `DEVICE_ALERT` + ghi lịch sử rà soát (`exam_attempt.device_changed=1` ở thi). **Ngoại lệ duy nhất**: SV đang `FACE_EXEMPT` đổi thiết bị → **thi**: `DEVICE_MISMATCH` + yêu cầu GV mở khoá (NEW-018); **điểm danh**: `PENDING` + `NEW_DEVICE` chờ GV mở khoá/xử lý.
- A36: Phạm vi miễn quét mặc định (chủ dự án chốt 2026-10-27, §16 câu 3) = **`SESSION`** khi GV thao tác từ dòng/buổi điểm danh, **`EXAM`** khi thao tác từ dòng/đề thi; `UNTIL_REMOVED` chỉ khi GV chọn tay. Mở từ danh sách SV ở màn "Khuôn mặt" mà không có buổi/đề hiện tại → GV phải chọn tường minh (không có mặc định ngầm `UNTIL_REMOVED`) `[ASSUMPTION]`.
- A37: Gỡ vãng lai trên DB cũ (`SchemaPatch`, R1.8): chạy `DELETE FROM attendance_record WHERE is_guest = 1` trước, giữ nguyên các dòng `exam_attempt` cũ (để bảo toàn đáp án và điểm), sau đó `DROP COLUMN` cho 3 cột `exam.allow_unlisted`, `attendance_record.is_guest`, `exam_attempt.is_guest`. Xoá `AttendanceWalkInCleanup`.
- A38: Lịch sử rà soát B7/R12 áp dụng cho **cả điểm danh và thi**: điểm danh là ma trận tăng dần theo buổi; thi là lịch sử theo từng đề (cột `exam_attempt.device_changed`, endpoint `GET /api/v1/exams/{id}/review-history` và `/api/v1/face/review/exams/{id}`), gồm cả lần quét lúc vào thi và các lần quét lại ngẫu nhiên trong giờ thi (`EXAM_RECHECK`). Hiển thị ở màn chấm điểm (`ExamGrading.vue`) trước khi *Chốt điểm* (`FINALIZE`) và trong ngăn kéo chi tiết SV (mục **“Các bài thi”** cạnh điểm danh).
- A39: Khi lớp (`ClassGroup.status`) ở trạng thái `COMPLETED` (Đã hoàn thành): màn rà soát vẫn mở để xem lại ở chế độ **chỉ đọc** (không ẩn đi, nhưng chặn mọi thao tác sửa/reset/miễn quét).
- A40: **Quy tắc ưu tiên khi mâu thuẫn**: Khi `AGENT_PROMPT_PHU_LUC_R.md` và `ARCHITECTURE.md` mâu thuẫn với `docs/01–09` hoặc phần code đã viết trước đó (ví dụ R1.1–R1.3 cũ), thì `AGENT_PROMPT_PHU_LUC_R.md` và `ARCHITECTURE.md` thắng; phần code cũ sai logic phải được **ghi đè và xoá hẳn logic cũ**, không giữ tương thích ngược.

## 8. Lịch sử kiến trúc
Xem `CHANGELOG.md` cho thay đổi theo chức năng.
- 2026-11-25: **Tổng rà & đồng bộ toàn diện tài liệu kiến trúc (`ARCHITECTURE.md`, `CHANGELOG.md`, `docs/01`–`09`, `SQL-NOTES.md`, `README.md`)**: thay thế toàn bộ thiết kế cũ không còn khớp logic code bằng kiến trúc thực tế hiện tại.
- 2026-11-18..19: **Chuẩn hoá trình soạn đề, phòng thi, QR tự thích nghi & chốt điểm bài thi (§21)**: gỡ bỏ hoàn toàn cơ chế ẩn đáp án 15s phía GV soạn đề (`forceIncludeAnswers=true`), kiểm tra câu hỏi tuần tự `1 → N` (câu `ESSAY` không bắt buộc đáp án); khoá cố định sidebar `Nhật ký vi phạm & Hoạt động` (`340px`, `sticky`) ở `ExamRoom.vue` khi zoom trình duyệt; tự động kết thúc ca thi (`TeacherExamAttemptController.finalizeExam` gọi `endExam` trước khi `finalizeExam`) khi bấm Chốt điểm bài thi đang `RUNNING` mà thí sinh đã nộp xong; phân biệt trạng thái `Đã chốt điểm` và `Đã hoàn thành`; đưa `RotatingQrCard` về chuẩn 1 link HTTPS sạch duy nhất tự thích nghi thiết bị theo `User-Agent` và nối lại sự kiện `@present` mở trang Chiếu QR điểm danh.
- 2026-11-07..15: **Hoàn thiện hạ tầng tự khởi chạy, phiên đăng nhập, nhận diện khuôn mặt & lọc đa chiều Điểm danh (§21)**: lưu JWT ở `localStorage` giữ phiên chung giữa các tab; `FaceClient` ép `HTTP_1_1` gọi `/embed-base64` khắc phục lỗi `h2c` Uvicorn, tinh chỉnh ngưỡng `match-threshold=0.55` (ONNX `w600k_mbf.onnx` + fallback DCT/HOG), cho phép quét lại mặt tại phòng chờ thi (`HOLD`); `SchemaPatch` tự khởi tạo schema/sample-data trên DB trống, `AsyncAppender` chống treo log Tomcat, in QR LAN ra CMD, `run-tunnel.ps1` tự tải `tools/cloudflared.exe` (`--protocol http2`); giữ vé điểm danh `checkInTicket` khi F5 trang QR; thêm bộ lọc đa chiều 5 tiêu chí trên `AttendanceList.vue`.
- 2026-10-29..30: **Hoàn thành Đợt S (`S0–S13` & `S-Phase2`, §19–§20)**: sửa dứt điểm lỗi self-invocation `@Transactional` trong `TxRetry` bằng `TransactionTemplate(REQUIRES_NEW)`, outbox nộp bài retry luỹ tiến, chuẩn hoá `ApiError` có `errorId`/`hint`, bỏ phạt oan `PAGE_RELOAD`, `ScoreResolver`, cột `student.cohort`, đồng bộ động URL Cloudflare Tunnel HTTPS và dự phòng kênh đôi (heartbeat 5s + silent polling 3s).
- 2026-10-28: **Hoàn thành triển khai Đợt R (R1–R8, R10–R12; giữ khoá R9) + 4 tinh chỉnh kiến trúc & 4 tính năng BA Giảng viên (`NEW-019`..`NEW-022`)**: (1) Bỏ hẳn nhánh `cross-session-enforce=true`, màn/API duyệt thiết bị và cột `approved` trong `student_device`, giữ ngoại lệ duy nhất cho SV đang `FACE_EXEMPT` đổi thiết bị; (2) Gỡ hoàn toàn vãng lai (`exam.allow_unlisted`, `attendance_record.is_guest`, `exam_attempt.is_guest`) trong `SchemaPatch` + `schema.sql` + xoá `AttendanceWalkInCleanup`; (3) Lịch sử rà soát B7/R12 cho cả điểm danh và thi (`exam_attempt.device_changed`, ngăn kéo rà soát ở `ExamGrading.vue` trước khi chốt điểm và mục "Các bài thi" trong ngăn kéo chi tiết SV); (4) Lớp `COMPLETED` xem rà soát ở chế độ chỉ đọc; (5) Bổ sung `NEW-019`..`NEW-022` theo phân tích BA giảng viên (`BAanalyst.md`).
- 2026-10-27: **Chốt toàn bộ câu mở §16** (câu 1–7): cách đặt `match-threshold`, miễn quét mặc định `SESSION/EXAM` (A36), bỏ cột `exam.allow_unlisted` (A19), GPS thi → `HOLD` (A13), giữ quy tắc trước R9, consent không làm. Chỉ cập nhật tài liệu, chưa có code.
- 2026-10-27: **Chốt D7/D20** (§16 câu 8, phương án 2): `NEW_DEVICE` chỉ là cờ thông tin khi dùng Quick Tunnel; thêm bảng quyết định thiết bị ở §12 và rà đồng bộ B3/R11.7 qua phụ lục, `docs/01`–`docs/09`.
- 2026-10-27: **Lập kế hoạch Đợt R** (chưa code): tài liệu hoá phụ lục R vào ARCHITECTURE §9–§18, `docs/01`–`docs/10`, tạo `docs/10-tunnel-setup.md` (mục lục rỗng) và `AGENT_PROMPT_PHU_LUC_R.md`. Ghi đè có chủ đích: D9 (QR xoay), D8 (mã nhập tay), D10 (internet qua tunnel), §1/§3.12 của `AGENT_PROMPT.md`.
- 2026-10-25: Hoàn thành Phase 9 — Tối ưu hóa tải 150 sinh viên đồng thời (HikariCP pool 60, Tomcat 200 threads, latency < 1.0s), đóng gói toàn diện 1 JAR tích hợp Vue 3 SPA, cấu hình SPA fallback routing không xung đột API.
- 2026-10-25: Hoàn thành Phase 8 — Module `grading`, `history`, `dashboard`, xuất báo cáo R3/R4 (XLSX, DOCX, PDF) có watermark chính thức/tạm tính, tra cứu điểm thi công khai bằng MSSV + lookupCode.
- 2026-10-25: Hoàn thành Phase 7 — Module chống gian lận & giám sát phòng thi realtime (`ExamEvent`, `ExamMessage`, WebSocket STOMP, force submit, time extension, attempt reset).
- 2026-10-25: Hoàn thành Phase 6 — Module thi trực tuyến (`ExamAttempt`, `ShuffleService` Fisher-Yates + SplittableRandom, autograding MCQ, student taking flow).
- 2026-10-24: Hoàn thành Phase 5 — Module `com.qrattend.exam` quản lý đề thi, câu hỏi, đáp án, Excel question import [NEW-010], student preview [NEW-011], pin_last [NEW-014] *(cơ chế ẩn đáp án 15s phía GV đã gỡ ngày 2026-11-19)*.
- 2026-10-24: Hoàn thành Phase 4 — Module `com.qrattend.export` xuất R1/R2 (XLSX, DOCX, PDF) với embedded font Arial Identity-H đảm bảo hiển thị tiếng Việt Unicode 100%.
- 2026-10-24: Khởi tạo thiết kế.

## Lọc đa chiều (faceted filtering) — P11.3, S10, S12 & Đợt 2026-11-15
- Trang **Môn học**: khoa ↔ số tín chỉ (`/subjects/filter-options`).
- Trang **Lớp dạy**: khoa → học kỳ ↔ môn học (`/classes/filter-options`).
- Trang **Sinh viên**: lớp ↔ học kỳ ↔ môn học ↔ khóa K (`/students/filter-options`).
- Trang **Điểm danh QR**: môn học ↔ học kỳ ↔ khóa ↔ lớp ↔ buổi (`/attendance/sessions/filter-options`).
- Mỗi ô lọc có danh sách lựa chọn **tính theo các ô còn lại** (bỏ chính nó), lấy từ `GET /classes|students/filter-options`; chọn ô nào thì các ô khác tự thu hẹp, ô đang chọn vẫn đổi được. Chỉ tính trên lớp học phần của GV đăng nhập (`course_section.teacher_id`).
- Danh sách lọc bằng một truy vấn JPQL với `EXISTS` (semi-join) trên index sẵn có (FK `class_id`, `uq_cs`), tham số null = bỏ qua điều kiện.
- FE: `composables/useFacetFilters.ts` — debounce 150ms, huỷ request cũ (AbortController, "latest wins"), tự bỏ lựa chọn không còn hợp lệ rồi tải lại.
- Không dùng A*/IDA*: đây là bài lọc dữ liệu, không phải tìm đường/tìm kiếm trạng thái.

## Quản lý khoa (ADMIN) — P11.3
- ADMIN quản lý khoa ở dashboard (`/admin/faculties`); không còn thêm khoa trong form tài khoản; `POST /faculties` chỉ còn TEACHER. ADMIN vẫn `GET /faculties/**` để chọn khoa khi tạo/sửa tài khoản.
- Xoá khoa bị chặn nếu còn lớp, môn học hoặc tài khoản thuộc khoa. Mọi thao tác ghi nhật ký (`CREATE_FACULTY`, `EDIT_FACULTY`, `DELETE_FACULTY`).

---

## 9. ĐỢT R — Review, Vào phòng, Đồng thời, Go-live qua Cloud Tunnel (`COMPLETED` — giữ khoá R9)
> Nguồn chuẩn: `AGENT_PROMPT_PHU_LUC_R.md` (ghi đè một phần `AGENT_PROMPT.md`). Mục này là **bản đồ kiến trúc**; task ở `docs/08` Phase R, luật ở `docs/02` §7, API ở `docs/04` §10, DB ở `docs/03` §5, bảo mật ở `docs/05` §7–§8, chạy/kiểm thử ở `docs/09` §6–§8.

### 9.1 Trạng thái & phụ thuộc phase
| Phase | Nội dung | Phụ thuộc / lưu ý | Trạng thái |
|---|---|---|---|
| R1 | Định danh (B1), sức chứa (B2), thiết bị trong buổi (B3 một phần), vùng đệm GPS, gỡ 3 cột vãng lai | `NameNormalizer`, `SchemaPatch` gỡ `is_guest`/`allow_unlisted` | ✅ |
| R2 | Mã phòng 6 số, `/join`, nhiều ca, rate limit, QR xoay | `JoinCodeService`, `RotatingQrService`, `RateLimitService` | ✅ |
| R3 | Thích nghi laptop/Android/iPhone, màn chặn, responsive | `useDeviceProfile`, `DeviceBlockerOverlay`, `RoomBadge` | ✅ |
| R4 | Đồng thời & deadlock | `@Version`, `FOR UPDATE`, `TxRetry`, atomic SQL | ✅ |
| R5 | Luồng thi (B5, mở khoá thiết bị, ngưỡng heartbeat) | `requestDeviceUnlock`, `approveDeviceUnlock` | ✅ |
| R6 | Lưu nháp / outbox / `clientSeq` | `useAnswerOutbox`, `upsertAnswerWithClientSeq` | ✅ |
| R11 | Khuôn mặt (B6) & thiết bị xuyên buổi (D20) | `face-service`, `FaceService`, `StudentDeviceService` | ✅ |
| R12 | Lịch sử rà soát Thiết bị & Khuôn mặt (B7) cho cả Điểm danh & Thi; lớp `COMPLETED` chỉ đọc | `FaceController`, `FaceManagement.vue`, `ExamGrading.vue` | ✅ |
| R7 | Chạy qua Quick Tunnel | `application-tunnel.properties`, `run-tunnel.bat/.ps1`, `GeoStatsService` | ✅ |
| R8 | Kiểm thử đồng thời & tải (T1–T10, T11–T18) | `NameNormalizerTest`, `PhaseRAndNoFaceLeakTest`, `r8-concurrency-suite.js` | ✅ |
| R10 | Rà tài liệu | Đồng bộ `ARCHITECTURE.md`, `AGENT_PROMPT_PHU_LUC_R.md`, `BAanalyst.md`, `CHANGELOG.md` | ✅ |
| R9 | **Go-live gate** (bảo mật) | khoá tới khi chủ dự án gõ đúng `KÍCH HOẠT R9` | 🔒 |

Ghi chú số hiệu: phụ lục dùng T1–T10 và T11, T12, T14–T18 (**không có T13**) — giữ nguyên số để khớp tài liệu gốc.

### 9.2 Mô hình triển khai (Quick Tunnel)
```mermaid
flowchart LR
  SV["Sinh viên<br/>4G / Wi-Fi bất kỳ"] -- "HTTPS (TLS ở Cloudflare)" --> CF["Cloudflare edge<br/>https://tên-ngẫu-nhiên.trycloudflare.com"]
  CF == "tunnel chiều đi ra (không mở port router)" ==> CD["cloudflared<br/>cùng máy giảng viên"]
  CD -- "HTTP loopback" --> APP["Spring Boot :8088 (profile tunnel)<br/>SPA + /api + /ws · bind 127.0.0.1"]
  APP --> DB[("MySQL 127.0.0.1:3306")]
  APP -- "HTTP + secret nội bộ · timeout ~3 s" --> FS["face-service (Python)<br/>127.0.0.1:8099"]
```
- **Một origin duy nhất**: SPA build (static) + `/api` + `/ws` trên cổng `PORT` (8088); không cần CORS; WS dùng URL tương đối `/ws`.
- **TLS kết thúc ở Cloudflare** → `server.ssl.enabled=false` ở profile `tunnel`; LAN (profile mặc định) vẫn dùng HTTPS tự ký như D10.
- **Quick Tunnel**: không tài khoản, không tên miền; URL ngẫu nhiên **đổi mỗi lần chạy lại** → mọi link/QR đã phát hết tác dụng; chỉ phát QR/mã phòng *tại lớp, sau khi tunnel đã chạy*. Theo phụ lục: có giới hạn request đồng thời, không hỗ trợ SSE, không cam kết uptime — **cần xác minh lại bằng thực nghiệm** (T9, T10), đặc biệt WebSocket/SockJS qua tunnel.
- Hướng dẫn cài `cloudflared` từng bước sẽ được cung cấp riêng (`docs/10-tunnel-setup.md` hiện chỉ có mục lục rỗng — agent **không** tự bịa lệnh).

## 10. Đồng thời & khoá (R4)
### 10.1 Quy ước thứ tự khoá
**Luôn `exam → attempt → answer`; không bao giờ ngược lại.** Transaction cần cả hai mức thì khoá mức trên trước; `endExam` **không** giữ khoá exam trong lúc xử lý từng attempt (quyết định của agent, ghi nhận tại đây).

| Thao tác | Cơ chế | Ghi chú |
|---|---|---|
| `heartbeat`, đếm vi phạm, `lastActivity` | `UPDATE … WHERE id=? AND status IN ('JOINED','IN_PROGRESS')`, `violation_count = violation_count + 1` | Bỏ `findById` + `save` toàn entity (nguyên nhân lost-update: `SUBMITTED` bị ghi đè về `IN_PROGRESS`) |
| `saveAnswer` | tx ngắn: `SELECT … FOR UPDATE` attempt → kiểm tra trạng thái / hết giờ / `questionId` thuộc `attempt_question` / option thuộc câu / `essayText` ≤ `app.exam.essay-max-chars` → `INSERT … ON DUPLICATE KEY UPDATE` (kèm `WHERE client_seq < :seq` ở R6.4) | Dựa `uq_answer(attempt_id, question_id)` **đã có** trong `schema.sql` |
| `submitExam` | khoá attempt trước → chấm → ghi | Tuần tự với `saveAnswer`: không còn đáp án lưu sau khi chấm. Đáp án hỏng (parse lỗi) = 0 điểm + log, không hỏng cả lần nộp |
| `getAttemptInfo` (JOINED→IN_PROGRESS + xáo) | khoá attempt; `startedAt`/`shuffleSeed` chỉ đặt khi còn `null`; xáo một lần | F5 / 2 tab không tạo trùng `attempt_question` (PK `(attempt_id, question_id)` là lưới an toàn) |
| `endExam`, scheduler hết giờ | lấy `attemptId` tăng dần; mỗi bài 1 tx `REQUIRES_NEW` (bean riêng); lỗi → log + danh sách thử lại | Một bài lỗi không làm hỏng các bài khác |
| `checkIn`, `joinExam` | INSERT dựa `uq_ar` / `uq_attempt`; bắt `DataIntegrityViolationException` → đọc lại, trả bản ghi cũ (idempotent, B2) | Nâng cấp trạng thái dùng `@Version`/UPDATE có điều kiện; **cờ cộng dồn** (không ghi đè `flags`) |
| Cấp mã phòng | `INSERT` vào `active_join_code` (PK = `code`); va chạm → sinh lại ≤ 20 lần | Không `existsBy…` rồi `save` |

`@Version Long version` (+ `@DynamicUpdate`) đã được áp dụng cho `ExamAttempt` và `AttendanceRecord`, kết hợp `TransactionTemplate(PROPAGATION_REQUIRES_NEW)` bên trong `TxRetry` để tránh lỗi self-invocation proxy.

### 10.2 Ánh xạ lỗi → HTTP (`GlobalExceptionHandler`)
| Ngoại lệ | Xử lý |
|---|---|
| `DeadlockLoserDataAccessException`, `CannotAcquireLockException`, `PessimisticLockingFailureException` | `TxRetry`: tối đa 3 lần, backoff ngẫu nhiên 10–50 ms → hết lượt: **503** + `Retry-After: 1` (`SERVER_BUSY`, A21) |
| `OptimisticLockingFailureException` | **409** `CONFLICT` |
| `DataIntegrityViolationException` ở `checkIn`/`joinExam` | đọc lại + trả bản ghi hiện có (200) |
| Rate limit vượt ngưỡng | **429** + `Retry-After`, khoá luỹ tiến 1/3/5/10 phút |

### 10.3 Sự kiện sau commit & kích thước pool
- Không gọi WebSocket/IO trong transaction: dùng `@TransactionalEventListener(phase = AFTER_COMMIT)` (R4.8).
- Giữ nguyên HikariCP 60 / Tomcat 200 (P9) **cho tới khi R8 có số đo**; R4.10 chỉ chỉnh dựa trên số đo và ghi kết luận vào `docs/09`.

## 11. Vào phòng, mã phòng & QR xoay (R2)
```mermaid
sequenceDiagram
  participant SV as Sinh viên
  participant BE as Server
  SV->>BE: POST /public/join/resolve {code} (rate limit theo IP và theo code)
  BE-->>SV: {kind, token, title, subject, className, roomLabel, status} | thông báo chung nếu sai/đã đóng
  SV->>SV: Màn xác nhận "Môn – Lớp – Ca/Phòng" (B4)
  SV->>BE: GET /public/attendance/{token} hoặc /public/exams/{joinToken} → info + checkInTicket / captureNonce
  SV->>BE: POST check-in / join {MSSV, họ tên, deviceId, GPS, khung mặt, ticket}
  BE-->>SV: kết quả (idempotent nếu gửi lặp)
```
- **Mã phòng**: `active_join_code(code CHAR(6) PK, kind, ref_id, created_at)`; sinh bằng `SecureRandom`; xoá dòng khi buổi đóng/đề kết thúc/xoá/unpublish (A17). Link ngắn `/j/{code}` ≡ nhập mã. `allow_manual_code=0` → chỉ vào bằng QR. `room_label` hiển thị lớn cạnh QR/mã và trên màn xác nhận của SV.
- **QR xoay (chỉ điểm danh)**: công thức ở A15; `qr_rotate_seconds` 0 = QR cố định (token tĩnh như cũ). Sau khi mở link hợp lệ server cấp `checkInTicket` (ký, ~3 phút) để SV nhập form chậm không hết hạn. **Thi không xoay**: `join_token` cố định, chỉ vào được khi `PUBLISHED/RUNNING`.
- **Đường vòng có chủ ý**: mã 6 số cố định nên người nhận mã từ bạn bè vẫn vào được; chặn lạm dụng bằng B1 + B3 + GPS + rate limit + khuôn mặt, và GV có thể tắt `allow_manual_code`.
- **Rate limit** (`ratelimit/RateLimitService`): bộ đếm `ConcurrentHashMap` in-memory (không thêm thư viện) + dọn định kỳ, khoá theo `clientIp` và theo `code`; áp cho `resolve`, `check-in`, `join`, `public/results` theo ngưỡng `app.rate-limit.public-per-minute=10` và `join-fail-per-minute=10` (khoá luỹ tiến `1,3,5,10` phút). Chỉ chạy trên một instance (đủ cho mô hình 1 máy GV).

## 12. Định danh, sức chứa, thiết bị (R1, R3, R5)
- **Thứ tự kiểm tra ở server** (check-in / join): rate limit → token/trạng thái buổi-đề → **B1** (MSSV + họ tên) → thiết bị/B3 → GPS (R1.6) → mặt (R11) → ghi một lần. Sai B1 → **một** thông báo chung `IDENTITY_MISMATCH`, cùng mã HTTP và hình dạng phản hồi dù MSSV có tồn tại hay không; **không tạo bản ghi**.
- **`NameNormalizer`**: NFC → trim → gộp khoảng trắng → lower (`Locale.ROOT`) → NFD bỏ dấu (`\p{M}`) và `đ→d` (`đ` không phân rã bằng NFD nên xử lý riêng) → so sánh bằng. MSSV: UPPER + trim như hiện tại.
- **Sức chứa B2**: ≤ 1 bản ghi/buổi, ≤ 1 lượt/đề, tổng ≤ sĩ số; ba lớp bảo vệ = service + `UNIQUE` (`uq_ar`, `uq_attempt` đã có) + idempotent. SV bị xoá khỏi danh sách giữa chừng → bản ghi được đánh dấu cho GV rà soát (R1.5).
- **Vùng đệm GPS (D13)**, `r` = bán kính, `d` = khoảng cách, `A` = `geo_max_accuracy_m` (mặc định 2×r, 5–500 m):

| Điều kiện | Điểm danh | Thi (A13, đã chốt) |
|---|---|---|
| thiếu toạ độ | `PENDING` + `NO_GPS` | `HOLD` + `NO_GPS` |
| `accuracy > A` | `PENDING` + `LOW_ACCURACY` | `HOLD` + `LOW_ACCURACY` |
| `d ≤ r` | `PRESENT`/`LATE` | `JOINED` |
| `r < d ≤ 2r` | `PENDING` + `OUT_OF_RANGE_NEAR` (GV quyết) | `HOLD` + `OUT_OF_RANGE_NEAR` |
| `d > 2r` | `UNEXCUSED` + `OUT_OF_RANGE` + cảnh báo SV (vẫn điểm danh lại để nâng cấp nếu vào lại vùng) | `HOLD` + `OUT_OF_RANGE` |

  Ví dụ `r = 20 m`: 15 m → đạt; 35 m → PENDING; 60 m → UNEXCUSED. *(`[ASSUMPTION]` của phụ lục: chủ dự án sửa nếu hiểu sai "gấp đôi".)* Các quy tắc cũ giữ nguyên: không hạ cấp bản ghi đã đạt; không ghi đè bản ghi `source=MANUAL`. **Thi không bao giờ tự `DENIED` vì GPS**: ngoài `r` chỉ `HOLD`, GV *Cho phép vào / Từ chối*; lượt còn `HOLD` khi đề kết thúc → `DENIED` (A12).
- **Thiết bị (B3, D19, D20 cập nhật 2026-10-28)**: trong buổi/đề (R1.4) → khác thiết bị cho cùng MSSV: 409 + sự kiện WS cho GV; **xuyên buổi** bằng `student_device` (A18, R11.7): đã bỏ hẳn nhánh duyệt thiết bị (`cross-session-enforce`, `DeviceApprovalList`, `/devices/**`, cột `approved`). Khi SV dùng thiết bị khác lần đầu → chỉ gắn cờ thông tin `NEW_DEVICE` (“Thiết bị đã thay đổi so với lần đầu”) + WS `DEVICE_ALERT` + ghi lịch sử rà soát (`exam_attempt.device_changed=1` ở thi); vào lại thi từ thiết bị/URL mới được sau B1 + quét mặt lại; **ngoại lệ duy nhất**: SV đang miễn quét (`FACE_EXEMPT`) đổi thiết bị thì cần GV mở khoá.
- **Quyết định xử lý thiết bị lạ (D20, R11.7)** — một bảng quyết định dùng chung cho điểm danh và thi:
```mermaid
flowchart TD
  A["Check-in / join: MSSV + họ tên khớp (B1)"] --> B{"student_device của (MSSV, GV)"}
  B -- "chưa có thiết bị nào (buổi đầu)" --> C["Gắn tự động vào student_device"]
  B -- "deviceId đã gắn" --> OK["Bình thường"]
  B -- "deviceId lạ (đổi máy lần đầu)" --> E{"SV đang FACE_EXEMPT?"}
  E -- "không" --> F["Cờ thông tin NEW_DEVICE + WS DEVICE_ALERT<br/>ghi student_device + lịch sử rà soát (B7/R12)<br/>thi: vào lại được sau B1 + quét mặt lại<br/>quét mặt hỏng → HOLD, GV Cho phép / Từ chối"]
  E -- "có (ngoại lệ duy nhất)" --> G["Cần GV mở khoá (không còn mặt để bù)<br/>thi: DEVICE_MISMATCH + NEW-018<br/>điểm danh: PENDING + NEW_DEVICE (A35)"]
```
- **Phân loại thiết bị (R3)**: `device_class` do **server** suy ra từ User-Agent (không tin client); `useDeviceProfile` chỉ để chọn màn hình/hướng dẫn. `desktop_policy` (GV chọn theo buổi/đề): `PENDING` (chờ GV duyệt; thi → `HOLD`) · `RELAXED` (sai số tối đa 150 m) · `BLOCK` (bắt dùng điện thoại). iPhone không có Fullscreen API → bỏ `requireFullscreen`, không tính vi phạm "thoát toàn màn hình"; dùng Wake Lock nếu có.
- **Vào lại bài (B5/R5.1)**: đã có lượt `(đề, MSSV)` → kiểm tra họ tên + `deviceId`; `SUBMITTED/EXPIRED` → báo đã nộp; `IN_PROGRESS` → cấp token mới (vô hiệu token cũ) và **bỏ qua** `late_join_minutes`; chỉ lượt **mới** bị chặn bởi `late_join_minutes`. Lưu IP/UA của lần join đầu; join thứ hai khác thiết bị → cảnh báo GV (R5.3).
- **Heartbeat / mạng (R5.6 — đã triển khai)**: đọc từ `application.properties` (`app.exam.heartbeat-timeout-seconds=20`, `app.exam.heartbeat-grace-seconds=45`): mất tín hiệu < 20 s bình thường; 20–45 s hiện cảnh báo mất tín hiệu; > 45 s đánh dấu offline và ghi sự kiện `NETWORK` (`INFO`, `counted=0`), không tính vi phạm quy chế.

## 13. Xác minh khuôn mặt (R11, B6, D16)
```mermaid
flowchart LR
  B["Trình duyệt SV<br/>camera trước, ~3 khung JPEG ≤ 480 px<br/>(có chụp lại retake)"] -->|"cùng request check-in/join<br/>hoặc lobby re-verify"| S["Spring: FaceService + FaceClient (HTTP/1.1)"]
  S -->|"POST /embed-base64 + X-Face-Secret<br/>timeout 3 s, ≤ max-concurrency"| F["face-service (FastAPI + ONNX CPU)<br/>Haar/CLAHE · w600k_mbf.onnx (512d) / DCT+HOG"]
  S --> P[("face_profile<br/>student_code UNIQUE · vector AES-GCM")]
  S --> FS[/"data/face/*.enc<br/>ảnh đăng ký AES-GCM"/]
  S --> C[("face_check<br/>kết quả + điểm, không ảnh")]
```
- **Bất biến riêng tư**: không ai (SV, GV, ADMIN, MANAGER) xem được ảnh/vector qua UI hay API; DTO không chứa; ảnh không vào file xuất, không vào log. Chỉ giữ ảnh của **lần đăng ký đầu** (để tính lại vector khi đổi mô hình); các lần sau chỉ ghi `face_check`. Không ghi video; `track.stop()` ngay khi xong. Test `PhaseRAndNoFaceLeakTest` (T18) quét tự động toàn bộ endpoint/DTO.
- **Khoá**: `FACE_DATA_KEY` (env); thiếu → tự sinh `data/face/.key` ở lần chạy đầu + cảnh báo log (đã gitignore). Mất khoá = mất toàn bộ mẫu → cần quy trình sao lưu khoá tách khỏi dữ liệu (xem §15).
- **Trạng thái**: ở bản ghi điểm danh/lượt thi (`face_status`): `OK` (`VERIFIED`) · `ENROLLED` (đăng ký tự động lần đầu) · `FACE_MISSING` = "Thiếu quét khuôn mặt" · `FACE_FAILED` = "Khuôn mặt không khớp" · `FACE_EXEMPT` = "Miễn quét"; ở bảng `face_check.status`: `ENROLLED | VERIFIED | MISMATCH | MISSING | EXEMPT`. `FACE_MISSING/FACE_FAILED` xử lý như `PENDING` ở điểm danh (GV chọn thủ công mới *Chốt* được) và `HOLD` ở bài thi (SV có thể quét cập nhật lại ngay tại phòng chờ `ExamPublicFlow`, hoặc GV bấm *Cho phép* / *Reset lượt*). Tối đa `app.face.max-attempts` (5) lần thử/buổi, vượt → `FACE_MISSING`.
- **Khi `face-service` không chạy**: `FaceClient` tách riêng trạng thái `UNAVAILABLE` (giao diện hiện rõ dịch vụ nhận diện tạm ngưng thay vì báo nhầm lỗi từ phía SV); điểm danh/thi **vẫn nhận** và ghi `FACE_MISSING` (không làm kẹt cả lớp). Giao tiếp HTTP nội bộ ép `HttpClient.Version.HTTP_1_1` sang `/embed-base64` để tương thích tuyệt đối với Uvicorn.
- **Phạm vi dữ liệu**: `face_profile` unique theo `student_code` toàn hệ thống; Reset ảnh xoá mẫu để lần sau đăng ký lại. Miễn quét (`face_exemption`): lưu theo cặp `UNIQUE(student_code, course_section_id)` với phạm vi `TODAY | SEMESTER`, lý do bắt buộc, hạn tuỳ chọn; vẫn qua B1 + GPS + thiết bị.
- **Thi**: bắt buộc khi vào thi; `face_recheck_count` 0–5 lần quét lại ngẫu nhiên trong giờ thi (mặc định 0; thất bại chỉ gắn cờ + báo GV, **không** đá khỏi bài).
- **Không có**: liveness/anti-spoof, GV duyệt ảnh, giám sát video. Đây là biện pháp **răn đe**; sai sót do GV sửa tay sau khi SV báo trực tiếp (`audit_log` có lý do).
- **Mô hình & ngưỡng**: Sử dụng mô hình ONNX 512 chiều `w600k_mbf.onnx` (InsightFace MobileFaceNet, đặt tại `face-service/models/w600k_mbf.onnx`, gitignore) kết hợp bộ phát hiện khuôn mặt đa tầng OpenCV Haar Cascade `alt2` + cân bằng sáng cục bộ `CLAHE`; nếu máy chưa chép file `.onnx`, dịch vụ tự chuyển sang thuật toán dự phòng `DCT + HOG` 512 chiều (khử thành phần DC chống khớp sai do ánh sáng nền). Ngưỡng khớp mặc định `app.face.match-threshold=0.55` (cấu hình qua `FACE_MATCH_THRESHOLD`).

## 14. Chế độ tunnel — cấu hình & mã (R7)
| Hạng mục | Quy định |
|---|---|
| Profile | `application-tunnel.properties`: `server.address=${BIND_ADDRESS:127.0.0.1}`, `server.ssl.enabled=false`, `server.shutdown=graceful` (đã bỏ công tắc duyệt thiết bị theo D20) |
| IP thật | `remoteip.remote-ip-header=CF-Connecting-IP`, `protocol-header=X-Forwarded-Proto`, `internal-proxies` = chỉ loopback (`127\\.0\\.0\\.1\|::1\|0:0:0:0:0:0:0:1`) → header chỉ được tin khi kết nối đến từ loopback; test giả mạo `CF-Connecting-IP` từ nguồn khác bị bỏ qua |
| `ClientIpResolver` | **một chỗ duy nhất** cho điểm danh, thi, rate limit, audit (nếu không, mọi SV đều là `127.0.0.1` → rate limit và `DEVICE_DUP` sai) |
| URL gốc của QR | `resolvePublicBaseUrl()`: `PUBLIC_BASE_URL` (env) → `runtime/public-url.txt` (do `run-tunnel` hoặc nút dán URL ghi) → suy từ `X-Forwarded-Proto` + `X-Forwarded-Host`/`Host` của request (`*.trycloudflare.com`) → URL IPv4 LAN. Luôn khử độc (`sanitizeBaseUrl`) chỉ giữ `scheme://host[:port]`. Nếu là `http://` khác localhost → cảnh báo `INSECURE_HTTP`; nếu là `localhost` → `QR_BASE_URL_LOCALHOST` |
| Phục vụ static | fallback SPA cho `/join`, `/j/**`, `/e/**`, `/a/**`, `/diag`…; asset băm tên `Cache-Control: public, max-age=31536000, immutable`; `index.html` `no-cache`; `/api/**` `no-store`; build Vite xuất thẳng vào `backend/src/main/resources/static` |
| WebSocket | URL tương đối `/ws`; `wss` suy từ `location.protocol`; STOMP heartbeat ≤ 25 s mỗi chiều; reconnect có jitter; sau reconnect **resync bằng REST**; kết hợp silent polling 3 s + heartbeat 5 s |
| Giới hạn thời gian | mọi API < 30 s (submit thi 60 s ở client); `spring.servlet.multipart.max-file-size=5MB` |
| Công khai | `GET /public/health`; `GET /public/diagnostics`; `GET /public/config` & `POST /public/tunnel-url`; trang `/diag` (HTTPS, định vị + sai số, WS, độ trễ ×5, lệch đồng hồ, `localStorage`, fullscreen, camera, trình duyệt nhúng; nút **Sao chép kết quả**) |
| Đồng hồ | đếm ngược dựa `serverTime` + hiệu chỉnh lệch (`useServerClock`); `expires_at` do server quyết (§3.4) |
| Script | `run-tunnel.ps1/.bat/.sh`: tìm `tools/cloudflared.exe` hoặc trong PATH (nếu thiếu `.ps1` tự tải bản chính thức từ GitHub Cloudflare) → chạy `cloudflared tunnel --protocol http2 --url http://localhost:8088` → bắt URL `https://*.trycloudflare.com` ghi vào `runtime/public-url.txt` và gọi `POST /api/v1/public/tunnel-url` cập nhật nóng cho backend → khi `Ctrl+C` tự xoá file và reset backend về IP LAN |
| `.gitignore` bổ sung | `runtime/`, `data/face/`, `.env`, `face-service/.venv/`, thư mục mô hình tải về nếu không nên commit |
| Thống kê GPS cho GV (R7.11) | màn phân bố `accuracy_m` và `distance_m` của buổi vừa rồi; mặc định `geo_max_accuracy_m` = 2×r, **không** tự đổi mặc định ngoài quy tắc này |

## 15. Rủi ro đã biết & điều kiện chặn (đọc trước khi bật tunnel)
**D15 hoãn bảo mật tới R9 — nhưng Quick Tunnel đưa app ra internet ngay từ R7.** URL ngẫu nhiên không phải cơ chế bảo mật: ai biết URL (bị chụp màn hình, lộ trong lớp) đều gọi được API. Trong khoảng R7→R9 các điểm sau **vẫn mở**:

| Tồn đọng (sửa ở R9) | Hậu quả nếu lộ URL |
|---|---|
| `app.jwt.secret` có **chuỗi hex mặc định ngay trong `application.properties`** (R9.1) | Giả mạo JWT, vào bất kỳ vai trò |
| DB `root` + mật khẩu mặc định `123456` trong code (ghi đè qua `DB_PASSWORD`), `useSSL=false` (R9.2) | Chỉ nguy hiểm nếu MySQL lộ ra ngoài loopback — **không** mở cổng 3306 |
| CORS `allowedOriginPatterns("*")` + `allowCredentials(true)`, WS `allowedOrigins` rộng (R9.3) | Trang bên thứ ba gọi API thay người dùng |
| WebSocket chưa kiểm quyền `SUBSCRIBE` (R9.4) | Nghe sự kiện kênh GV/SV khác |
| `keystore.p12`, mật khẩu `changeit/123456`, tài khoản mẫu trong repo (R9.5) | Lộ bí mật, đăng nhập bằng tài khoản mẫu |
| Chưa có header bảo mật / CSP, còn Swagger/actuator (R9.6) | Tăng bề mặt tấn công |

**Quy tắc vận hành (đã chốt 2026-10-27, §16 câu 7)**: trước khi R9 xong, URL tunnel chỉ dùng để **kiểm thử với người tin cậy**, không điểm danh/thi thật, **không đăng ký khuôn mặt thật** qua internet (A22). Đổi mật khẩu tài khoản mẫu và không để lộ URL trên màn chiếu khi chưa cần.

Rủi ro khác: (1) Quick Tunnel không cam kết uptime/đồng thời → cần phương án dự phòng khi thi (T10 quyết định số SV tối đa; nếu không đủ → tunnel có địa chỉ cố định hoặc server có IP công khai). (2) `face-service` tranh CPU với Spring/MySQL trên cùng máy. (3) Mất `FACE_DATA_KEY`/`.key` = mất toàn bộ mẫu mặt. (4) Tunnel/tắt máy GV giữa buổi → SV mất kết nối: R6 (outbox) là lớp giảm thiểu. (5) **Quick Tunnel đổi origin mỗi lần chạy** → `localStorage` là theo origin nên `deviceId`, `attemptToken` và outbox đáp án **không dùng được** ở URL mới: (a) tunnel đứt/đổi URL giữa giờ thi → SV vào lại bằng URL mới (B5), mất phần nháp chưa đồng bộ, `deviceId` mới: với `enforce=false` (mặc định) SV **vào lại được** sau B1 + quét mặt lại, gắn cờ + báo GV; chỉ SV đang miễn quét mới `DEVICE_MISMATCH` cần GV mở khoá (NEW-018); (b) mỗi buổi chạy tunnel mới → mọi SV sẽ là thiết bị mới → **đã xử lý bằng D20**: `NEW_DEVICE` chỉ là cờ thông tin, không bắt GV duyệt.

## 16. Câu hỏi mở & việc chờ chủ dự án
> **Cập nhật 2026-10-27**: chủ dự án đã chốt toàn bộ câu 1–8 bên dưới. Phần còn chờ chỉ là **số đo thật** (ngưỡng khuôn mặt ở R11.10, số SV tối đa của Quick Tunnel ở T10) — không còn quyết định thiết kế nào đang treo.
Từ phụ lục (agent hỏi cuối phase tương ứng):
1. ✅ **Đã chốt (2026-10-27)** — `match-threshold`: agent đặt **giá trị khởi đầu** theo tài liệu của mô hình được chọn (không tự bịa số), ghi `[ASSUMPTION]`; hiệu chỉnh với người thật ở R11.10 (LAN/localhost, tự nguyện) rồi ghi số đo thật vào `docs/09` §8.2.
2. ✅ **Đã chốt cách quyết (2026-10-27)** — số SV tối đa của Quick Tunnel: quyết định **sau T10**; nếu không đủ thì phương án khác (tunnel có địa chỉ cố định / server có IP công khai). Chưa đặt con số nào trước khi có số đo.
3. ✅ **Đã chốt (2026-10-27)** — phạm vi miễn quét mặc định: **`SESSION`/`EXAM`** (chỉ buổi/đề này); GV chọn `UNTIL_REMOVED` khi cần (A36).

Do agent phát hiện khi tài liệu hoá (chưa có trong phụ lục, đang chọn phương án an toàn — A13–A22):
4. ✅ **Đã chốt (2026-10-27) — bỏ hẳn cột `exam.allow_unlisted`** (A19): khớp họ tên + MSSV với danh sách là bắt buộc (B1), không còn chế độ SV ngoài danh sách; xoá khỏi entity/DTO/UI/`schema.sql` + `SchemaPatch` (R1.3).
5. ~~Đồng ý (consent) và lưu giữ dữ liệu khuôn mặt~~ ✅ **Đã chốt (2026-10-27, xác nhận lại cùng ngày)**: không làm thêm màn đồng ý / quy trình pháp lý riêng — ảnh khuôn mặt không ai xem được; cơ chế xoá duy nhất là **Reset ảnh** của GV.
6. ✅ **Đã chốt (2026-10-27) — vùng đệm GPS cho thi** (A13): `d ≤ r` → vào thi (`JOINED`); `r < d ≤ 2r` và `d > 2r` → `HOLD` cho GV quyết (*Cho phép vào / Từ chối*), **không tự từ chối**.
7. ✅ **Đã chốt (2026-10-27) — giữ nguyên** quy tắc "chưa dùng thật trước R9" (§15): URL tunnel chỉ để thử với người tin cậy, không điểm danh/thi thật, không đăng ký khuôn mặt thật qua internet.

8. ✅ **ĐÃ CHỐT (2026-10-28, D7/D20 cập nhật, A34–A35)**: bỏ hẳn nhánh `cross-session-enforce=true`, bỏ màn/API duyệt thiết bị (`DeviceApprovalList`, `/devices/**`), bỏ cột `approved` trong `student_device`. Khi SV dùng máy khác lần đầu chỉ báo thông tin `NEW_DEVICE` (“Thiết bị đã thay đổi so với lần đầu”) + WS `DEVICE_ALERT` + ghi lịch sử rà soát; vào lại thi từ thiết bị/URL mới được sau B1 + quét mặt lại. **Ngoại lệ duy nhất giữ lại**: SV đang được miễn quét mặt (`FACE_EXEMPT`) mà đổi thiết bị thì GV phải mở khoá.
9. ✅ **ĐÃ CHỐT (2026-10-28, D9 / B7 / R12, A38–A39)**: Lịch sử rà soát áp dụng cho **cả điểm danh và thi** (gồm cả `EXAM_RECHECK`, hiển thị ở màn chấm điểm trước khi *Chốt điểm* và trong ngăn kéo chi tiết SV mục **“Các bài thi”**). Khi giảng viên đánh dấu lớp **“Đã hoàn thành” (`COMPLETED`)**, màn rà soát **chỉ đọc, không ẩn đi** (để tra cứu khi SV thắc mắc/khiếu nại sau khi kết thúc học kỳ).

## 17. Quyết định thư viện / mô hình đã chọn (ADR bổ sung — cập nhật 2026-11-25)
| Hạng mục | Task | Trạng thái |
|---|---|---|
| Quét QR bằng webcam trên laptop | R3.6 | ✅ Đã làm — dùng `BarcodeDetector` native của trình duyệt kết hợp nhập mã phòng 6 số (không thêm thư viện JS nặng) |
| Mô hình phát hiện mặt + trích vector (ONNX) | R11.2 | ✅ Đã làm — OpenCV Haar Cascade (`alt2` + CLAHE) + ONNX Runtime CPU với `w600k_mbf.onnx` (512d, gitignore; fallback DCT+HOG 512d khi chưa có file `.onnx`) |
| `cloudflared` (Quick Tunnel) | R7.9 | ✅ Đã làm — đặt tại `tools/cloudflared.exe` (gitignore) hoặc PATH; `run-tunnel.ps1` tự tải nếu thiếu, chạy `--protocol http2` |
| Không thêm thư viện cho rate limit / `TxRetry` | R2.4, R4.6 | ✅ Đã làm (tự cài đặt gọn nhẹ bằng stdlib Java/Spring) |

## 18. Hiện trạng code đã xác minh & đóng (cập nhật 2026-11-25)
Bảng rà soát các tồn đọng từ 2026-10-27 — tất cả các mục thuộc R1–R8, R10–R12 và Đợt S đã hoàn tất (`✅`); chỉ giữ các mục thuộc cổng bảo mật `R9` (`🔒` chờ lệnh `"KÍCH HOẠT R9"`):

| # | Hiện trạng ban đầu (2026-10-27) | Trạng thái hiện tại (2026-11-25) | Task |
|---|---|---|---|
| 1 | `docs/09` mẫu cũ ghi cổng 8080 + ssl true | ✅ Đã đồng bộ cổng `8088`, SSL mặc định `false` | doc |
| 2 | DB mặc định `root`/`123456`; `SQL-NOTES` cũ ghi `1234566` | ✅ Đã đồng bộ `123456` trong tài liệu; tách user quyền tối thiểu hoãn tới R9.2 | 🔒 R9.2 |
| 3 | `app.jwt.secret` mặc định là chuỗi hex cố định trong `application.properties` | 🔒 Giữ cho môi trường demo local; bắt buộc biến môi trường ở R9.1 | 🔒 R9.1 |
| 4 | `app.join-by-code-enabled=false` | ✅ Đã bật `true` mặc định + bảng `active_join_code` + trang `/join` | ✅ R2.1–R2.2 |
| 5 | `app.rate-limit.public-per-minute=10` chưa được thực thi | ✅ Đã thực thi qua `RateLimitService` (khoá luỹ tiến 1/3/5/10 phút + `Retry-After`) | ✅ R2.4 |
| 6 | HikariCP 60, Tomcat 200 | ✅ Giữ ổn định kèm `AsyncAppender` log không chặn luồng Tomcat | ✅ R4.10 |
| 7 | `app.attendance.geo.max-accuracy-m=30` | ✅ Đã nâng mặc định `40` (= 2×20m) + gợi ý động 2×r trên UI + `/geo-stats` | ✅ R7.11 |
| 8 | Thiếu `essay-max-chars`, `heartbeat-grace-seconds`, `app.qr.*`, `app.face.*` | ✅ Đã bổ sung đầy đủ trong `AppProperties` & `application.properties` | ✅ N3, R4.9, R5.6 |
| 9 | `SchemaPatch` chung 1 `try/catch`, lệch package | ✅ Đã chuyển về `com.qrattend`, mỗi patch 1 `try/catch`, tự khởi tạo schema & sample-data khi DB trống | ✅ N1 |
| 10 | `ErrorCode` thiếu các mã Đợt R & Đợt S | ✅ Đã bổ sung đầy đủ kèm `errorId`, `hint`, `Retry-After` | ✅ N2, S6 |
| 11 | `getEffectivePublicBaseUrl()` fallback `http://localhost:5173` | ✅ Đã sửa thành chuỗi ưu tiên `PUBLIC_BASE_URL` → `runtime/public-url.txt` → `X-Forwarded-*` → LAN IP | ✅ R7.3, S1 |
| 12 | `WebSocketConfig` chưa heartbeat/`TaskScheduler`; chưa kiểm quyền `SUBSCRIBE` | ✅ Đã thêm `TaskScheduler` + heartbeat 25s (R7.5); phần phân quyền `SUBSCRIBE` & siết origin chờ R9.3–R9.4 | ✅ R7.5 / 🔒 R9.3–9.4 |
| 13 | `DataIntegrityViolationException` → 409; lỗi khoá → 500 | ✅ Đã xử lý idempotent ở `checkIn`/`joinExam` và `TxRetry` + `TransactionTemplate(REQUIRES_NEW)` → 503 `SERVER_BUSY` | ✅ R4.5–R4.6, S5 |
| 14 | `AttendanceCheckInService.checkIn` lộ MSSV khi lỗi, ghi đè `flags`, publish WS trong tx | ✅ Đã đổi sang `IDENTITY_MISMATCH` chung, cộng dồn `flags`, phát WS `AFTER_COMMIT` | ✅ R1.2, R1.4, R4.8 |
| 15 | Thiếu `@Version/@DynamicUpdate`, lost-update ở heartbeat, `endExam` chung tx | ✅ Đã thêm `@Version`, atomic `UPDATE`, tách `REQUIRES_NEW` từng bài khi `endExam` | ✅ R4.1–R4.3, R4.7 |
| 16 | `.gitignore` chỉ 4 dòng | ✅ Đã bổ sung `runtime/`, `data/face/`, `.env`, `face-service/.venv/`, `*.onnx`, `tools/cloudflared.exe`; dọn bí mật mẫu chờ R9.5 | ✅ N5 / 🔒 R9.5 |
| 17 | `docs/04` và các `docs/*.md` còn chi tiết cũ lệch code | ✅ Đã tổng rà và thay thế toàn bộ vào 2026-11-25 | ✅ doc |

## 19. Đợt S: Khắc phục lỗi thực chiến & Kiểm thử toàn diện (2026-10-29)
- **S5-backend (Transaction & Lock Integrity)**:
  - Khắc phục lỗi self-invocation trong Spring AOP: các hàm `joinExam`, `saveAnswer`, `submitExam` (ở `ExamAttemptService`) và `checkIn` (ở `AttendanceCheckInService`) gọi các phương thức nội bộ `do*Transactional` qua `this` bên trong lambda `TxRetry.execute(...)`.
  - Giải pháp áp dụng: Tiêm `PlatformTransactionManager`, sử dụng `new TransactionTemplate(transactionManager)` với cấu hình `PROPAGATION_REQUIRES_NEW` bao bọc lấy các thao tác DB bên trong mỗi vòng retry của `TxRetry`.
  - Kết quả: Đảm bảo mọi câu truy vấn `findByIdForUpdate` (sử dụng `LockModeType.PESSIMISTIC_WRITE`) luôn nằm trong một transaction Spring hợp lệ. Đáp án trắc nghiệm/tự luận được lưu bền vững vào bảng `attempt_answer`, tính nguyên tử và cơ chế khóa chống nộp/lưu đồng thời hoạt động chính xác.
  - Đã vượt qua 4 integration test bắt buộc: T1 (Lưu đáp án -> Nộp thành công, DB có bản ghi), T2 (Đúng 1 sai 1 = 5.00 điểm), T3 (Khóa chống ghi đáp án sau khi đã nộp), T4 (Rollback sạch khi có lỗi hệ thống).
- **S5-frontend (Nộp bài không kẹt)**:
  - Khắc phục việc xóa `timerInterval` / `heartbeatInterval` sớm ở `doSubmit`: duy trì timer và heartbeat hoạt động liên tục; chỉ dừng khi nhận HTTP 200 từ `POST /submit`.
  - Triển khai modal lỗi chặn màn hình (không đóng bằng ESC hoặc click nền), tích hợp cơ chế tự động thử lại luỹ tiến (2s, 4s, 8s, 16s...) tối đa 5 lần gửi kèm toàn bộ đáp án dự phòng (`allAnswers`).
  - Bổ sung nút sao chép thông tin lỗi kèm cơ chế fallback `execCommand('copy')` an toàn qua `utils/clipboard.ts`.
  - Cấu hình timeout riêng cho endpoint `submitExam` là 60s (tránh đứt mạng giả).
  - Vòng lặp heartbeat (5s) tự động phát hiện khi bài thi đã chuyển trạng thái `SUBMITTED` (do hết giờ hoặc ép nộp) và tự động chuyển màn hình sang "Đã nộp", thông báo rõ ràng cho thí sinh.
- **S6 (Thông báo lỗi chi tiết & truy vết)**:
  - Backend: `ApiError` bổ sung `errorId` (UUID 8 ký tự), `hint` (gợi ý hành động), `path`. `GlobalExceptionHandler` bắt ngoại lệ DB/Persistence/Transaction và gắn `errorId`, thông điệp phân biệt theo hành động (nộp bài, lưu đáp án, điểm danh, vào phòng), xử lý `HttpMessageNotReadable` (400), `MaxUploadSizeExceeded` (413).
  - Frontend: `frontend/src/utils/error.ts` triển khai `describeError(err, context)` phân tích chi tiết các tình huống lỗi mạng, timeout, 401, 403, 404, 409, 422, 429, 5xx kèm `hint` và `errorId` để người dùng/thí sinh biết nguyên nhân cụ thể và cách xử lý thay vì thông báo mơ hồ; đồng bộ danh mục mã lỗi tại `docs/04-api-design.md`.
- **S7 (Ép nộp: Thông báo minh bạch + Chuyển trang tự động)**:
  - Frontend (`ExamPublicFlow.vue`): Triển khai modal chặn không thể đóng (`:close-on-click-modal="false"`, `:close-on-press-escape="false"`, `:show-close="false"`) khi bài thi bị chấm dứt bởi 1 trong 4 lý do: `FORCED_BY_TEACHER` (Giám thị phòng thi ép nộp bài), `VIOLATION_LIMIT` (Hệ thống tự động ép nộp do vượt giới hạn vi phạm), `EXAM_ENDED` (Giảng viên kết thúc ca thi), `TIME_UP` (Hết thời gian làm bài).
  - Modal hiển thị thông tin chi tiết: Lý do kết thúc, Người thực hiện, Thời điểm ghi nhận, Trạng thái bài nộp (Đã lưu đầy đủ và nộp an toàn), kèm bộ đếm ngược 3 giây tự động chuyển sang màn hình hoàn thành/biên nhận hoặc nút "Xem biên nhận bài thi ngay".
  - Tích hợp đa kênh đảm bảo không bị bỏ sót: Kênh WebSocket STOMP (`/user/queue/exam` sự kiện `FORCE_SUBMIT`, `/topic/exam/{id}/monitor` sự kiện `EXAM_ENDED`), bộ đếm thời gian máy khách (`timeLeftSeconds === 0`), và vòng lặp heartbeat (5s phát hiện `status !== 'IN_PROGRESS'`). Không dùng `ElNotification` thoáng qua để tránh việc thí sinh bị điều hướng bất ngờ mà không hiểu lý do.
- **S4 (Tải lại trang không phạt oan & Không dùng unload)**:
  - Loại bỏ `PAGE_RELOAD` khỏi danh sách `HARD_VIOLATIONS` trong `ExamMonitoringService.java`, ghi nhận ở mức `INFO` và đặt cờ `counted = false`.
  - Trong `useExamGuard.ts`, loại bỏ hoàn toàn `unload` và `beforeunload` (tránh Permissions-Policy violation). Phát hiện reload bằng `performance.getEntriesByType('navigation')` kết hợp sự kiện `pagehide` lưu cờ `sessionStorage.qr_exam_unloading`.
- **S2 (Sao chép Clipboard vạn năng)**:
  - Tạo `frontend/src/utils/clipboard.ts` (`copyText`, `copyToClipboard`) tự động phát hiện `navigator.clipboard` (khi có Secure Context / HTTPS) và fallback sang phần tử `textarea` ẩn kết hợp `document.execCommand('copy')` khi chạy trên HTTP/LAN.
  - Tích hợp nút sao chép vào `QrCard.vue`, `ExamList.vue`, và `ExamRoom.vue`.
- **S1 (Độ tin cậy URL & Cảnh báo Insecure HTTP)**:
  - `AppProperties.java` xác định URL công khai theo thứ tự ưu tiên: biến môi trường `PUBLIC_BASE_URL` -> tệp `runtime/public-url.txt` -> header `X-Forwarded-Proto/Host` -> LAN IP.
  - `RotatingQrCard.vue` hiển thị banner cảnh báo `INSECURE_HTTP` khi origin không phải HTTPS/localhost, chặn hiển thị QR code trên HTTP (có nút mở tạm thời cho môi trường dev), hiển thị liên kết trực tiếp kèm nút sao chép. Cập nhật các script tunnel `run-tunnel.ps1/.bat/.sh`.
- **S3 (Đồng bộ giám sát thi & Báo lỗi thí sinh)**:
  - `ExamRealtimePublisher.java` phát sự kiện `EVENT` lên kênh `/topic/exam/{id}/monitor` cho mọi thao tác của thí sinh.
  - Bổ sung endpoint `POST /api/v1/public/attempts/me/client-error` để máy thí sinh gửi báo cáo lỗi frontend về máy chủ giám sát.
  - `ExamRoom.vue` nhận diện `EVENT`, thông báo khi có lỗi thí sinh, tự động tái đồng bộ snapshot khi kết nối WebSocket phục hồi và kích hoạt cơ chế polling 3 giây dự phòng sau 5 giây ngắt kết nối.
- **S8 (Hiển thị điểm chính xác & Can thiệp điểm trắc nghiệm)**:
  - Tạo `ScoreResolver.java` (`resolveDisplayScore`): chỉ trả điểm thi khi lượt thi ở trạng thái `SUBMITTED`, các trạng thái khác trả `null` thay vì 0.00. Thay thế logic `null -> 0` trong `ManagerService.java` và `ReportService.java`.
  - Cho phép giảng viên sửa điểm trắc nghiệm trong `ExamGradingService.java:gradeAnswer`, tính lại điểm tổng và ghi audit log `OVERRIDE_MCQ_SCORE`. Bổ sung endpoint `POST /api/v1/exams/{id}/regrade-mcq` để chấm lại hàng loạt khi sửa đáp án đúng của đề thi.
- **S13 (Khắc phục chuyển tab Lịch sử)**:
  - Trong `HistoryView.vue`: bổ sung `watch(viewMode, loadData)` để nạp lại dữ liệu ngay khi chuyển tab; sử dụng `currentRequestId` để bảo đảm chỉ áp dụng kết quả từ request mới nhất ("latest wins"); hiển thị skeleton loader trong khi chờ dữ liệu.
- **S11 & S12 (Quản lý Khóa sinh viên)**:
  - Thêm cột `cohort SMALLINT NULL` (1–99) trong bảng `student`, cập nhật `database/schema.sql`, `database/sample-data.sql`, và `SchemaPatch.java`.
  - Ánh xạ entity `Student.java` dùng kiểu `Short` để vượt qua Hibernate 6 Schema Validation, so sánh JPQL bằng `CAST(s.cohort AS integer)`.
  - Hỗ trợ nhập cột "Khóa" từ file Excel trong `ClassGroupService.java`. Bổ sung bộ lọc đa chiều (faceted filter) Khóa tại `Students.vue` và API `/students/filter-options`.
- **S10 (Quản lý môn học: Bộ lọc đa chiều Khoa - Tín chỉ)**:
  - Cập nhật `SubjectRepository.java`, `SubjectService.java`, và `CatalogFilterService.java` hỗ trợ tìm kiếm và tính toán facet theo Khoa và Số tín chỉ.
  - Bổ sung endpoint `GET /api/v1/subjects/filter-options` và tích hợp `useFacetFilters` vào `Subjects.vue` kèm nút "Xóa bộ lọc".
- **S9 (Bố cục Lớp dạy tinh gọn)**:
  - `ClassGroupDto.java` bổ sung danh sách môn học đang dạy (`subjects`).
  - `Classes.vue`: lược bỏ cột "Tên lớp", bổ sung cột "Môn học" hiển thị dạng thẻ kèm tooltip `+n môn` khi tràn; thu gọn cột thao tác còn 130px dùng icon và menu dropdown `el-dropdown` ("⋯"), loại bỏ triệt để thanh cuộn ngang ở độ phân giải 1024px và 1280px.

---

## 20. Đợt S - Phase 2 (P1–P5: Khắc phục triệt để lỗi vận hành thực tế)

Được triển khai và kiểm chứng toàn diện vào 2026-10-30 dựa trên phản hồi kiểm thử thực địa của giảng viên và sinh viên:

### P1. Cải tiến chức năng lấy vị trí GPS ở trang điểm danh và thi
- **Vấn đề**: Trước đây chức năng định vị chạy ngầm trong `onMounted`, không có nút bấm rõ ràng và thông báo trạng thái mơ hồ dẫn đến việc sinh viên bấm xác nhận khi chưa có toạ độ hoặc không biết thiết bị chưa bật GPS.
- **Giải pháp**:
  - `AttendanceJoin.vue`: Thêm thẻ `.geo-control-box` với trạng thái trực quan (Đang lấy / Đã xác định toạ độ kèm bán kính sai số ±X m / Lỗi bật định vị) và nút `[ 📍 Lấy vị trí GPS ]` / `[ Cập nhật lại GPS ]`.
  - `ExamPublicFlow.vue`: Thêm thẻ `.gps-status-card` với nút `[ 📍 Lấy vị trí GPS ngay ]` cùng thông điệp tiếng Việt hướng dẫn chi tiết theo từng mã lỗi Geolocation (`PERMISSION_DENIED`, `POSITION_UNAVAILABLE`, `TIMEOUT`).
  - Khi phòng yêu cầu GPS (`geoRequired`), nếu thí sinh chưa có toạ độ mà bấm Điểm danh/Vào thi, hệ thống sẽ bật hộp thoại xác nhận cảnh báo thí sinh trước khi chuyển vào trạng thái `HOLD`/`PENDING`.

### P2. Hỗ trợ động URL Cloudflare Tunnel HTTPS
- **Vấn đề**: Giảng viên chạy lệnh `cloudflared tunnel --url http://localhost:8088` sinh URL ngẫu nhiên (`https://...trycloudflare.com`), nhưng backend vẫn sinh mã QR và link dạng `http://<LAN-IP>:8088` khiến trình duyệt chặn truy cập camera/GPS do thiếu HTTPS.
- **Giải pháp**:
  - Backend `AppProperties.java`: Bổ sung cơ chế `setManualPublicUrl` ghi tức thì vào tệp `runtime/public-url.txt` và cập nhật cấu hình động; đồng thời tự động nhận diện và lưu lại URL từ header `X-Forwarded-Proto: https` + `X-Forwarded-Host: *.trycloudflare.com`.
  - Backend `PublicTimeController.java`: Thêm `GET /api/v1/public/config` (trả về URL công khai hiện tại, cờ `isHttps` và các cảnh báo) cùng `POST /api/v1/public/tunnel-url` (nhận URL tunnel do người dùng dán vào).
  - Frontend `RotatingQrCard.vue`: Bổ sung nút `🔗 Dán URL Cloudflare Tunnel (HTTPS)` trực tiếp trên banner cảnh báo và cạnh liên kết; mở hộp thoại `ElMessageBox.prompt` tự động điền `window.location.origin` (nếu đang duyệt trên tunnel), gọi API cập nhật URL và phát sự kiện `@refresh` để sinh lại mã QR tức thì sang URL HTTPS.

### P3. Chuyển tiếp cảnh báo của Giảng viên tới Thí sinh
- **Vấn đề**: Giảng viên gửi cảnh báo từ `ExamRoom` nhưng màn hình sinh viên không xuất hiện do composable `useExamSocket` đánh giá `examId` tĩnh tại thời điểm khởi tạo (`examInfo` lúc đó là `null` nên `examId = 0` và hủy kết nối STOMP).
- **Giải pháp**:
  - `useExamSocket.ts`: Hỗ trợ `DynamicValue<T>` (ref, computed, getter function) cho `examId` và `attemptToken`, cho phép nạp override trực tiếp trong hàm `connect(examId, token)`.
  - `ExamPublicFlow.vue`: Truyền getter động `examId: () => examInfo.value?.id || 0` và `attemptToken: () => activeAttemptToken.value || undefined`, kết nối socket ngay khi join/resume ca thi.
  - Dự phòng kênh đôi (Dual-Channel Redundancy): Trong `ExamAttemptService.java:heartbeat()`, bổ sung truy vấn tin nhắn chưa xác nhận `ExamMessageRepository.findByAttemptIdAndAckAtIsNullOrderByCreatedAtDesc()` và trả về trong trường `pendingMessage` của chu kỳ heartbeat 5 giây. Nếu WebSocket rớt do tunnel, thí sinh vẫn nhận được cảnh báo sau tối đa 5 giây và hiển thị modal cảnh báo bắt buộc xác nhận.

### P4. Cơ chế phản ứng ngầm (Silent Polling 3s)
- **Vấn đề**: Giảng viên phải tải lại trang (F5) thủ công để cập nhật danh sách thí sinh nộp bài, điểm danh và các vi phạm.
- **Giải pháp**:
  - `ExamRoom.vue`: Bổ sung `pollMonitoringSnapshot()` chạy ngầm mỗi 3 giây khi ca thi đang `RUNNING`, cập nhật danh sách thí sinh, vi phạm và sự kiện mới nhất mà không gây nhấp nháy giao diện hay tải lại toàn bộ trang.
  - `AttendanceSessionView.vue`: Bổ sung `pollRecordsBackground()` chạy ngầm mỗi 3 giây khi buổi điểm danh đang `OPEN`, cập nhật danh sách sinh viên đã điểm danh tức thì.

### P5. Biên nhận & Điểm số khi bị Ép nộp kèm Sao chép Di động
- **Vấn đề**: Khi bị ép nộp (`FORCED_BY_TEACHER`), sinh viên bị hiển thị mã giả `EX-COMPLEX` hoặc kẹt ở màn hình làm bài, không xem được điểm và nút sao chép mã biên nhận bị lỗi trên thiết bị di động.
- **Giải pháp**:
  - Backend `ExamAttemptService.java:heartbeat()`: Khi lượt thi chuyển trạng thái `SUBMITTED`, tự động nạp và trả về `lookupCode`, `totalScore`, `mcqScore`, `submitReason`, và `submittedAt`.
  - Frontend `ExamPublicFlow.vue`: Vòng lặp heartbeat phát hiện `status === 'SUBMITTED'` sẽ nạp thông tin biên nhận thực tế vào `submitResponse.value` và kích hoạt modal kết thúc ca thi. Khi bấm xem kết quả, chuyển thẳng sang bước `done` hiển thị đúng mã biên nhận và điểm thi.
  - Sửa lỗi nút sao chép: Mã biên nhận được cấp thuộc tính CSS `user-select: all; -webkit-user-select: all; cursor: pointer;`, bấm trực tiếp vào mã hoặc nút bấm đều gọi `copyToClipboard()` có fallback qua `textarea` ẩn và `document.execCommand('copy')`, bảo đảm hoạt động 100% trên mọi trình duyệt di động (iOS Safari, Android Chrome, WebView Zalo/Facebook).

---

## 21. Đợt hoàn thiện vận hành thực tế & Chuẩn hoá nghiệp vụ (2026-11-07 → 2026-11-25)

Tổng hợp các thay đổi kiến trúc & nghiệp vụ đã chốt và thay thế dứt điểm các hành vi cũ:

1. **Hạ tầng khởi chạy tự động, chống treo & Phiên đăng nhập chung (`2026-11-07` → `2026-11-14`)**:
   - **Tự khởi tạo DB (`SchemaPatch` + `DatabaseConfig`)**: Kết nối MySQL kèm `createDatabaseIfNotExist=true` (mật khẩu mặc định `123456`, cổng server `8088`). Nếu DB mới hoàn toàn (chưa có bảng `users`), ứng dụng tự thực thi `db/schema.sql`; nếu chưa có tài khoản `gv01`, tự nạp `db/sample-data.sql` trước khi chạy các khối vá cột idempotent và Hibernate `ddl-auto=validate`.
   - **Chống treo Server trên Windows**: Cấu hình `logback-spring.xml` với `AsyncAppender` (`neverBlock=true`) và tự tắt chế độ QuickEdit của cửa sổ CMD trong `run-local.bat`, loại bỏ triệt để hiện tượng đóng băng luồng Tomcat khi người dùng vô tình bôi đen cửa sổ console. In trực tiếp mã QR URL LAN ra cửa sổ CMD khi khởi động.
   - **Phiên đăng nhập JWT (`localStorage`)**: Lưu `token` và `user` trong `localStorage` (có fallback đọc `sessionStorage`) để chia sẻ phiên đăng nhập giữa nhiều tab trình duyệt; không redirect về `/login` khi người dùng truy cập các đường dẫn công khai (`/a/`, `/e/`, `/join`, `/j/`, `/result`, `/diag`).
   - **Cloudflare Quick Tunnel tự động**: `run-tunnel.ps1` ưu tiên `tools/cloudflared.exe` (tự tải từ GitHub Cloudflare nếu chưa có), chạy `tunnel --protocol http2 --url http://localhost:8088`, tự đẩy URL HTTPS vào `runtime/public-url.txt` + `POST /api/v1/public/tunnel-url`, và tự dọn dẹp trả về IP LAN khi dừng. Phía client (`client.ts`) nhận diện riêng lỗi cổng Cloudflare (`HTTP 502/504/530`) để hiển thị hướng dẫn thử lại rõ ràng.

2. **Nhận diện khuôn mặt thực tế & Xác thực lại tại Phòng chờ thi (`2026-11-07` → `2026-11-18`)**:
   - **Giao thức HTTP/1.1**: `FaceClient.java` ép `HttpClient.Version.HTTP_1_1` khi gọi `POST /embed-base64` tới Uvicorn FastAPI (`127.0.0.1:8099`), khắc phục triệt để lỗi Uvicorn từ chối header upgrade `h2c` của Java `HttpClient` mặc định.
   - **Độ chính xác & dự phòng**: Kết hợp phát hiện mặt đa tầng (Haar `alt2` + `CLAHE` + vùng trung tâm) với mô hình ONNX `w600k_mbf.onnx` (ngưỡng khớp `0.55`) hoặc fallback `DCT + HOG` 512 chiều; tách riêng trạng thái dịch vụ tạm ngưng (`UNAVAILABLE`) khỏi `FACE_MISSING`.
   - **Phòng chờ thi (`ExamPublicFlow.vue`)**: Cho phép thí sinh bị `HOLD` (do khuôn mặt chưa khớp/thiếu hoặc vị trí chưa đạt) chụp lại (`retake`) và gửi cập nhật khuôn mặt / toạ độ ngay tại phòng chờ mà không cần thoát ra vào lại.

3. **Chuẩn hoá Mã QR, Chế độ chiếu & Bộ lọc Điểm danh (`2026-11-14` → `2026-11-19`)**:
   - **1 URL QR HTTPS sạch duy nhất (`RotatingQrCard.vue`)**: Loại bỏ hoàn toàn các nút chuyển đổi chế độ thiết bị thủ công (`?device=mobile`) trên thẻ QR. Mã QR chỉ chứa duy nhất đường dẫn chuẩn (`https://<domain>/a/{token}` hoặc `/e/{joinToken}`); thiết bị quét tự động thích nghi giao diện dựa trên `User-Agent` và `useDeviceProfile`.
   - **Chế độ chiếu QR**: Bấm nút Chiếu trên `RotatingQrCard` tại buổi điểm danh phát sự kiện `@present` điều hướng sang màn hình trình chiếu chuyên dụng `/attendance/:id/present` (hoặc mở overlay toàn màn hình tại phòng thi).
   - **Tải lại trang điểm danh không lỗi**: Lưu `checkInTicket` (TTL ~3 phút) và trạng thái đã điểm danh ở client để khi sinh viên bấm tải lại trang (`F5`) không bị báo lỗi *"Mã QR đã chuyển lượt mới"*.
   - **Lọc đa chiều Điểm danh QR (`AttendanceList.vue`)**: Bổ sung bộ lọc liên kết 5 chiều **Môn học ↔ Học kỳ ↔ Khóa ↔ Lớp ↔ Buổi** qua `GET /api/v1/attendance/sessions/filter-options`.

4. **Soạn đề thi, Phòng giám sát & Chuyển giao Chốt điểm liền mạch (`2026-11-18` → `2026-11-19`)**:
   - **Hiển thị đầy đủ đáp án cho Giảng viên soạn đề (`ExamEditor.vue`)**: Bãi bỏ hoàn toàn cơ chế che giấu đáp án và đếm ngược 15 giây đối với Giảng viên chủ đề thi (`GET /exams/{id}/questions`, `saveQuestions`, `importQuestionsFromExcel` luôn trả `includeAnswers = true`). Khi mở đề hoặc nhập từ file Excel, mọi đáp án đúng được tích sẵn ngay lập tức; `answers_hidden` chỉ áp cho chế độ *Xem trước kiểu SV (`/preview`)*, còn API phía thí sinh tuyệt đối không bao giờ có trường đáp án.
   - **Kiểm tra câu hỏi tuần tự từ thấp đến cao (`1 → N`)**: Khi bấm Lưu đề thi, hệ thống kiểm tra lần lượt từ Câu 1 đến Câu N, tự cuộn đến và báo chính xác câu đầu tiên thiếu đáp án (ví dụ thiếu câu 3 và 6 thì báo câu 3 trước, sửa xong lưu lại mới báo câu 6); riêng câu tự luận (`ESSAY`) không bắt buộc có đáp án mẫu hay phương án chọn. Hỗ trợ đề thi kết hợp cả câu trắc nghiệm và tự luận.
   - **Khoá cố định bố cục Phòng thi (`ExamRoom.vue`)**: Bố cục `.cockpit-layout` giữ cố định 2 cột trên mọi mức zoom trình duyệt máy tính (bảng thí sinh bên trái cuộn ngang độc lập, cột `Nhật ký vi phạm & Hoạt động` rộng `340px` ghim `position: sticky; top: 20px` bên phải; chỉ xếp 1 cột trên màn hình điện thoại `≤ 640px`).
   - **Chuyển giao Chốt điểm bài thi liền mạch (`TeacherExamAttemptController` + `ExamGrading.vue`)**:
     - Khi bài thi đang `RUNNING` nhưng toàn bộ thí sinh đã nộp bài (`IN_PROGRESS = 0`), Giảng viên bấm **"Chốt điểm bài thi"** tại `ExamGrading.vue` sẽ được `TeacherExamAttemptController.finalizeExam` tự động gọi `examAttemptService.endExam` trong transaction độc lập để kết thúc ca thi trước rồi khoá điểm sang `FINALIZED` ngay lập tức (nếu còn thí sinh đang làm dở thì chặn `409 STATE_INVALID` yêu cầu kết thúc/ép nộp trước).
     - Đồng bộ nhãn trạng thái xuyên suốt `ExamList`, `ExamGrading`, `ExamRoom`, `ExamEditor`: phân biệt rõ **`Đã chốt điểm`** (`FINALIZED`, chưa công bố) và **`Đã hoàn thành`** (`FINALIZED` + `resultsReleased=true`); đề khác `DRAFT` hiển thị nút **`Xem đề`** và banner chỉ xem đúng theo từng trạng thái thực tế.






