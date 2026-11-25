# PROCESS — Kế Hoạch & Hướng Dẫn Triển Khai Chi Tiết Đợt R (QR Attend & Exam)

> **Tài liệu điều phối thực thi liên phiên (Cross-Session Implementation Blueprint)**
> Nguồn gốc: `AGENT_PROMPT.md` + `AGENT_PROMPT_PHU_LUC_R.md` + `ARCHITECTURE.md` (§9–§18) + `docs/01`–`docs/10`.
> Quy trình áp dụng: **`ba-intake` → `codebase-first` → `lean-flow` → `coding-standards` → `resilient-web-app` → `api-design` → `tdd-workflow` → `security-review` → `verification-loop`**.

---

## 0. HƯỚNG DẪN DÀNH CHO PHIÊN SAU (HANDOFF PROTOCOL)

Khi bắt đầu bất kỳ phiên làm việc mới nào, Agent **BẮT BUỘC** thực hiện theo thứ tự:
1. Đọc `process.md` (file này), `AGENT_PROMPT_PHU_LUC_R.md`, `ARCHITECTURE.md` (§9–§18) và 30 dòng đầu `CHANGELOG.md`.
2. Tìm trong **Mục 2 (Bảng Theo Dõi Tiến Độ)** và `docs/08-development-plan.md` task `R#.#` đầu tiên còn `[ ]`.
3. Tuân thủ **Quy tắc cứng** (`AGENT_PROMPT.md` §3 + ghi đè ở Phụ lục §1):
   - **SQL**: Chỉ sửa trực tiếp `database/schema.sql`, ghi `database/SQL-NOTES.md` và thêm khối vá tự động vào `SchemaPatch.java` (mỗi khối 1 `try/catch` riêng, kiểm tra qua `information_schema`). Giữ `ddl-auto=validate`. Cấm tạo file migration rời.
   - **Tài liệu sau mỗi task**: Tick `[x]` trong `process.md` và `docs/08-development-plan.md` → cập nhật `ARCHITECTURE.md` (đóng các dòng §18 tương ứng, thêm `NEW-xxx` nếu có) → thêm 1 dòng đầu `CHANGELOG.md` → commit theo chuẩn Conventional Commits (`feat(...)`, `fix(...)`, `docs(...)`).
   - **KHÔNG LÀM R9 (GO-LIVE GATE)** cho tới khi chủ dự án gõ đúng cụm từ: `"KÍCH HOẠT R9"`.

---

## 1. PHÂN TÍCH BA-INTAKE (BƯỚC 1–6)

### 1.1 Mục tiêu thật & Bối cảnh
- **Mục tiêu thật**: Nâng cấp hệ thống điểm danh QR & thi trực tuyến từ bản chạy LAN demo lên bản chịu tải cao (200–300 SV đồng thời không deadlock, không mất bài khi rớt mạng), chống gian lận đa lớp (khớp MSSV + Họ tên chuẩn hoá B1, gắn thiết bị B3/D7, vùng đệm GPS 2×r, QR xoay HMAC cho điểm danh, mã phòng 6 số toàn cục B4, xác minh khuôn mặt tự động ẩn danh B6 bằng Python `face-service`) và sẵn sàng chạy qua **Cloudflare Quick Tunnel** (1 origin duy nhất trên cổng `8088`).
- **Loại yêu cầu**: Hệ thống tính năng lớn đa tầng (Database + Backend Concurrency/Security + Python Microservice + Vue 3 SPA Mobile/Desktop Responsive + Load/Integration Testing).
- **Bối cảnh & Trạng thái (cập nhật 2026-11-25)**: Toàn bộ Phase 0 → Phase 11.5, **Đợt R (`R1–R8`, `R10–R12`)**, **Đợt S** và **đợt hoàn thiện vận hành thực tế tháng 11/2026** đã triển khai hoàn tất (`COMPLETED`). Tài liệu kiến trúc (`ARCHITECTURE.md` §1–§21, `CHANGELOG.md`, `docs/01`–`09`) đã được đồng bộ 100% với code hiện tại. Riêng **`R9` (Go-live Security Gate)** vẫn giữ khoá `🔒` cho tới khi chủ dự án gõ `"KÍCH HOẠT R9"`.

### 1.2 Yêu cầu tường minh (R) & Yêu cầu ngầm (N)
- **R1 (Định danh & Sức chứa - B1, B2, B3, R1.1–R1.7)**:
  - Chuẩn hoá họ tên (`NameNormalizer`: NFC → trim → gộp khoảng trắng → lower → bỏ dấu NFD → `đ→d`).
  - Check-in & Join Exam bắt buộc gửi `fullName` + `studentCode` khớp danh sách lớp; sai trả `422 IDENTITY_MISMATCH` với thông báo chung, không lộ MSSV tồn tại hay không.
  - Bỏ hẳn cột `exam.allow_unlisted` khỏi Entity/DTO/UI/`schema.sql`/`SchemaPatch`.
  - Cộng dồn cờ `flags` khi nâng cấp trạng thái; phát hiện khác thiết bị trong cùng buổi (`409 DEVICE_MISMATCH` + cờ `DEVICE_CONFLICT` + WS `DEVICE_ALERT`).
  - Sức chứa ≤ sĩ số; xoá SV khỏi lớp giữa buổi (chưa `FINALIZED`) → gắn cờ `NOT_IN_ROSTER` + WS `ROSTER_CHANGED`.
  - Vùng đệm GPS: `d ≤ r` → đạt (`PRESENT/LATE` hoặc `JOINED`); `r < d ≤ 2r` → `PENDING` (thi: `HOLD`) + `OUT_OF_RANGE_NEAR`; `d > 2r` → `UNEXCUSED` (thi: `HOLD`) + `OUT_OF_RANGE`.
- **R2 (Vào phòng: QR xoay + Mã 6 số + Rate Limit - B4, D2, D3, R2.1–R2.6)**:
  - Bật `app.join-by-code-enabled=true`; trang `/join` (2 tab) và `/j/:code`; API `POST /api/v1/public/join/resolve`.
  - Bảng `active_join_code` bảo đảm mã 6 số duy nhất toàn hệ thống bằng PK insert retry (`SecureRandom`, không `existsBy` trước `save`).
  - Cột `room_label`, `allow_manual_code` cho cả buổi điểm danh và đề thi.
  - Rate limit thật (`RateLimitService` in-memory `ConcurrentHashMap`) theo `clientIp` + `code`/token, trả `429` + `Retry-After`, khoá luỹ tiến `1/3/5/10` phút.
  - QR xoay HMAC cho điểm danh (`qr_rotate_seconds` mặc định 30s, `0` = cố định), cấp `checkInTicket` (~3 phút) và `captureNonce` (1 lần, ~5 phút). Đề thi giữ `join_token` cố định.
- **R3 (Thích nghi thiết bị SV - R3.1–R3.7)**:
  - Composable `useDeviceProfile` + `DeviceGate.vue` chặn HTTP thường, trình duyệt nhúng (Zalo/FB/Messenger/TikTok...), từ chối quyền GPS/Camera kèm hướng dẫn theo OS.
  - Server tự phân loại `device_class` (`phone/tablet/desktop`) từ `User-Agent`, lưu DB; áp dụng `desktop_policy` (`PENDING | RELAXED | BLOCK`).
  - iPhone Safari không có Fullscreen API → miễn fullscreen, dùng `visibilitychange/blur` + Wake Lock API.
  - Responsive 1 cột `<640px`, 2 cột `≥1024px`, vùng bấm `≥44px`, bỏ `user-scalable=no`. Hỗ trợ quét QR bằng webcam trên laptop (`BarcodeDetector` + fallback nhẹ).
- **R4 (Đồng thời & Chống Deadlock Backend - R4.1–R4.10)**:
  - Thứ tự khoá bất biến: **`exam → attempt → answer`**.
  - Thêm `@Version Long version` + `@DynamicUpdate` cho `ExamAttempt`, `AttendanceRecord`.
  - Đổi `heartbeat`, `violation_count`, `checkMissedHeartbeats` sang câu lệnh `UPDATE` nguyên tử có điều kiện `WHERE status IN ('JOINED','IN_PROGRESS')`.
  - `saveAnswer` và `submitExam` khoá dòng `ExamAttempt` (`PESSIMISTIC_WRITE`), dùng `INSERT ... ON DUPLICATE KEY UPDATE` cho `attempt_answer`.
  - `getAttemptInfo` khoá attempt khi chuyển `JOINED → IN_PROGRESS` và xáo câu đúng 1 lần.
  - Bắt `DataIntegrityViolationException` trong `checkIn`/`joinExam` để trả về bản ghi hiện có (idempotent).
  - `TxRetry` thử lại tối đa 3 lần (backoff 10–50ms) khi gặp lỗi khoá/deadlock, hết lượt trả `503 SERVER_BUSY` + `Retry-After: 1`.
  - `endExam` và scheduler hết giờ tách mỗi bài thành 1 transaction `REQUIRES_NEW` theo thứ tự `attemptId` tăng dần.
  - Đẩy toàn bộ gửi WebSocket ra sau khi commit (`@TransactionalEventListener(phase = AFTER_COMMIT)`).
- **R5 (Luồng thi nghiệp vụ - B5, R5.1–R5.6)**:
  - Đổi thứ tự `joinExam`: kiểm tra lượt thi đã tồn tại trước `late_join_minutes` (vào lại bài đang `IN_PROGRESS` được cấp token mới, không bị chặn muộn).
  - Luồng xin mở khoá thiết bị `DEVICE_MISMATCH` (`POST /public/attempts/me/device-unlock-request` → GV duyệt → `audit_log` `[NEW-018]`).
  - Lưu `first_join_ip`, `first_join_ua`; tăng độ dài/entropy `lookup_code` lên ≥ 40 bit (`CHAR(8)` base32 đạt 40 bit, nâng lên `CHAR(10)`/`CHAR(12)` để dư an toàn); ngưỡng `heartbeat-grace-seconds=45` ghi sự kiện `NETWORK` (`counted=0`).
- **R6 (Lưu nháp Outbox & Chống mất dữ liệu - R6.1–R6.7)**:
  - Lưu phiên thi ở `localStorage` (`qae:attempt:{examId}`) thay vì `sessionStorage`.
  - Outbox đáp án `qae:draft:{attemptId}` kèm `clientSeq` tăng đơn điệu từng câu; cột `attempt_answer.client_seq` chặn gói tin cũ ghi đè gói tin mới (`stale: true`).
  - Flush tự động khi `online`, `visibilitychange`, `pagehide`, `beforeunload` (`fetch keepalive`), mỗi 10s, trước khi đổi câu/nộp bài; nộp bài cho phép gửi kèm toàn bộ `answers[]` trong body để server upsert + chấm trong cùng 1 transaction.
- **R11 (Xác minh khuôn mặt ẩn danh - B6, D5, D7, R11.1–R11.13)**:
  - Mã hoá AES-GCM cho ảnh đăng ký (`data/face/*.enc`) và vector (`face_profile.template_enc`); **tuyệt đối không có API/DTO/Export nào trả ảnh hay vector**.
  - Dịch vụ `face-service/` (Python FastAPI + ONNX Runtime CPU trên `127.0.0.1:8099`) kèm chế độ graceful degradation (`UNAVAILABLE` → vẫn nhận điểm danh/thi với `FACE_MISSING`).
  - Bảng `student_device` gắn thiết bị xuyên buổi theo D20 (bỏ nhánh duyệt thiết bị, chỉ gắn cờ thông tin `NEW_DEVICE` trừ ngoại lệ SV đang `FACE_EXEMPT`).
  - Màn quản lý Khuôn mặt cho GV (`/face` + thao tác tại bảng live): xem trạng thái, duyệt thủ công `FACE_MISSING/FACE_FAILED`, Reset ảnh, Miễn quét (`SESSION/EXAM/UNTIL_REMOVED`).
- **R7 (Chạy thật qua Cloudflare Quick Tunnel - R7.1–R7.11)**:
  - `application-tunnel.properties`, `ClientIpResolver` chỉ tin `CF-Connecting-IP` từ loopback, `getEffectivePublicBaseUrl()` suy từ header request GV và chặn `localhost` QR.
  - Phục vụ 1 origin duy nhất (SPA + `/api` + `/ws`), cache headers chuẩn, STOMP heartbeat ≤ 25s + `TaskScheduler`, `/public/health`, `/public/diagnostics`, trang `/diag`, đồng hồ `useServerClock`, script `run-tunnel.bat/.sh`, thống kê GPS `geo-stats` và gợi ý `2×r`.
- **R8 & R10 (Kiểm thử đồng thời/tải & Tổng rà tài liệu)**:
  - Bộ test tích hợp & đồng thời T1–T18, cập nhật báo cáo vào `docs/09-run-and-test.md` và đóng bảng `ARCHITECTURE.md` §18.
- **Yêu cầu ngầm (N1–N5)**:
  - `N1`: Tách `SchemaPatch` (sửa sai lệch `package com.qrattend.catalog` thành `com.qrattend`, thêm `tableExists`, `indexExists`, `columnExists`, mỗi lệnh DDL bọc trong `try/catch` độc lập).
  - `N2`: Bổ sung đầy đủ `ErrorCode` (`IDENTITY_MISMATCH`, `JOIN_CODE_INVALID`, `SERVER_BUSY`, `FACE_BUSY`, `FACE_UNAVAILABLE`, `DEVICE_NOT_ALLOWED`) và hỗ trợ header `Retry-After` trong `GlobalExceptionHandler`.
  - `N3`: Mở rộng `AppProperties` chứa toàn bộ cấu hình mới của Đợt R.
  - `N4`: Xây dựng helper kiểm thử đồng thời dùng chung cho R4 và R8.
  - `N5`: Cập nhật `.gitignore` chặn `runtime/`, `data/face/`, `.env`, `face-service/.venv/`, `*.onnx`.

---

## 2. BẢNG THEO DÕI TIẾN ĐỘ & GÁN SKILL (TASK MATRIX)

| Mã Task | Mô tả ngắn | Skill chủ đạo | Phụ thuộc | Trạng thái |
|---|---|---|---|---|
| **N1–N3, N5** | Nền tảng: `SchemaPatch`, `ErrorCode` + `Retry-After`, `AppProperties`, `.gitignore` | `codebase-first`, `lean-flow` | — | [x] Hoàn thành & xác minh |
| **R1.1** | `common/NameNormalizer` + `NameNormalizerTest` (≥ 12 ca) | `tdd-workflow`, `coding-standards` | — | [x] Hoàn thành & pass test |
| **R1.2** | `AttendanceCheckInService.checkIn` bắt buộc `fullName` khớp B1 (`IDENTITY_MISMATCH`) | `security-review`, `api-design` | R1.1, N2 | [x] Hoàn thành |
| **R1.3** | `ExamAttemptService.joinExam` áp B1 + xoá bỏ `exam.allow_unlisted` toàn hệ thống | `codebase-first`, `security-review` | R1.1, N1 | [x] Hoàn thành |
| **R1.4** | Cờ `flags` cộng dồn + khác thiết bị trong buổi (`409 DEVICE_MISMATCH`, `DEVICE_CONFLICT`, WS) | `resilient-web-app` | R1.2, N1 | [x] Hoàn thành |
| **R1.5** | Bất biến sức chứa B2 + hook xoá SV khỏi lớp gắn cờ `NOT_IN_ROSTER` + WS `ROSTER_CHANGED` | `resilient-web-app` | R1.2 | [x] Hoàn thành |
| **R1.6** | Vùng đệm GPS `GeoService` (`OUT_OF_RANGE_NEAR` cho `r < d ≤ 2r`) + `GeoServiceTest` + UI | `tdd-workflow`, `coding-standards` | R1.2, R1.3 | [x] Hoàn thành & pass test |
| **R1.7** | Frontend điểm danh/thi: 2 ô bắt buộc, trim, `autocomplete="off"`, bỏ tự điền tên | `FE-impeccable`, `security-review` | R1.2, R1.3 | [x] Hoàn thành |
| **R2.1–R2.3** | Bảng `active_join_code`, `JoinCodeService`, `room_label`, `allow_manual_code`, `/join`, `/j/:code` | `resilient-web-app`, `api-design` | R1 | [x] Hoàn thành |
| **R2.4** | `ClientIpResolver` (bản nền) + `RateLimitService` (429 + khoá luỹ tiến 1/3/5/10 phút) | `resilient-web-app`, `security-review` | N2, N3 | [x] Hoàn thành |
| **R2.5–R2.6** | `RotatingQrService` (HMAC slice + `checkInTicket` + `captureNonce`) + UI `RotatingQrCard` | `security-review`, `FE-impeccable` | R2.1–R2.4 | [x] Hoàn thành & pass test |
| **R3.1–R3.7** | `useDeviceProfile`, `UserAgentClassifier`, `DeviceGate.vue`, `desktop_policy`, iOS fullscreen, webcam QR, responsive | `FE-impeccable`, `coding-standards` | R2 | [x] Hoàn thành |
| **R4.1–R4.10** | `@Version`, atomic UPDATE, `PESSIMISTIC_WRITE` + upsert answer, idempotent catch, `TxRetry`, `REQUIRES_NEW` endExam, `AFTER_COMMIT` WS | `resilient-web-app`, `tdd-workflow` | R1–R3 | [x] Hoàn thành |
| **R5.1–R5.6** | Thứ tự B5 `joinExam`, xin mở khoá thiết bị `[NEW-018]`, `first_join_ip/ua`, `lookup_code` entropy, `heartbeat-grace` 45s | `resilient-web-app`, `security-review` | R4 | [x] Hoàn thành |
| **R6.1–R6.7** | `localStorage` attempt, `useAnswerOutbox` + `client_seq`, flush keepalive, gộp draft, nộp kèm `answers[]` | `resilient-web-app`, `FE-impeccable` | R4, R5 | [x] Hoàn thành |
| **R11.1–R11.13**| Khuôn mặt AES-GCM, `face-service` Python, `student_device` (D7), UI chụp 3 khung, màn GV `/face`, xuất báo cáo R1/R3 | `security-review`, `resilient-web-app`, `FE-impeccable` | R1–R6 | [x] Hoàn thành & pass test |
| **R12.1–R12.3**| Lịch sử rà soát B7 cho cả Điểm danh & Thi; màn rà soát lớp `COMPLETED` mở chế độ chỉ đọc | `codebase-first`, `api-design`, `FE-impeccable` | R11 | [x] Hoàn thành & xác minh |
| **R7.1–R7.11** | Profile `tunnel`, `ClientIpResolver` loopback, chặn QR localhost, SPA cache, WS heartbeat, `/health`, `/diag`, `useServerClock`, `run-tunnel.*`, `geo-stats` | `resilient-web-app`, `security-review` | R11 | [x] Hoàn thành |
| **R8 & R10** | Kiểm thử T1–T18, rà soát đóng bảng `ARCHITECTURE.md` §18, hoàn thiện tài liệu | `verification-loop`, `tdd-workflow` | R1–R7, R11 | [x] Hoàn thành (Unit test 26/26 pass, Vite build pass) |
| **BA-T1..T5** | 4 Tính năng Giảng viên thực chiến (`NEW-019`..`NEW-022`) theo phân tích `BAanalyst.md` | `ba-intake`, `FE-impeccable`, `verification-loop` | R1–R12 | [x] Hoàn thành & xác minh |
| **Phase S & M11 (11/2026)** | Lọc chéo 4 màn hình, bootstrap DB 1-click, `face-service` HTTP/1.1 + CLAHE, QR HTTPS sạch 1 link, `ExamEditor` luôn hiện đáp án + kiểm tra tuần tự 1→N, khoá sidebar `ExamRoom`, tự kết thúc đề khi `Chốt điểm` | `codebase-first`, `lean-flow`, `verification-loop` | Đợt R | [x] Hoàn thành & đồng bộ tài liệu (2026-11-25) |

---

## 3. HƯỚNG DẪN KỸ THUẬT CHI TIẾT TỪNG PHASE (STEP-BY-STEP CODE GUIDE)

### PHASE NỀN TẢNG & R1 — Định danh, Sức chứa & Vùng đệm GPS
1. **`SchemaPatch.java` (N1)**:
   - Chuyển khai báo package ở dòng 1 từ `package com.qrattend.catalog;` về đúng `package com.qrattend;`.
   - Bổ sung helper `tableExists(jdbc, table)`, `columnExists(jdbc, table, col)`, `indexExists(jdbc, table, index)` và `runPatch(String name, Runnable action)` bọc `try/catch` riêng từng bước để một lệnh DDL lỗi không làm dừng các lệnh sau.
   - Thêm đầy đủ các bản vá DB của Đợt R (đồng bộ với `database/schema.sql` và `database/SQL-NOTES.md`):
     - `attendance_session`: thêm `qr_rotate_seconds INT NOT NULL DEFAULT 30`, `allow_manual_code TINYINT(1) NOT NULL DEFAULT 1`, `room_label VARCHAR(80) NULL`, `desktop_policy VARCHAR(10) NOT NULL DEFAULT 'PENDING'`.
     - `exam`: thêm `allow_manual_code TINYINT(1) NOT NULL DEFAULT 1`, `room_label VARCHAR(80) NULL`, `desktop_policy VARCHAR(10) NOT NULL DEFAULT 'PENDING'`, `face_recheck_count TINYINT NOT NULL DEFAULT 0`; **xoá cột `allow_unlisted`** nếu tồn tại (`ALTER TABLE exam DROP COLUMN allow_unlisted`).
     - `attendance_record`: nới `flags VARCHAR(160) NULL`, thêm `device_class VARCHAR(10) NULL`, `face_status VARCHAR(16) NULL`, `face_score DECIMAL(5,4) NULL`, `version BIGINT NOT NULL DEFAULT 0`.
     - `exam_attempt`: thêm `device_class VARCHAR(10) NULL`, `first_join_ip VARCHAR(45) NULL`, `first_join_ua VARCHAR(255) NULL`, `face_status VARCHAR(16) NULL`, `face_score DECIMAL(5,4) NULL`, `version BIGINT NOT NULL DEFAULT 0`.
     - `attempt_answer`: thêm `client_seq BIGINT NOT NULL DEFAULT 0`.
     - Tạo các bảng mới nếu chưa có: `active_join_code`, `student_device`, `face_profile`, `face_check`, `face_exemption`.
2. **`NameNormalizer.java` (R1.1)**:
   - Đặt tại `com.qrattend.common.NameNormalizer`.
   - `normalize(String input)`: nếu `null` trả `""`; `Normalizer.normalize(s, Form.NFC)` → `trim()` → `.replaceAll("[\\s\\u00A0]+", " ")` → `.toLowerCase(Locale.ROOT)` → `Normalizer.normalize(..., Form.NFD).replaceAll("\\p{M}+", "")` → `.replace('đ', 'd')`.
   - `matches(String a, String b)`: cả hai sau `normalize` đều không rỗng và `.equals(...)`.
3. **`AttendanceCheckInService` & `ExamAttemptService` (R1.2, R1.3, R1.4, R1.5)**:
   - Sửa `CheckInRequest` và `JoinExamRequest`: `@NotBlank String fullName`.
   - Khi kiểm tra roster: tìm `Student` theo `studentCode` thuộc lớp học phần **VÀ** `NameNormalizer.matches(student.getFullName(), request.getFullName())`. Nếu không thoả: ném `new AppException(ErrorCode.IDENTITY_MISMATCH)` ("Thông tin không khớp danh sách lớp. Hãy kiểm tra lại MSSV và họ tên.") — tuyệt đối không ghép `studentCode` vào thông báo lỗi.
   - Cộng dồn cờ `flags` bằng `LinkedHashSet<String>` (tách chuỗi cũ theo dấu phẩy + thêm cờ mới).
   - Trong cùng buổi điểm danh: nếu đã có bản ghi của `studentCode` với `deviceId` khác rỗng và khác `request.getDeviceId()` → gắn thêm cờ `DEVICE_CONFLICT` vào bản ghi hiện có, phát sự kiện WS `DEVICE_ALERT`, và ném `409 DEVICE_MISMATCH`.
   - Khi xoá SV khỏi lớp (`ClassGroupService` / `ClassStudentRepository`): tìm các bản ghi điểm danh của SV đó ở các buổi chưa `FINALIZED`, gắn cờ `NOT_IN_ROSTER` và phát WS `ROSTER_CHANGED`.
4. **`GeoService` (R1.6)**:
   - Thêm `OUT_OF_RANGE_NEAR` vào `enum LocationStatus`.
   - Nếu `distance <= radiusM` → `OK`; nếu `distance <= 2 * radiusM` → `OUT_OF_RANGE_NEAR` (flag `"OUT_OF_RANGE_NEAR"`); nếu `distance > 2 * radiusM` → `OUT_OF_RANGE` (flag `"OUT_OF_RANGE"`).
   - Ở `AttendanceCheckInService`: `OUT_OF_RANGE_NEAR` đặt `status = "PENDING"`, nâng cấp được khi điểm danh lại với `OK`. Ở `ExamAttemptService`: `OUT_OF_RANGE_NEAR` và `OUT_OF_RANGE` đều đặt `status = "HOLD"` kèm `geoFlag` tương ứng (không tự `DENIED`).

### PHASE R2 — Mã Phòng 6 Số, QR Xoay & Rate Limit
1. **`ClientIpResolver` & `RateLimitService` (R2.4, R7.2)**:
   - `ClientIpResolver`: kiểm tra kết nối trực tiếp (`request.getRemoteAddr()`) có thuộc loopback (`127.0.0.1`, `::1`, `0:0:0:0:0:0:0:1`) không; chỉ khi từ loopback mới đọc `CF-Connecting-IP` (hoặc `X-Forwarded-For` đầu tiên), ngược lại trả `request.getRemoteAddr()`.
   - `RateLimitService`: dùng `ConcurrentHashMap<String, Bucket>` kiểm tra giới hạn theo IP và theo mã/token. Khi vượt ngưỡng hoặc nhập sai quá `joinFailPerMinute` (10 lần/phút) → khoá luỹ tiến `1, 3, 5, 10` phút, ném `AppException(ErrorCode.RATE_LIMITED)` kèm `extra.put("retryAfterSeconds", sec)` để `GlobalExceptionHandler` gắn header `Retry-After`.
2. **`JoinCodeService` (R2.2)**:
   - Quản lý bảng `active_join_code(code, kind, ref_id, created_at)`.
   - Khi mở buổi (`DRAFT → OPEN`) hoặc xuất bản đề (`publish`): sinh mã 6 chữ số bằng `SecureRandom`, thực hiện `INSERT` trực tiếp (hoặc qua `JdbcTemplate`), nếu trùng PK thì thử lại tối đa 20 lần. Khi đóng/kết thúc/xoá/unpublish thì xoá khỏi `active_join_code`. Lúc khởi động chạy dọn các dòng mồ côi.
3. **`RotatingQrService` & Public Join API (R2.1, R2.5, R2.6)**:
   - Token xoay điểm danh: `{sessionId}.{slice}.{mac}` (khi `qr_rotate_seconds > 0`). Chấp nhận `slice` hiện tại, `slice - 1`, và cộng thêm `graceSeconds` (5s). Nếu `qr_rotate_seconds == 0` thì dùng `session.getQrToken()` tĩnh như cũ.
   - `GET /api/v1/public/attendance/{token}` trả thêm `checkInTicket` (HMAC ký `sessionId + exp`, TTL 180s) và `captureNonce` (UUID lưu in-memory TTL 300s, dùng 1 lần). Khi `POST .../check-in`, nếu token trên URL vừa hết hạn xoay nhưng `checkInTicket` còn hạn thì vẫn cho phép!
   - `POST /api/v1/public/join/resolve {code}`: tra `active_join_code`, kiểm tra `allow_manual_code == true` và trạng thái đang mở, trả `{kind, token, title, subject, className, roomLabel, status}` (với điểm danh xoay, `token` là token của slice hiện tại).

### PHASE R3 — Thích Nghi Thiết Bị (Laptop / Android / iPhone)
1. **Backend `UserAgentClassifier` & `desktop_policy` (R3.1, R3.3)**:
   - Phân tích `User-Agent` phía server thành `phone`, `tablet`, hoặc `desktop`, lưu vào cột `device_class`.
   - Nếu `device_class == "desktop"`:
     - `desktop_policy == "BLOCK"` → ném `403 DEVICE_NOT_ALLOWED` ("Buổi này yêu cầu dùng điện thoại.").
     - `desktop_policy == "RELAXED"` → nới `maxAccuracyM = Math.max(maxAccuracyM, 150)`.
     - `desktop_policy == "PENDING"` → nếu kết quả GPS là `OK` vẫn giữ hoặc chuyển chờ xác nhận theo cấu hình, còn nếu thiếu/sai số lớn thì về `PENDING`/`HOLD`.
2. **Frontend `useDeviceProfile`, `DeviceGate.vue`, Responsive & Webcam QR (R3.1–R3.6)**:
   - Phát hiện `inAppBrowser` (Zalo, FBAN, FBAV, Messenger, Instagram, TikTok, Line), `!window.isSecureContext`, quyền Geolocation/Camera bị `denied`. Hiển thị màn hướng dẫn chi tiết theo OS và nút `Sao chép link` / `Mở bằng Chrome (intent://)`.
   - Trên iOS/iPadOS không hỗ trợ Fullscreen API: ẩn yêu cầu fullscreen và không tính lỗi `FULLSCREEN_EXIT`. Bổ sung `navigator.wakeLock.request('screen')`.
   - Sửa `frontend/index.html` bỏ `maximum-scale=1.0, user-scalable=no`.

### PHASE R4 & R5 — Đồng Thời, Chống Deadlock & Luồng Thi B5
1. **Khoá & Transaction (R4.1–R4.9)**:
   - Thêm `@Version private Long version;` và `@DynamicUpdate` vào `ExamAttempt` và `AttendanceRecord`.
   - Trong `ExamAttemptRepository`: thêm `@Lock(LockModeType.PESSIMISTIC_WRITE) @Query("SELECT a FROM ExamAttempt a WHERE a.id = :id") Optional<ExamAttempt> findByIdForUpdate(@Param("id") Long id);` và các câu `@Modifying @Query` nguyên tử cho `heartbeat`, `incrementViolationCount`, `markOfflineIfHeartbeatBefore`.
   - Trong `AttemptAnswerRepository` (hoặc `JdbcTemplate`): thực hiện `INSERT INTO attempt_answer (attempt_id, question_id, selected_option_ids, essay_text, answered_at, client_seq) VALUES (?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE selected_option_ids = IF(client_seq < VALUES(client_seq), VALUES(selected_option_ids), selected_option_ids), essay_text = IF(client_seq < VALUES(client_seq), VALUES(essay_text), essay_text), answered_at = IF(client_seq < VALUES(client_seq), VALUES(answered_at), answered_at), client_seq = IF(client_seq < VALUES(client_seq), VALUES(client_seq), client_seq)`.
   - Tạo `TxRetry.execute(...)` bọc retry 3 lần (10–50ms) cho lỗi deadlock/lock timeout; cập nhật `GlobalExceptionHandler` trả `503 SERVER_BUSY` + `Retry-After: 1` cho lỗi lock và `409 CONFLICT` cho `OptimisticLockingFailureException`.
   - Tách `ExamAttemptTxHelper` (`@Transactional(propagation = Propagation.REQUIRES_NEW)`) để `endExam` và `ExamAttemptScheduler` nộp từng bài độc lập theo `attemptId` tăng dần.
   - Đổi `AttendanceRealtimePublisher` và `ExamRealtimePublisher` sang phát qua `ApplicationEventPublisher` + `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)`.
2. **Luồng thi B5 & Mở khoá thiết bị (R5.1–R5.6)**:
   - Trong `joinExam`: sau khi kiểm tra B1 (MSSV + Họ tên), tìm ngay `existingAttempt` theo `(examId, studentCode)`. Nếu đã có lượt thi: xử lý vào lại theo bảng B5 (**bỏ qua** kiểm tra `late_join_minutes`). Chỉ khi chưa có lượt thi mới kiểm tra `late_join_minutes` và cấm thi.
   - Thêm API `POST /api/v1/public/attempts/me/device-unlock-request` và `POST /api/v1/exams/{examId}/attempts/{attemptId}/approve-device-unlock` (`[AGENT-ADDED NEW-018]`).

### PHASE R6 — Outbox Đáp Án & Chống Mất Dữ Liệu
1. **Backend (R6.4, R6.6)**:
   - `SaveAnswerRequest` nhận thêm `Long clientSeq` (mặc định `seq` tăng dần; nếu `clientSeq` cũ hơn hoặc bằng DB hiện tại thì trả `{savedAt, stale: true}`).
   - `SubmitExamRequest` (body tuỳ chọn của `POST /api/v1/public/attempts/me/submit`) nhận `List<AnswerItem> answers`: server khoá attempt, upsert toàn bộ đáp án theo `clientSeq` rồi mới chấm điểm trong cùng transaction.
2. **Frontend `useAnswerOutbox.ts` & `ExamPublicFlow.vue` (R6.1–R6.7)**:
   - Lưu thông tin lượt thi ở `localStorage` khoá `qae:attempt:{examId}` (kèm `expiresAt`) và đồng bộ với `client.ts` để lấy `X-Attempt-Token`.
   - Lưu nháp tức thời vào `localStorage` khoá `qae:draft:{attemptId}` với `{value, seq, ts, synced}`, retry exponential backoff 1s→2s→4s…≤15s, flush bằng `fetch(..., {keepalive: true})` khi `pagehide`/`beforeunload`, hiển thị trạng thái `Đã lưu lúc hh:mm:ss` / `Đang lưu…` / `Mất kết nối — bài được lưu tạm trên máy`.

### PHASE R11 — Xác Minh Khuôn Mặt Ẩn Danh & Thiết Bị Xuyên Buổi
1. **Mã hoá AES-GCM & Quản lý khoá `FaceCryptoService` (R11.1)**:
   - Đọc `FACE_DATA_KEY` (base64 32 bytes) từ env; nếu trống thì đọc hoặc tự sinh file `data/face/.key` ở lần chạy đầu (ghi log cảnh báo).
   - Mã hoá/giải mã AES-GCM (IV 12 bytes + ciphertext + tag 16 bytes) cho file ảnh đăng ký `data/face/{teacherId}_{studentCode}.enc` và cột `template_enc`.
2. **Dịch vụ Python `face-service/` (R11.2)**:
   - Tạo `face-service/main.py` (FastAPI, lắng nghe `127.0.0.1:8099`), `requirements.txt`, `README.md`, `run-face-service.bat/.sh`.
   - Xác thực header `X-Face-Secret`; kiểm tra chất lượng ảnh (độ sáng, độ nét Laplacian, số khuôn mặt = 1), trích xuất vector đặc trưng chuẩn hoá L2 và tính độ tương đồng cosine. Khi chưa có file model `.onnx` tải ngoài, hỗ trợ hướng dẫn rõ trong `README.md` và cơ chế kiểm tra health/status minh bạch.
   - Phía Spring Boot: `FaceClient` dùng `Semaphore(maxConcurrency)` (vượt → `503 FACE_BUSY` + `Retry-After: 2`) và timeout 3 giây. Nếu `face-service` không phản hồi → trạng thái `UNAVAILABLE`, điểm danh/thi vẫn ghi nhận với `face_status = "FACE_MISSING"`.
3. **Luồng nghiệp vụ `FaceVerificationService` & `StudentDeviceService` (R11.3–R11.9)**:
   - Thực thi đúng quyết định D20 cho thiết bị mới (`NEW_DEVICE` thông tin + ngoại lệ mở khoá cho SV `FACE_EXEMPT`).
   - Cung cấp các API `/api/v1/face/status`, `/api/v1/face/students`, `/api/v1/face/issues`, `/api/v1/face/issues/{kind}/{refId}/resolve`, `/api/v1/face/students/{studentCode}/reset`, `/api/v1/face/exemptions` (chỉ cho `TEACHER` sở hữu lớp học phần, `ADMIN` bị chặn `403`).
   - Cập nhật dịch vụ xuất báo cáo R1 (`AttendanceSessionExportService`) và R3 (`ExamReportExportService`) thêm cột **Khuôn mặt** và **Cờ** với nhãn tiếng Việt chuẩn, tuyệt đối không xuất ảnh/vector/điểm số.
   - Viết test tự động `NoFaceLeakIntegrationTest` (T18) quét toàn bộ `@RestController` và DTO đảm bảo không có trường ảnh/vector khuôn mặt nào lộ ra ngoài.

### PHASE R7 — Chạy Thật Qua Cloudflare Quick Tunnel
1. **Cấu hình & Base URL (R7.1–R7.5)**:
   - Tạo `backend/src/main/resources/application-tunnel.properties`.
   - Cập nhật `AppProperties.getEffectivePublicBaseUrl(HttpServletRequest)` ưu tiên: `PUBLIC_BASE_URL` → suy từ `X-Forwarded-Proto` + `X-Forwarded-Host`/`Host` (kiểm tra `allowedHosts`) → IP LAN của máy. Nếu kết quả vẫn là `localhost`/`127.0.0.1` thì trả cảnh báo `QR_BASE_URL_LOCALHOST`.
   - Cập nhật `SpaWebMvcConfig` gắn `Cache-Control` chuẩn (`immutable` cho `/assets/**`, `no-cache` cho `index.html`, `no-store` cho `/api/**` ở filter).
   - Cập nhật `WebSocketConfig` thêm `ThreadPoolTaskScheduler` và `setHeartbeatValue(new long[]{25000, 25000})` cho simple broker.
2. **Chẩn đoán, Đồng hồ & Script (R7.6–R7.11)**:
   - Thêm `/api/v1/public/health` và `/api/v1/public/diagnostics`.
   - Tạo trang `/diag` (`frontend/src/views/public/DiagView.vue`) và composable `useServerClock.ts`.
   - Tạo script `run-tunnel.bat` và `run-tunnel.sh`.
   - Thêm API `GET /api/v1/attendance/sessions/{id}/geo-stats` và `GET /api/v1/exams/{id}/geo-stats` + gợi ý `geo_max_accuracy_m = 2 * geo_radius_m` trên UI.

---

## 4. TIÊU CHÍ NGHIỆM THU (ACCEPTANCE CRITERIA — GIAO CHO VERIFICATION-LOOP)

- **AC-1 (Định danh B1 & Xoá `allow_unlisted`)**: Unit test `NameNormalizerTest` ≥ 12 ca pass; integration test T7 xác nhận nhập sai họ tên / sai MSSV / MSSV ngoài lớp trả đúng `422 IDENTITY_MISMATCH` với cùng nội dung, không tạo bản ghi; cột `allow_unlisted` không còn trong code và schema.
- **AC-2 (Vùng đệm GPS & Cờ cộng dồn)**: `GeoServiceTest` pass các mốc `d ≤ r` (`OK`), `r < d ≤ 2r` (`OUT_OF_RANGE_NEAR`), `d > 2r` (`OUT_OF_RANGE`); nâng cấp bản ghi giữ nguyên cờ cũ (`DEVICE_DUP`); cùng MSSV khác thiết bị trong buổi trả `409 DEVICE_MISMATCH`.
- **AC-3 (Mã phòng 6 số, QR xoay & Rate limit)**: `resolve` đúng ca khi 2 ca chạy song song; nhập sai 11 lần/phút trả `429` + `Retry-After` (T6); QR xoay điểm danh chấp nhận slice hiện tại/liền trước và `checkInTicket`, từ chối slice cũ hơn.
- **AC-4 (Đồng thời & Không Deadlock)**: Các bài test đồng thời T1, T2, T3, T4, T5 pass trên MySQL thật; `SHOW ENGINE INNODB STATUS` không phát sinh deadlock; `saveAnswer` và `submitExam` tuần tự, không mất đáp án, không quay ngược trạng thái.
- **AC-5 (Vào lại bài thi B5 & Outbox R6)**: SV đã có lượt thi đang làm vào lại không bị chặn bởi `late_join_minutes`; `client_seq` chặn bản tin cũ (`stale: true`); nộp bài kèm `answers[]` hoạt động nguyên tử.
- **AC-6 (Khuôn mặt B6 & Bảo mật riêng tư T18)**: Ảnh/vector mã hoá AES-GCM; `face-service` tắt thì hệ thống degrade về `FACE_MISSING` không làm kẹt lớp (T16); GV thực hiện được Reset ảnh / Miễn quét / Xử lý thủ công có `audit_log` (T17); `NoFaceLeakIntegrationTest` (T18) chứng minh 0 endpoint/DTO trả ảnh hoặc vector.
- **AC-7 (Tunnel, Chẩn đoán & Build sạch)**: `/api/v1/public/health`, `/api/v1/public/diagnostics`, `/diag`, `ClientIpResolver` (chặn giả mạo `CF-Connecting-IP` ngoài loopback), `QR_BASE_URL_LOCALHOST` hoạt động đúng; `mvn test` và `npm run build` pass 100% không lỗi.
