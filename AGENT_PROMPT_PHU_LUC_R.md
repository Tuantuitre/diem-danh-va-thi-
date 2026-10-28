# PHỤ LỤC AGENT PROMPT — Đợt R: Review, Vào phòng, Đồng thời, Go-live qua Cloud Tunnel

> Phụ lục của `AGENT_PROMPT.md`. Mọi quy tắc cứng §3, quy trình tài liệu §4, DoD §5 **vẫn áp dụng**, trừ các mục được ghi đè ở §1 dưới đây.
> Thêm các phase R1–R10 vào cuối `docs/08-development-plan.md` (checkbox, làm tuần tự).

## 0. Prompt khởi động (dán vào MỖI phiên mới)
```
Đọc AGENT_PROMPT.md, AGENT_PROMPT_PHU_LUC_R.md, ARCHITECTURE.md và 30 dòng đầu CHANGELOG.md.
Mở docs/08-development-plan.md, tiếp tục từ task R#.# chưa tick đầu tiên.
Tuân thủ §3 của AGENT_PROMPT.md và §1 của phụ lục (mục ghi đè). Xong mỗi task: tick, cập nhật
ARCHITECTURE + CHANGELOG (+ SQL-NOTES/schema.sql/SchemaPatch nếu đổi DB), commit, rồi mới sang task kế.
Thứ tự làm: R1 → R6, rồi R11 (khuôn mặt), R12 (lịch sử rà soát), rồi R7 (tunnel), R8 (kiểm thử), R10 (tài liệu). R9 hoãn.
KHÔNG làm R9 (GO-LIVE) cho tới khi chủ dự án gõ đúng: "KÍCH HOẠT R9".
```

---

## 1. Quyết định của chủ dự án (GHI ĐÈ AGENT_PROMPT.md)

| # | AGENT_PROMPT.md cũ | Quyết định mới |
|---|---|---|
| D1 | §1 "Ngoài phạm vi: triển khai ra internet" | **Được phép và là mục tiêu**: chạy thật cho sinh viên qua **Cloudflare Tunnel** (không mở port router). HTTPS do Cloudflare đảm nhận. |
| D2 | §3.12 "Không dùng QR xoay vòng" | **Điểm danh: QR xoay vòng, GV cấu hình** (mặc định 30 giây, `0` = tắt). **Thi: link/QR cố định** (không xoay). |
| D3 | §1 mã 6 số chỉ "hiển thị dưới QR" | Mã 6 số **dùng để nhập thủ công** (mã phòng). |
| D4 | — | Các hạng mục "cấu hình bảo mật" (JWT secret/mật khẩu DB mặc định, CORS `*`, phân quyền WebSocket…) **HOÃN tới R9** vì đang demo. **Không sửa trước R9, nhưng R9 bắt buộc xong trước khi dùng với sinh viên thật** (xem R9). |
| D5 | §1 "Ngoài phạm vi: camera giám sát, chấm bằng AI" | Cho phép **xác minh khuôn mặt** khi điểm danh và vào thi (R11) như biện pháp **răn đe**. Hệ thống tự so khớp; **ảnh khuôn mặt không ai xem được** (GV, ADMIN đều không). **Không** giám sát video liên tục, **không** lưu video. |
| D6 | R7 có Named Tunnel | **Chỉ dùng Quick Tunnel miễn phí**, không mua tên miền (giai đoạn thử nghiệm). |
| D7 *(bổ sung 2026-10-27, chốt lại 2026-10-28)* | B3 / R11.7: thiết bị lạ → `NEW_DEVICE` + bắt buộc quét mặt + GV duyệt | **Bỏ hẳn nhánh duyệt thiết bị**: không có công tắc `cross-session-enforce`, không có màn/endpoint duyệt thiết bị, không có cột `approved`. `NEW_DEVICE` **luôn chỉ là thông báo** "Thiết bị đã thay đổi so với lần đầu" cho GV đang xem (+ ghi lịch sử B7), không chặn, không hạ trạng thái. Vào lại bài thi từ thiết bị/URL mới được phép sau khi khớp họ tên + MSSV và **quét mặt lại**. Ngoại lệ duy nhất: SV **đang được miễn quét** mà đổi thiết bị thì **cần GV mở khoá** (không còn khuôn mặt để xác minh). Lý do: Quick Tunnel đổi URL mỗi lần chạy → `localStorage` (gồm `deviceId`) bị xoá. |
| D8 | `HOLD` còn lại khi đề kết thúc tự `DENIED` | **`NOT_ADMITTED`** ("Chưa được vào thi"); `DENIED` chỉ do GV bấm tay (R5.7). |
| D9 | Giữ cột `is_guest` luôn bằng 0 | **Xoá hoàn toàn mọi logic vãng lai**, kể cả `is_guest` (R1.8). |
| D10 | — | **B7**: lịch sử thiết bị + khuôn mặt (Khớp/Không khớp) cho **điểm danh và thi** để rà soát trước *Chốt*; điểm danh tăng dần theo buổi (R12); lớp hoàn thành → **chỉ đọc, không ẩn**; đổi thiết bị chỉ **thông báo** GV đang xem. |

**Ưu tiên khi mâu thuẫn (chốt 2026-10-28)**: phụ lục này và `ARCHITECTURE.md` thắng. `docs/02`, `04`, `06`, `08`, `09` có thể còn nhắc `app.device.cross-session-enforce`, cột `student_device.approved`, `DeviceApprovalList`, `/devices/**` hoặc B7 "chỉ điểm danh" — coi là **đã bỏ/đã đổi**; sửa các tài liệu đó khi chạm tới task liên quan và ghi `CHANGELOG`. **Code đã viết trước đó (R1.1–R1.3, R1.7…)** nếu sai logic so với phụ lục này thì **ghi đè/xoá hẳn logic cũ, không giữ tương thích**.

Các quy tắc DB giữ nguyên: chỉ `schema.sql` + `sample-data.sql` + `SQL-NOTES.md`; không Flyway; `ddl-auto=validate`. Cột/bảng mới: sửa `schema.sql`, ghi `SQL-NOTES.md`, **và** thêm vào `SchemaPatch` theo mẫu hiện có (kiểm tra `information_schema`) để DB cũ tự cập nhật khi khởi động.

---

## 2. Luật nghiệp vụ bất biến mới (viết vào `docs/02-business-rules.md`)

- **B1 – Định danh bắt buộc**: điểm danh và vào thi đều phải nhập **MSSV + họ tên khớp danh sách** (lớp/lớp học phần). So khớp họ tên sau chuẩn hoá: Unicode NFC → trim → gộp khoảng trắng → không phân biệt hoa/thường → bỏ dấu tiếng Việt (`đ→d`). MSSV: UPPER + trim (giữ như hiện tại). Sai → **một** thông báo chung "Thông tin không khớp danh sách lớp" — không tiết lộ trường nào sai, không tiết lộ MSSV có tồn tại hay không. Sai không tạo bản ghi nào.
- **B2 – Sức chứa**: mỗi SV **tối đa 1 bản ghi / buổi** và **1 lượt / đề**; tổng bản ghi ≤ sĩ số danh sách. Không còn SV vãng lai. Đảm bảo 3 lớp: service, `UNIQUE` ở DB, gửi lặp = **idempotent** (trả lại bản ghi hiện có, không lỗi 500).
- **B3 – Thiết bị xuyên buổi (chỉ thông báo)**: buổi đầu tiên thiết bị điểm danh cho MSSV nào thì ghi nhận là **thiết bị đầu tiên** của MSSV đó (bảng `student_device`). Các buổi sau, thiết bị khác → cờ `NEW_DEVICE`: **chỉ thông báo** cho GV đang xem ("Thiết bị đã thay đổi so với lần đầu") và ghi vào lịch sử (B7); **không chặn, không bắt GV duyệt**. Một thiết bị nhiều MSSV → cờ `DEVICE_DUP` (cờ **cộng dồn**, không bị ghi đè khi nâng cấp trạng thái). `deviceId` web (localStorage) đổi/giả được nên chỉ là tín hiệu; lớp chống gian lận chính là khuôn mặt (B6). Ngoại lệ: SV đang `FACE_EXEMPT` đổi thiết bị → thi: `DEVICE_MISMATCH` + yêu cầu GV mở khoá (NEW-018); điểm danh: `PENDING` + `NEW_DEVICE` chờ GV xử lý.
- **B4 – Nhiều ca cùng lúc**: mỗi buổi/đề có **mã phòng 6 số duy nhất trong toàn hệ thống** (xem R2). Sau khi nhập mã hoặc quét QR, SV phải thấy rõ **Môn – Lớp – Ca/Phòng** và xác nhận trước khi nhập MSSV.
- **B5 – Vào lại bài thi không bị chặn**: nếu đã có lượt thi của (đề, MSSV) thì vào lại để làm tiếp **không** bị giới hạn "vào muộn". Giới hạn `late_join_minutes` chỉ áp cho lượt **mới**.
- **B6 – Xác minh khuôn mặt**: điểm danh và vào thi đều phải mở camera quét mặt. Lần đầu = **đăng ký tự động**; các lần sau = so khớp với mẫu đã đăng ký. Không quét được → `FACE_MISSING` ("Thiếu quét khuôn mặt"); quét không khớp → `FACE_FAILED` ("Khuôn mặt không khớp"). Cả hai bắt GV xử lý thủ công (có `audit_log`): SV báo trực tiếp, GV sửa tay. GV có thể **reset ảnh** (cho quét lại) hoặc **miễn quét** (hỏng camera, ngoại lệ). Đây là biện pháp răn đe, không phải bảo đảm tuyệt đối; sai sót do GV sửa tay.
- **B7 – Lịch sử rà soát** (đã chốt 2026-10-28): với mỗi SV, mỗi buổi điểm danh **và mỗi lượt thi**, hệ thống lưu **thông tin máy** (nhãn thiết bị, loại, "Thiết bị đã thay đổi so với lần đầu") và **kết quả khuôn mặt** (Khớp / Không khớp / Thiếu quét / Miễn quét; với thi gồm cả các lần quét lại ngẫu nhiên trong giờ thi). GV xem **chỉ ở màn Rà soát**: điểm danh — trước *Chốt buổi* và "Rà soát học phần", tăng dần theo số buổi tới khi đủ `total_sessions` hoặc lớp hoàn thành; thi — ở màn giám sát/chấm của từng đề (theo từng đề, không có ma trận tăng dần). Sau khi lớp hoàn thành màn vẫn mở được nhưng **chỉ đọc** (không ẩn, không thêm cột). Không xuất file, không ảnh, chỉ để xem. Khi SV dùng thiết bị khác lần đầu: **thông báo** cho GV đang xem, không chặn.

---

## 3. Danh sách phase

### R1 — Định danh & sức chứa (B1, B2, B3)
- [ ] R1.1 `NameNormalizer` (package `common`): `normalize(String)` + `matches(a,b)` + unit test (có dấu/không dấu, hoa/thường, khoảng trắng thừa, `Đ/đ`, tên có nhiều từ).
- [ ] R1.2 `AttendanceCheckInService.checkIn`: bắt buộc `fullName`, so khớp theo B1 **trước** khi tạo bản ghi; lỗi chung `IDENTITY_MISMATCH`.
- [ ] R1.3 `ExamAttemptService.joinExam`: cùng quy tắc B1; nguồn danh sách = logic roster hiện có của đề. SV ngoài danh sách luôn bị từ chối. Việc xoá `allow_unlisted`/`is_guest` làm ở **R1.8**.
- [ ] R1.4 Thiết bị khác cho cùng MSSV: trả 409 + sự kiện WS cho GV (B3). Sửa lỗi ghi đè `flags` khi nâng cấp `PENDING→đạt` (cộng dồn cờ).
- [ ] R1.5 Kiểm tra bất biến sức chứa (B2) + test: không thể có > sĩ số bản ghi; SV bị xoá khỏi danh sách giữa chừng → bản ghi được đánh dấu cho GV rà soát.
- [ ] R1.6 **Vùng đệm GPS (chủ dự án đã chốt: dung sai không quá gấp đôi bán kính)**. Gọi `r` = bán kính GV đặt, `d` = khoảng cách: `d ≤ r` → đạt; `r < d ≤ 2r` → **`PENDING`** + cờ `OUT_OF_RANGE_NEAR` (GV quyết); `d > 2r` → **`UNEXCUSED`** tự động + cảnh báo SV (vẫn điểm danh lại được để nâng cấp nếu vào lại vùng). Sai số GPS báo cáo > `geo_max_accuracy_m` → `PENDING` như cũ. Ví dụ `r = 20 m`: 15 m → đạt; 35 m → PENDING; 60 m → UNEXCUSED. `[ASSUMPTION]` chủ dự án sửa nếu hiểu sai "gấp đôi".
- [ ] R1.7 Frontend: 2 ô bắt buộc (họ tên, MSSV), trim, `autocomplete="off"`, hiển thị lỗi chung.
- [ ] R1.8 **Xoá hoàn toàn mọi logic vãng lai** (chủ dự án chốt 2026-10-27, D22; thay cho phương án "giữ cột `is_guest`"). Backend: `Exam.allowUnlisted` + `ExamDto`/`CreateExamRequest`/`UpdateExamRequest`/`ExamService`; nhánh `inRoster` và `isGuest(!inRoster)` ở `ExamAttemptService`; `isGuest` ở `ExamAttempt`, `AttendanceRecord`, `AttendanceRecordDto`, `PublicAttendanceDtos`, `ExamGradingDtos`, `ExamGradingService`, `ReportDto`, `ReportService`, `AttendanceScoreService`, `AttendanceSessionService`, `AttendanceCheckInService`; lớp `AttendanceWalkInCleanup`; ghi chú "Sinh viên vãng lai" và dấu "(*)" ở `AttendanceSessionExportService`/`AttendanceSummaryExportService`; test `AttendanceExportTest`. Frontend: `isGuest`/`allowUnlisted` ở `api/exam.ts`, `api/attendance.ts`, `api/report.ts`, `api/grading.ts` và mọi view dùng chúng. Công cụ: `tools/load-test.js` (đang gửi `allowUnlisted: true`). DB: `schema.sql` bỏ `exam.allow_unlisted`, `attendance_record.is_guest`, `exam_attempt.is_guest`. DB cũ — khối `SchemaPatch` **theo thứ tự**: (1) `DELETE FROM attendance_record WHERE is_guest=1` (đúng hành vi xoá hiện có của `AttendanceWalkInCleanup`, chuyển vào đây một lần); (2) với `exam_attempt.is_guest=1`: **không xoá**, chỉ ghi log số dòng `[A39]`; (3) `DROP COLUMN` từng cột, mỗi cột `try/catch` riêng, chỉ khi `columnExists`. **`DROP COLUMN` không hoàn tác → `mysqldump` trước lần chạy đầu** (ghi vào `docs/09`). **Cổng kiểm (grep gate)**: `backend/src`, `frontend/src`, `tools` không còn `isGuest|is_guest|allowUnlisted|allow_unlisted|vãng lai|guest` (ngoại lệ duy nhất: `SchemaPatch`). Cờ `NOT_IN_ROSTER` **giữ** (SV bị xoá khỏi danh sách sau khi đã điểm danh — R1.5 — không phải vãng lai). `tools/load-test.js` phải **tạo danh sách lớp có họ tên** cho 150–200 SV giả trước khi chạy, nếu không B1 từ chối hết (ảnh hưởng T1, T3, T10).

### R2 — Vào phòng: QR + mã 6 số + nhiều ca đồng thời (B4, D2, D3)
- [ ] R2.1 Bật `app.join-by-code-enabled=true` mặc định. Trang công khai `/join` có 2 tab: **Quét/Mở link** và **Nhập mã 6 số**. Endpoint `POST /api/v1/public/join/resolve {code}` → `{kind: ATTENDANCE|EXAM, token, title, subject, className, roomLabel, status}`. Mã sai/đã đóng → thông báo chung. Link ngắn `/j/{code}` tương đương nhập mã.
- [ ] R2.2 **Mã phòng duy nhất toàn hệ thống** (điểm danh đang mở + đề đang `PUBLISHED/RUNNING`): bảng mới `active_join_code(code CHAR(6) PK, kind VARCHAR(12), ref_id BIGINT, created_at)`. Sinh bằng `SecureRandom`; `INSERT` va chạm PK → sinh lại (tối đa 20 lần); xoá dòng khi đóng/kết thúc/xoá. *Không* dùng `existsBy...` rồi `save` (check-then-insert).
- [ ] R2.3 Cột mới `room_label VARCHAR(80) NULL` (điểm danh + đề): GV đặt tên ca/phòng, hiển thị **lớn** cạnh QR/mã trên màn GV và trên màn xác nhận của SV. GV có công tắc `allow_manual_code` (mặc định bật): tắt thì chỉ vào bằng QR.
- [ ] R2.4 **Rate limit thật** (hiện `app.rate-limit.public-per-minute` có trong config nhưng KHÔNG được dùng): bộ đếm in-memory (`ConcurrentHashMap` + dọn định kỳ, không thêm thư viện) theo `clientIp` (lấy từ `ClientIpResolver`, R7.2) và theo `code`. Áp cho `resolve`, `check-in`, `join`, `public/results`. Sai quá ngưỡng → 429 + `Retry-After`, khoá luỹ tiến 1/3/5/10 phút (cùng kiểu khoá đăng nhập). Thông số trong `app.rate-limit.*`.
- [ ] R2.5 **QR xoay cho điểm danh**: token = `sessionId + slice + HMAC` (slice = `epochSec / rotateSeconds`); server chấp nhận slice hiện tại và slice liền trước (cộng grace). Cột `qr_rotate_seconds INT NOT NULL DEFAULT 30` (0 = QR cố định). Sau khi mở link hợp lệ, server cấp `checkInTicket` (ký, hiệu lực ~3 phút) để SV nhập form chậm không bị hết hạn. Màn GV: QR tự đổi + đếm ngược. **Mã phòng 6 số vẫn cố định** → ghi rõ trong tài liệu: đây là đường vòng chủ ý; chống chia sẻ dựa vào B1 + B3 + GPS + rate limit; GV có thể tắt `allow_manual_code`.
- [ ] R2.6 **Thi**: `join_token` cố định theo đề (không xoay); chỉ vào được khi đề `PUBLISHED/RUNNING`.

### R3 — Thích nghi theo thiết bị của sinh viên (laptop / Android / iPhone)
- [ ] R3.1 Composable `useDeviceProfile`: phát hiện `os`, `formFactor` (phone/tablet/desktop; iPad giả Mac → dùng `maxTouchPoints`), `browser`, **`inAppBrowser`** (Zalo, Facebook, Messenger, Instagram, TikTok, Line), `isSecureContext`, `hasGeolocation`, `fullscreenSupported`, `hasCamera`, trạng thái quyền vị trí (`navigator.permissions.query`). Gửi bản rút gọn kèm check-in/join. **Server tự phân loại `device_class` từ User-Agent** (không tin client), lưu cột `device_class VARCHAR(10)` ở `attendance_record` và `exam_attempt`.
- [ ] R3.2 **Màn chặn trước form** (hướng dẫn theo OS, tiếng Việt): không phải HTTPS → báo dùng link `https`; đang ở trình duyệt nhúng (Zalo/FB…) → nút **Sao chép link** + hướng dẫn "Mở bằng Chrome/Safari" (Android: link `intent://` mở Chrome); quyền vị trí bị từ chối → các bước bật lại theo Android/iOS/Windows/macOS.
- [ ] R3.3 **Chính sách GPS theo loại thiết bị**: điện thoại/máy tính bảng → nghiêm ngặt như hiện tại. Laptop/PC thường không có GPS thật (định vị Wi-Fi/IP, sai số lớn): cột `desktop_policy VARCHAR(10) DEFAULT 'PENDING'` do GV chọn: `PENDING` (chờ GV duyệt; thi → `HOLD`) | `RELAXED` (sai số tối đa 150 m) | `BLOCK` (bắt dùng điện thoại).
- [ ] R3.4 Chống gian lận theo năng lực thiết bị: iPhone không có Fullscreen API → bỏ yêu cầu `requireFullscreen` và **không** tính vi phạm "thoát toàn màn hình"; dùng `visibilitychange/blur`. Dùng Wake Lock API (nếu có) giữ màn hình sáng khi thi trên mobile.
- [ ] R3.5 Responsive: bỏ `maximum-scale/user-scalable=no`; thêm `viewport-fit=cover`, `100dvh`, safe-area; layout 1 cột `<640px`, 2 cột (câu hỏi + bảng điều hướng câu) `≥1024px`; vùng bấm ≥ 44px. Kiểm thử các cỡ 360×640, 390×844, 768×1024, 1366×768, 1920×1080.
- [ ] R3.6 Laptop không có "quét QR bằng điện thoại": `/join` cho phép nhập mã 6 số, hoặc **quét bằng webcam** (`BarcodeDetector` nếu có, fallback thư viện nhỏ — ghi vào *Quyết định*).
- [ ] R3.7 Điểm danh/thi trên mọi thiết bị dùng **cùng** API; khác biệt chỉ nằm ở policy (R3.3) và UI (R3.2/R3.4).

### R4 — Đồng thời & deadlock (backend)
Quy ước khoá, ghi vào `ARCHITECTURE.md`: **thứ tự khoá luôn là exam → attempt → answer; không bao giờ ngược lại.**
- [ ] R4.1 Thêm `@Version Long version` (`version BIGINT NOT NULL DEFAULT 0`) cho `ExamAttempt`, `AttendanceRecord`. Thêm `@DynamicUpdate`. Hiện không có `@Version/@Lock/@DynamicUpdate` ở đâu cả.
- [ ] R4.2 `heartbeat`, đếm vi phạm, `lastActivity`: dùng **UPDATE có điều kiện nguyên tử** (`UPDATE ... SET last_heartbeat=:t WHERE id=:id AND status IN ('JOINED','IN_PROGRESS')`, `count = count + 1`) thay vì `findById` rồi `save` toàn entity → hết lỗi lost-update làm trạng thái `SUBMITTED` bị ghi đè về `IN_PROGRESS`.
- [ ] R4.3 `saveAnswer`: transaction ngắn — khoá dòng attempt (`PESSIMISTIC_WRITE`) → kiểm tra trạng thái/hết giờ → **upsert** (`INSERT ... ON DUPLICATE KEY UPDATE`) vào `attempt_answer`. `submitExam` cũng khoá attempt trước → `saveAnswer` và nộp bài **tuần tự**, không còn đáp án lưu sau khi đã chấm.
- [ ] R4.4 `getAttemptInfo`: chuyển `JOINED→IN_PROGRESS` + xáo câu trong transaction có khoá attempt; `startedAt`/`shuffleSeed` chỉ đặt khi còn `null`; xáo chỉ chạy một lần (hai tab/F5 liên tiếp không tạo trùng `attempt_question`).
- [ ] R4.5 `joinExam` và `checkIn`: bắt `DataIntegrityViolationException` → đọc lại và trả bản ghi hiện có (idempotent, B2), không trả 500.
- [ ] R4.6 `TxRetry` helper (không thêm thư viện): thử lại tối đa 3 lần, backoff ngẫu nhiên 10–50 ms với `DeadlockLoserDataAccessException`, `CannotAcquireLockException`, `PessimisticLockingFailureException`. Hết lượt → HTTP **503 + `Retry-After: 1`**, `OptimisticLockingFailureException` → 409. Cập nhật `GlobalExceptionHandler` (hiện các lỗi này rơi vào 500).
- [ ] R4.7 `endExam`: **không** nộp/chấm cả lớp trong một transaction. Lấy danh sách `attemptId` theo thứ tự tăng dần, mỗi bài một transaction ngắn (bean riêng, `REQUIRES_NEW`); bài lỗi ghi log + vào danh sách thử lại, không làm hỏng các bài khác. Scheduler nộp bài hết giờ dùng cùng cơ chế.
- [ ] R4.8 Không gọi WebSocket/IO trong transaction: dùng `@TransactionalEventListener(phase = AFTER_COMMIT)` để đẩy sự kiện.
- [ ] R4.9 Kiểm tra `saveAnswer`: `questionId` phải thuộc `attempt_question` của lượt này; `selectedOptionIds` thuộc câu đó (SINGLE ≤ 1); `essayText` ≤ `app.exam.essay-max-chars` (mặc định 20000) → 400 nếu sai. Chấm điểm: đáp án hỏng (parse lỗi) tính 0 + log, **không** làm hỏng cả lần nộp.
- [ ] R4.10 Rà index cho truy vấn nóng (`attempt` theo token, `answer` theo `(attempt_id, question_id)`, `record` theo `(session_id, student_code)`); chỉnh `hikari.maximum-pool-size`, `connection-timeout` và số luồng Tomcat **dựa trên số đo ở R8**, không đoán. Ghi lại kết luận.

### R5 — Luồng thi (nghiệp vụ)
- [ ] R5.1 Sửa thứ tự trong `joinExam` theo **B5**: (1) đã có lượt của (đề, MSSV) → kiểm tra họ tên, `deviceId`; `SUBMITTED/EXPIRED` → báo đã nộp; `IN_PROGRESS` → cấp token mới (vô hiệu token cũ), **bỏ qua** `late_join_minutes`; (2) chỉ lượt mới mới bị `late_join_minutes` chặn.
- [ ] R5.2 `DEVICE_MISMATCH`: thông báo rõ cho SV + nút "Yêu cầu giáo viên mở khoá thiết bị" → sự kiện realtime cho GV; GV chấp nhận → đặt lại thiết bị (ghi `audit_log`). `[AGENT-ADDED NEW-xxx]`.
- [ ] R5.3 Lưu IP/UA của lần join đầu; join thứ hai khác thiết bị → cảnh báo GV (phát hiện kẻ chiếm lượt thi bằng MSSV người khác).
- [ ] R5.4 `public/results?studentCode&lookupCode`: có rate limit (R2.4); nếu `lookupCode` ít hơn ~40 bit entropy thì tăng độ dài.
- [x] R5.5 **Đã chốt**: chấm `MULTIPLE` giữ **tất cả-hoặc-không** (chọn đúng hết và không chọn sai mới được điểm). **Không** thêm `scoring_mode`, không làm chấm từng phần.
- [ ] R5.6 Rà ngưỡng `heartbeat-grace` để mất mạng/tunnel chập chờn ngắn (< 45 s) **không** bị tính vi phạm; ghi sự kiện `NETWORK` thay vì lỗi gian lận. Kiểm tra giá trị hiện tại trong `application.properties`/scheduler.
- [ ] R5.7 **Lượt `HOLD` còn lại khi đề kết thúc → `NOT_ADMITTED`, không phải `DENIED`** (D21, chủ dự án: thi không bao giờ tự từ chối vì GPS/mặt). Sửa `ExamAttemptService.endExam` (hiện đặt `DENIED` và gửi `ENTRY_DENIED` "bị giám thị từ chối"): đặt `NOT_ADMITTED`, **không** phát `ENTRY_DENIED`; thêm giá trị vào `AttemptDtos.status`, `ExamMonitoringService` (đếm riêng `notAdmitted`), UI, `UI_STYLE_PROMPT` (xám outline); kiểm `schema.sql` có `CHECK/ENUM` cho `exam_attempt.status` không. SV thấy: "Bạn chưa được vào thi vì chưa được giảng viên xác nhận. Hãy liên hệ giảng viên." GV thấy nhãn "Chưa được vào thi" + nút *Từ chối chính thức* (→ `DENIED`, `audit_log`). Không có điểm, không tính là đã nộp. `DENIED` chỉ còn do GV bấm tay. Áp dụng cho mọi `HOLD` (GPS, mặt, `desktop_policy`). Cập nhật kịch bản E22 → E32.

### R6 — Lưu nháp & chống mất dữ liệu khi reload / mất mạng
- [ ] R6.1 Lưu `attemptToken`, `deviceId`, MSSV, họ tên trong **`localStorage`** theo khoá `qae:attempt:{examId}` (thay `sessionStorage`) → đóng/mở lại tab vẫn vào lại được (kết hợp B5). Token hết hạn = `expiresAt + 10 phút`; xoá khi đã nộp.
- [ ] R6.2 **Outbox đáp án** `qae:draft:{attemptId}` = `{questionId: {value, seq, ts, synced}}`. Mỗi thay đổi: ghi local **đồng bộ ngay** (essay throttle ~300 ms) → gửi server. Thành công → `synced=true`. Lỗi mạng/5xx/503/408/429 → thử lại backoff 1s→2s→4s… ≤ 15 s; 4xx khác không thử lại.
- [ ] R6.3 Kích hoạt flush: sự kiện `online`, `visibilitychange→visible`, `pagehide`, `beforeunload` (dùng `fetch(..., {keepalive:true})` kèm header `X-Attempt-Token`; **không** dùng `sendBeacon` vì không đặt được header), và mỗi 10 s. Bắt buộc flush trước khi đổi câu/nộp bài.
- [ ] R6.4 Chống đảo thứ tự: mỗi PUT mang `clientSeq` (tăng đơn điệu theo từng câu); cột `client_seq BIGINT NOT NULL DEFAULT 0` ở `attempt_answer`; server chỉ ghi khi `seq` mới lớn hơn (`WHERE client_seq < :seq`), bản cũ đến muộn trả 200 `stale:true`.
- [ ] R6.5 Khi vào lại: gộp draft cục bộ chưa `synced` với dữ liệu server (theo `seq`); bản local mới hơn → gửi lại. Hiển thị banner "Đã khôi phục bài làm" và chỉ báo trạng thái: `Đã lưu lúc hh:mm:ss` / `Đang lưu…` / `Mất kết nối — bài được lưu tạm trên máy, đừng đóng trang`.
- [ ] R6.6 Nộp bài: nếu còn draft chưa đồng bộ → thử flush tối đa 10 s; vẫn không được → cho phép nộp kèm **toàn bộ đáp án trong body** (`answers[]` + `seq`), server upsert rồi chấm trong cùng transaction (có khoá attempt, R4.3).
- [ ] R6.7 Cảnh báo `beforeunload` khi còn draft chưa đồng bộ. Điểm danh: mất mạng khi gửi → nút "Thử lại" (idempotent nhờ R4.5).

### R7 — ⭐ CỰC KỲ QUAN TRỌNG: chạy thật qua Cloud Tunnel (Cloudflare)
**Mục tiêu**: sinh viên vào bằng `https://<tên-miền>` từ 4G/Wi-Fi bất kỳ, GPS hoạt động (HTTPS thật), không mở port router, không cần IP tĩnh, **một hostname duy nhất**.
**Đã chốt: chỉ dùng Quick Tunnel (miễn phí, không mua tên miền, không cần tài khoản)**: `cloudflared tunnel --url http://localhost:${PORT}`. URL ngẫu nhiên dạng `https://<từ-ngẫu-nhiên>.trycloudflare.com` và **đổi mỗi lần chạy lại** → mọi link/QR đã chia sẻ từ trước hết tác dụng. Vì vậy: chỉ phát QR/mã phòng *tại lớp, sau khi tunnel đã chạy*; màn GV hiển thị **địa chỉ + QR + mã phòng thật lớn** (SV dùng laptop phải gõ tay địa chỉ). Theo tài liệu Cloudflare, Quick Tunnel có giới hạn số request đồng thời, không hỗ trợ SSE và không cam kết uptime (**xác minh lại**) → T10 phải đo với số SV thật. **Không làm** Named Tunnel/tên miền riêng trong đợt này; `PUBLIC_BASE_URL` để trống và dùng R7.3 (suy từ request). Hướng dẫn cài đặt từng bước sẽ được cung cấp **riêng** (`docs/10-tunnel-setup.md`); phase này chỉ làm phần **code & cấu hình trong dự án**.
- [ ] R7.1 Profile `application-tunnel.properties`: `server.address=${BIND_ADDRESS:127.0.0.1}`, `server.ssl.enabled=false` (TLS kết thúc ở Cloudflare), `server.tomcat.remoteip.remote-ip-header=CF-Connecting-IP`, `server.tomcat.remoteip.protocol-header=X-Forwarded-Proto`, `server.tomcat.remoteip.internal-proxies=127\\.0\\.0\\.1|::1|0:0:0:0:0:0:0:1`, `server.shutdown=graceful`. Header chuyển tiếp **chỉ tin khi kết nối đến từ loopback** (cloudflared chạy cùng máy); test: giả mạo `CF-Connecting-IP` từ nguồn khác bị bỏ qua.
- [ ] R7.2 `ClientIpResolver` dùng **một chỗ duy nhất** cho điểm danh, thi, rate limit (R2.4), audit. Hiện `getRemoteAddr()` sẽ trả `127.0.0.1` cho mọi SV khi đi qua tunnel → rate limit và cờ `DEVICE_DUP` sai nếu không sửa.
- [ ] R7.3 **Sửa lỗi QR trỏ localhost**: `getEffectivePublicBaseUrl()` đang fallback `http://localhost:5173`. Thứ tự mới: `PUBLIC_BASE_URL` (env) → suy từ `X-Forwarded-Proto` + `X-Forwarded-Host`/`Host` của request GV (chỉ khi `PUBLIC_BASE_URL` trống; dev/Quick Tunnel tự chạy được dù URL ngẫu nhiên) → URL LAN. **Không bao giờ** dùng `localhost` cho QR: nếu chỉ còn localhost, API trả `warnings:["QR_BASE_URL_LOCALHOST"]`, UI GV hiện banner đỏ và chặn nút "Hiện QR cho sinh viên" (có công tắc cho môi trường dev). Có `app.public.allowed-hosts` để chống giả mạo Host (siết ở R9).
- [ ] R7.4 **Phục vụ một origin**: Spring Boot phục vụ cả frontend build (static) + `/api` + `/ws` trên cổng của app (`PORT`, mặc định 8088; cloudflared chỉ trỏ 1 service). Fallback SPA về `index.html` cho `/join`, `/exam/**`…; asset băm tên: `Cache-Control: public, max-age=31536000, immutable`; `index.html`: `no-cache`; `/api/**`: `no-store`. Script build copy `frontend/dist` → static. Same-origin nên không cần CORS.
- [ ] R7.5 **WebSocket qua Cloudflare**: URL tương đối `/ws` (cùng origin; `wss` tự suy từ `location.protocol`); STOMP heartbeat ≤ 25 s mỗi chiều (proxy đóng kết nối rỗng sau ~100 s); tự kết nối lại có jitter; sau khi nối lại **đồng bộ lại bằng REST** (REST là nguồn sự thật). SockJS fallback giữ nguyên.
- [ ] R7.6 Endpoint công khai: `GET /api/v1/public/health` (không lộ chi tiết DB/phiên bản nội bộ) và `GET /api/v1/public/diagnostics` → `{serverTime, scheme, clientIp, secure, publicBaseUrl, version}`.
- [ ] R7.7 Trang **`/diag`** (không cần đăng nhập, không lộ dữ liệu): kiểm tra HTTPS, định vị (hiện sai số), kết nối WebSocket, độ trễ tới server (5 lần), **lệch đồng hồ** so với server, `localStorage` hoạt động, hỗ trợ fullscreen, camera, trình duyệt nhúng. Nút **Sao chép kết quả** để SV gửi cho GV. GV nên mở trang này trên máy mình trước buổi thi.
- [ ] R7.8 Đồng hồ: đếm ngược dựa trên `serverTime` + hiệu chỉnh độ lệch; `expires_at` do server quyết định (giữ nguyên quy tắc §3.4).
- [ ] R7.9 Script `run-tunnel.bat` / `run-tunnel.sh`: kiểm tra `cloudflared` có trong PATH (không có → in hướng dẫn cài, trỏ tới `docs/10-tunnel-setup.md`) → kiểm tra MySQL (và **khởi động `face-service` Python** qua `run-face-service.*` nếu `app.face.enabled=true`, R11.2) → chạy backend với profile `tunnel` → chờ `/public/health` → chạy `cloudflared tunnel --url http://localhost:${PORT}` → **đọc URL `trycloudflare.com` từ log và in ra thật to** (đồng thời ghi `runtime/public-url.txt`) → `Ctrl+C` tắt tất cả. Không ghi bí mật vào repo; thêm vào `.gitignore`.
- [ ] R7.10 Giới hạn thời gian: mọi API < 30 s (proxy cắt ở ~100 s); không long-polling > 60 s; `spring.servlet.multipart.max-file-size=5MB`.
- [ ] R7.11 **Mặc định GPS (đã chốt)**: `geo_max_accuracy_m` mặc định trên UI = **2 × bán kính** (bán kính 20 m → 40 m; GV đổi bán kính thì giá trị gợi ý tự đổi theo, vẫn chỉnh tay được, giới hạn 5–500 m như cũ). Thêm màn thống kê cho GV: phân bố `accuracy_m` và `distance_m` của buổi vừa rồi để tự điều chỉnh lần sau. **Không** tự đổi mặc định ngoài quy tắc trên.

### R8 — Kiểm thử đồng thời & tải (kết quả ghi vào `docs/09-run-and-test.md`)
Mở rộng `tools/load-test.js` (hoặc k6) và thêm integration test chạy trên MySQL thật. Sau mỗi kịch bản kiểm tra `SHOW ENGINE INNODB STATUS` → mục *LATEST DETECTED DEADLOCK* phải trống.
- [ ] T1 200 SV khác nhau điểm danh cùng lúc → đúng 200 bản ghi, 0 lỗi 5xx, p95 < 1 s.
- [ ] T2 Cùng 1 SV gửi 20 check-in song song → **đúng 1** bản ghi, mọi phản hồi 200/409, **không có 500**.
- [ ] T3 200 SV `join` + `GET attempts/me` + 50 lần `saveAnswer` mỗi SV song song → không deadlock, không mất đáp án.
- [ ] T4 Đua `saveAnswer` với `submitExam` 1000 vòng → không có đáp án lưu sau khi chấm; trạng thái không bao giờ quay ngược về `IN_PROGRESS`.
- [ ] T5 `endExam` với 300 lượt → thời gian, một bài lỗi không ảnh hưởng bài khác.
- [ ] T6 Hai ca đồng thời, hai mã khác nhau → `resolve` đúng ca; nhập sai mã 11 lần/phút → 429.
- [ ] T7 Họ tên sai/MSSV sai → không tạo bản ghi, thông báo chung, không lộ MSSV tồn tại.
- [ ] T8 Reload (F5), đóng/mở lại tab, tắt Wi-Fi 30 s trong lúc làm bài, kill trình duyệt Android → không mất đáp án đã điền.
- [ ] T9 **E2E qua tunnel thật** từ điện thoại dùng 4G: Android Chrome, iPhone Safari, laptop Chrome/Edge/Firefox; mở link trong Zalo → hiện màn chặn R3.2; GPS hoạt động; QR xoay đúng.
- [ ] T10 Chạy tải qua URL công khai (không chỉ localhost) để thấy giới hạn thật của tunnel + đường truyền nhà; ghi kết quả và khuyến nghị số SV tối đa.

### R9 — 🔒 GO-LIVE GATE (HOÃN — chỉ làm khi chủ dự án gõ "KÍCH HOẠT R9")
Hiện đang demo nên chưa sửa. Khi hệ thống ra internet, các mục sau **bắt buộc xong trước buổi thi/điểm danh thật**:
- [ ] R9.1 `JWT secret` lấy từ biến môi trường (≥ 32 byte ngẫu nhiên); profile `tunnel/prod` **không khởi động** nếu còn giá trị mặc định.
- [ ] R9.2 DB: tạo user riêng quyền tối thiểu (không dùng `root`), mật khẩu mạnh từ env, MySQL chỉ bind `127.0.0.1`; bật `useSSL` nếu DB không cùng máy.
- [ ] R9.3 CORS: bỏ `allowedOriginPatterns("*")` + `allowCredentials(true)`; WebSocket `allowedOrigins` = đúng tên miền. Khoá `app.public.allowed-hosts` theo `PUBLIC_BASE_URL`. Với Quick Tunnel, `allowed-hosts` = mẫu `*.trycloudflare.com`.
- [ ] R9.4 **WebSocket phân quyền**: bắt buộc xác thực ở `CONNECT`; kiểm tra quyền ở `SUBSCRIBE` (SV chỉ nhận topic lượt thi của mình; GV chỉ topic của mình/sở hữu; SV không subscribe được kênh GV). Có test tự động.
- [ ] R9.5 Bí mật: `.env` + `.gitignore`; xoá `keystore.p12`, mật khẩu `changeit/123456` khỏi repo, xoay khoá nếu đã lộ; đổi mật khẩu tài khoản mẫu; log không ghi token.
- [ ] R9.6 Header bảo mật: `X-Content-Type-Options`, `Referrer-Policy`, `frame-ancestors 'none'`, CSP cơ bản; lỗi API không lộ stack trace; tắt Swagger/actuator nhạy cảm.
- [ ] R9.7 Cloudflare (cấu hình ở dashboard, hướng dẫn trong `docs/10`): rate limiting rule cho `/api/v1/public/*`, Bot Fight Mode, tuỳ chọn **Turnstile** ở form điểm danh/vào thi, tuỳ chọn Cloudflare Access cho khu vực GV/Admin.
- [ ] R9.8 Sao lưu: `mysqldump` hằng ngày và **trước mỗi kỳ thi**; kịch bản khôi phục đã thử một lần.

### R11 — Xác minh khuôn mặt khi điểm danh và vào thi (B6, D5)
**Đã chốt**: biện pháp **răn đe**, chấp nhận không chống được mọi kiểu gian lận. **Không** có kiểm tra sống động (quay trái, chớp mắt…), **không** có bước GV xem/duyệt ảnh đăng ký. Nguyên tắc: **hệ thống tự động so khớp; không ai (GV, ADMIN, SV) xem được ảnh/vector khuôn mặt qua UI hay API.** Nhận nhầm hoặc không nhận ra → SV báo trực tiếp, GV sửa tay trạng thái (R11.9).

- [ ] R11.1 **Lưu trữ ẩn**: ảnh đăng ký (lần quét đầu) và vector đặc trưng lưu **mã hoá AES-GCM** (ảnh dạng file dưới `data/face/`, vector trong DB). Khoá `FACE_DATA_KEY` từ env; thiếu thì tự sinh `data/face/.key` ở lần chạy đầu (ghi cảnh báo log, thêm vào `.gitignore`). **Không có endpoint nào trả ảnh hoặc vector** (kể cả cho GV/ADMIN), DTO không chứa, ảnh không vào file xuất, không ghi vào log. Các lần quét sau **không lưu ảnh**, chỉ lưu `face_check` (kết quả + điểm). Lý do giữ ảnh đăng ký: tính lại vector khi đổi mô hình.
- [ ] R11.2 **`face-service` bằng Python (đã chốt)**: FastAPI + ONNX Runtime (CPU), chỉ lắng nghe `127.0.0.1:8099`, Spring gọi kèm secret nội bộ, chạy nhiều worker (`app.face.python-workers`). Thư mục `face-service/` có `main.py`, `requirements.txt`, `README.md`; script `run-face-service.bat/.sh` tự tạo venv, cài thư viện và chạy. Chức năng: phát hiện **đúng 1 mặt** (0 hoặc ≥2 → từ chối), kiểm tra chất lượng cơ bản (sáng, nét, kích thước mặt), trích vector, so khớp cosine. **Không** anti-spoof/liveness. Mô hình tải về riêng: **agent không được tự bịa đường dẫn/link tải**; nếu không tải được thì ghi hướng dẫn cho chủ dự án trong `README.md`. Kiểm tra và ghi lại giấy phép từng mô hình (*Quyết định* trong `ARCHITECTURE.md`). Spring dùng timeout ~3 s, giới hạn đồng thời `app.face.max-concurrency`, vượt → 503 `Retry-After` (UI tự thử lại). Khi `face-service` không chạy: tính năng ở trạng thái `UNAVAILABLE`, điểm danh/thi **vẫn nhận** và ghi `FACE_MISSING` (không làm kẹt cả lớp), GV thấy cảnh báo. Đo benchmark, mục tiêu p95 < 500 ms/lần xác minh; chưa đạt thì giảm số khung/độ phân giải.
- [ ] R11.3 **Đăng ký tự động**: lần đầu của cặp (MSSV, giảng viên), sau B1 + GPS, hệ thống quét mặt, chất lượng đạt thì lưu luôn (`face_profile.status=ACTIVE`); buổi đó điểm danh bình thường, `face_status=ENROLLED`. Chất lượng kém quá `max-attempts` lần → `FACE_MISSING`.
- [ ] R11.4 **Chụp & gửi**: camera trước, chụp ~3 khung trong ~2 giây (không yêu cầu hành động nào), nén JPEG ~480 px, gửi kèm `checkInTicket`/`attemptToken` (gắn MSSV + buổi/đề, dùng một lần — chỉ để không gửi lại được request cũ). Server chọn khung tốt nhất rồi so khớp.
- [ ] R11.5 **Xác minh mỗi lần**: điểm danh = so khớp với mẫu đã đăng ký (sau B1 + GPS). Thi = **bắt buộc khi vào thi**; GV có thể bật `face_recheck_count` 0–5 lần quét lại ngẫu nhiên trong giờ thi (mặc định 0; thất bại chỉ gắn cờ + báo GV, không đá khỏi bài). `match-threshold`: agent **không tự bịa số**, đặt giá trị khởi đầu theo tài liệu mô hình, ghi `[ASSUMPTION]`, hiệu chỉnh ở R11.10.
- [ ] R11.6 **Trạng thái** (nhãn đúng trên UI, Excel/PDF/Word):
  - Đạt → luồng bình thường (`PRESENT/LATE` theo giờ + GPS).
  - **Không quét được** (từ chối quyền camera, không có camera, trình duyệt không hỗ trợ, chất lượng kém, `face-service` không chạy) → **`FACE_MISSING` = "Thiếu quét khuôn mặt"**.
  - Quét nhưng không khớp → **`FACE_FAILED` = "Khuôn mặt không khớp"**; GV thấy điểm số, **không thấy ảnh**.
  - Được miễn (R11.9) → `FACE_EXEMPT` = "Miễn quét", các bước khác vẫn áp dụng.
  - `FACE_MISSING/FACE_FAILED` xử lý như `PENDING`: **GV bắt buộc chọn trạng thái thủ công mới *Chốt* được** (§3.12); file xuất ghi "Thiếu quét khuôn mặt" cho tới khi GV xử lý; sửa → `audit_log` có lý do. Thi: `HOLD` + lý do, GV *Cho phép vào / Từ chối*.
  - Tối đa `app.face.max-attempts` lần thử / buổi (có giãn cách); vượt → `FACE_MISSING`.
- [ ] R11.7 **Ghi nhận thiết bị xuyên buổi** theo B3: bảng `student_device` (thiết bị đầu tiên + các thiết bị đã thấy); buổi đầu ghi tự động; thiết bị khác cho MSSV đã có → cờ `NEW_DEVICE` + WS `DEVICE_ALERT` (không chặn, **không duyệt thiết bị**); vào lại thi từ thiết bị/URL mới được sau B1 + quét mặt lại; SV đang `FACE_EXEMPT` đổi thiết bị cần GV mở khoá (`DEVICE_MISMATCH` + NEW-018). **Không làm** `DeviceApprovalList`, `/devices/**`, cột `approved`, công tắc `cross-session-enforce`.
- [ ] R11.8 **UI quét mặt (SV)**: hướng dẫn ngắn (đủ sáng, nhìn thẳng, bỏ khẩu trang/kính râm); dùng màn chặn R3.2 cho HTTPS/trình duyệt nhúng/**quyền camera bị từ chối** (hướng dẫn bật theo Android/iOS/Windows/macOS); laptop dùng webcam, iPhone Safari qua HTTPS; hạ độ phân giải trên máy yếu; **không ghi video**; `track.stop()` ngay khi xong. Dòng thông báo cố định: "Việc quét mặt do hệ thống tự động xác nhận; giảng viên không xem được ảnh của bạn." Khi không khớp: "Hệ thống chưa nhận ra bạn. Hãy báo giảng viên để xác nhận trực tiếp."
- [ ] R11.9 **Màn "Khuôn mặt" cho GV (không hiển thị ảnh)**:
  - Danh sách SV của lớp + trạng thái: *Chưa đăng ký / Đã đăng ký / Đang được miễn*.
  - Danh sách `FACE_MISSING/FACE_FAILED` của buổi/đề hiện tại kèm điểm số + nút **đặt trạng thái thủ công** (lý do bắt buộc) — dùng khi SV báo trực tiếp.
  - **Reset ảnh**: xoá ảnh + vector đã đăng ký của SV (đặt `DELETED`) → lần điểm danh/vào thi kế tiếp SV **đăng ký lại như buổi đầu**.
  - **Miễn quét** (hỏng camera, ngoại lệ): chọn phạm vi `UNTIL_REMOVED` (đến khi bỏ miễn) | `SESSION`/`EXAM` (chỉ buổi/đề này) — **mặc định `SESSION`/`EXAM` theo ngữ cảnh, GV chọn `UNTIL_REMOVED` khi cần** (chốt 2026-10-27) — lý do bắt buộc, hạn tuỳ chọn. Trong thời gian miễn SV vẫn qua B1 + GPS + thiết bị, chỉ bỏ bước mặt; bản ghi `face_status=FACE_EXEMPT`. Có nút **Bỏ miễn**.
  - Có thể thao tác ngay từ dòng của SV trong bản ghi điểm danh/lượt thi.
  - Mọi thao tác phá huỷ có hộp thoại xác nhận (§3.10), ghi `audit_log` (ai, khi nào, SV nào, lý do — §3.11), có tác dụng ngay theo realtime (§3.2). Chỉ GV sở hữu lớp; ADMIN không có quyền (§3.6).
- [ ] R11.10 **Hiệu chỉnh ngưỡng**: 1–2 buổi thử với người thật để xem phân bố điểm khớp và tỉ lệ từ chối nhầm, rồi chọn `match-threshold`; ghi kết quả THẬT vào `docs/09`.
- [ ] R11.11 **Hiệu năng**: tính năng tăng tải CPU lên máy chạy server; có hàng đợi, thông báo "đang xử lý…", tự thử lại khi 503; đo ở T14.
- [ ] R11.12 Ghi vào `docs/02`: khuôn mặt là biện pháp răn đe, chủ dự án chấp nhận giới hạn; sai sót được xử lý bằng cách GV sửa tay sau khi SV báo trực tiếp.
- [ ] R11.13 **Kịch bản kiểm thử**:
  - T19 (R12): xem E33–E38 ở `docs/09` §7.3.
  - T11 Đăng ký tự động ở buổi đầu → buổi sau quét đạt.
  - T12 Người khác dùng MSSV đã đăng ký → `FACE_FAILED`, GV thấy điểm số, không thấy ảnh.
  - T14 100 SV quét cùng lúc → không sập, vượt giới hạn trả 503 và UI tự thử lại; đo p95.
  - T15 Từ chối quyền camera → `FACE_MISSING`; file xuất ghi "Thiếu quét khuôn mặt"; không *Chốt* được tới khi GV xử lý.
  - T16 `face-service` tắt → `UNAVAILABLE`, lớp vẫn điểm danh được, mọi người ghi `FACE_MISSING`.
  - T17 Reset ảnh → ảnh/vector bị xoá, lần sau đăng ký lại được; Miễn quét theo từng phạm vi (hết hạn, bỏ miễn) đúng; có `audit_log`.
  - T18 **Tự động quét toàn bộ endpoint/DTO**: không có đường nào trả ảnh/vector khuôn mặt cho GV, ADMIN hay SV.

### R12 — Rà soát lịch sử thiết bị & khuôn mặt trước khi chốt (B7, D10)
Làm sau R11. Áp dụng cho **điểm danh và thi** (đã chốt 2026-10-28); hiển thị **chỉ** ở màn Rà soát của GV chủ lớp — điểm danh: tab "Lịch sử" của buổi + "Rà soát học phần" tăng dần theo buổi tới đủ `total_sessions`; thi: màn giám sát/chấm của từng đề. Sau khi lớp hoàn thành: **chỉ đọc, không ẩn**. Không xuất file, không ảnh/vector.
- [ ] R12.1 Cột `attendance_record.device_label VARCHAR(60) NULL` và `device_changed TINYINT(1) NOT NULL DEFAULT 0` (thêm `exam_attempt.device_label VARCHAR(60) NULL` và `exam_attempt.device_changed TINYINT(1) NOT NULL DEFAULT 0`). Server suy `device_label` từ User-Agent (hệ điều hành + trình duyệt, vd "iPhone · Safari"); `device_changed=1` khi `deviceId` khác thiết bị đầu tiên của SV (`student_device`, thiết bị gắn ở `first_session_id`). Ghi cùng lần ghi bản ghi điểm danh (một lần ghi — A16); với thi ghi lúc `joinExam`/vào lại.
- [ ] R12.2 `face_check` ghi **mọi** lần thử (kind, ref_id, student_code, kết quả, điểm, thời điểm) — đây là nguồn lịch sử khuôn mặt; thêm index `(student_code, kind, created_at)` và `(kind, ref_id)`. Reset ảnh / Miễn quét **không xoá** `face_check`.
- [ ] R12.3 `HistoryService` + 4 endpoint: lịch sử theo buổi, ma trận học phần, chi tiết một SV, **lịch sử theo đề** (`GET /exams/{id}/review-history`: mỗi lượt thi gồm máy, `device_changed`, kết quả khuôn mặt lúc vào + các lần quét lại); ghi vào `docs/04` §10.8 khi làm. Chỉ GV sở hữu lớp (`assertOwner`); ADMIN/MANAGER → 403; **không trường ảnh/vector** (thêm vào quét T18). Một truy vấn join, không N+1; tối đa `total_sessions` cột × sĩ số hàng.
- [ ] R12.4 **Thông báo thiết bị đổi**: SV điểm danh bằng thiết bị khác thiết bị đầu tiên → WS `DEVICE_ALERT {kind: NEW_DEVICE, message: "Thiết bị đã thay đổi so với lần đầu"}` tới GV **đang xem buổi đó** (`/topic/attendance/{sessionId}`): toast + huy hiệu trong bảng live. Không chặn SV, không cần GV duyệt. Với **thi**: khi SV vào thi bằng thiết bị khác thiết bị đầu tiên, cùng thông báo này gửi tới GV đang xem màn giám sát của đề (kênh giám sát hiện có). Vẫn ghi lịch sử (`device_changed=1`) dù lúc đó không có GV nào đang xem.
- [ ] R12.5 FE: tab "Lịch sử" trong màn buổi (`OPEN/REVIEW`, trước *Chốt*) + màn "Rà soát học phần" (ma trận SV × buổi); ô có biểu tượng khuôn mặt (Khớp xanh · Không khớp đỏ · Thiếu quét xám · Miễn quét tím · Đăng ký lần đầu xanh dương) và biểu tượng máy (⚠ "Thiết bị đã thay đổi so với lần đầu"); ngăn kéo chi tiết từng SV (có thêm mục **"Các bài thi"**); màn giám sát/chấm của đề có cột/tab "Máy & khuôn mặt" (Khớp/Không khớp/Thiếu quét/Miễn quét + ⚠ đổi thiết bị + các lần quét lại); lớp hoàn thành → chỉ đọc; **không** nút xuất, **không** ảnh.
- [ ] R12.6 Kiểm thử E33–E38 (`docs/09` §7.3) **+ thêm kịch bản cho lịch sử thi** (E39): lượt thi vào bằng thiết bị khác → GV đang xem nhận thông báo + `device_changed=1`; lịch sử gồm cả các lần quét lại trong giờ thi; lớp hoàn thành → màn chỉ đọc, không ẩn.

### R10 — Tài liệu (làm cuối mỗi phase, tổng rà ở đây)
- [ ] R10.1 `docs/02` (B1–B5 + ngoại lệ QR xoay so với §3.12), `docs/04` (endpoint mới: `public/join/resolve`, `public/diagnostics`, `public/health`, trường mới), `docs/06` (sự kiện WS mới), `docs/08` (phase R), `docs/09` (kịch bản T1–T10), `ARCHITECTURE.md` (quy ước thứ tự khoá, `ClientIpResolver`, `active_join_code`, chế độ tunnel), `SQL-NOTES.md`, `CHANGELOG.md`, bảng *Tính năng do agent bổ sung* (`NEW-xxx`).
- [ ] R10.2 Chừa chỗ cho `docs/10-tunnel-setup.md` (chủ dự án sẽ nhận hướng dẫn cài đặt từng bước riêng). Agent chỉ tạo mục lục rỗng, không tự bịa lệnh cài đặt.

---

## 4. Tổng hợp thay đổi DB (để agent đồng bộ `schema.sql` + `SQL-NOTES.md` + `SchemaPatch`)

| Bảng | Thay đổi |
|---|---|
| `attendance_session` | `qr_rotate_seconds INT NOT NULL DEFAULT 30`, `allow_manual_code TINYINT(1) NOT NULL DEFAULT 1`, `room_label VARCHAR(80) NULL`, `desktop_policy VARCHAR(10) NOT NULL DEFAULT 'PENDING'` |
| `exam` | `allow_manual_code`, `room_label`, `desktop_policy` (như trên); `scoring_mode` chỉ khi R5.5 được xác nhận; **bỏ cột `allow_unlisted`** (R1.8) |
| `attendance_record` | `device_class VARCHAR(10) NULL`, `device_label VARCHAR(60) NULL`, `device_changed TINYINT(1) NOT NULL DEFAULT 0`, `version BIGINT NOT NULL DEFAULT 0`; **bỏ `is_guest`** (R1.8) |
| `exam_attempt` | `device_class`, `version`, `first_join_ip VARCHAR(45)`, `first_join_ua VARCHAR(255)`, `device_changed TINYINT(1) NOT NULL DEFAULT 0` |
| `attempt_answer` | `client_seq BIGINT NOT NULL DEFAULT 0` |
| bảng mới `active_join_code` | `code CHAR(6) PK`, `kind VARCHAR(12)`, `ref_id BIGINT`, `created_at DATETIME(3)` |
| `attendance_record` / `exam_attempt` (mặt) | `face_status VARCHAR(16) NULL` (`OK/ENROLLED/FACE_MISSING/FACE_FAILED/FACE_EXEMPT`), `face_score DECIMAL(5,4) NULL` | — thêm `exam_attempt.device_label VARCHAR(60) NULL`, **bỏ `exam_attempt.is_guest`** (R1.8); `face_check` index `(student_code, kind, created_at)`, `(kind, ref_id)` (R12.2)
| bảng mới `face_profile` | `id`, `student_code`, `teacher_id`, `image_path` (file mã hoá), `template_enc VARBINARY`, `enc_iv`, `model_version`, `status` (`ACTIVE/DELETED`), `enrolled_at`; `UNIQUE (student_code, teacher_id)`. **Không có API trả ảnh/vector.** |
| bảng mới `face_check` | `id`, `kind`, `ref_id`, `student_code`, `result`, `face_score`, `flags`, `model_version`, `created_at` (**không lưu ảnh** của các lần quét sau) |
| bảng mới `student_device` | `id`, `student_code`, `teacher_id`, `device_id`, `device_label VARCHAR(60) NULL`, `first_session_id`, `created_at`; `UNIQUE (student_code, teacher_id, device_id)` (**không có cột `approved`** — không duyệt thiết bị) |
| bảng mới `face_exemption` | `id`, `student_code`, `teacher_id`, `scope` (`UNTIL_REMOVED/SESSION/EXAM`), `ref_id NULL`, `reason`, `created_by`, `created_at`, `expires_at NULL`, `removed_at NULL` |

## 5. Cấu hình mới (`application.properties` / env)
`app.rate-limit.public-per-minute`, `app.rate-limit.join-fail-per-minute`, `app.exam.essay-max-chars=20000`, `app.public.allowed-hosts`, `PUBLIC_BASE_URL`, `BIND_ADDRESS`, `app.qr.rotate-default-seconds=30`. Khuôn mặt: `app.face.enabled=true`, `app.face.service-url=http://127.0.0.1:8099`, `app.face.service-secret` (env), `FACE_DATA_KEY` (env; thiếu thì tự sinh `data/face/.key` lần chạy đầu), `app.face.match-threshold`, `app.face.max-attempts=5`, `app.face.max-concurrency=<số core>`, `app.face.python-workers=2`, `app.face.recheck-default=0`. **[D7]** Không có cấu hình `app.device.*` (bỏ công tắc `cross-session-enforce`).

## 6. Quyết định đã chốt & câu hỏi mở
**Đã chốt**: (1) `MULTIPLE` giữ tất cả-hoặc-không (R5.5). (2)(3) Dung sai GPS không quá gấp đôi bán kính; vùng đệm → `PENDING`, ngoài gấp đôi → `UNEXCUSED` (R1.6, R7.11). (4) Chỉ Quick Tunnel miễn phí, không tên miền (R7). (5) Quét mặt mỗi lần điểm danh/thi, đăng ký tự động ở lần đầu, **không** kiểm tra sống động, **không** GV duyệt ảnh, ảnh không ai xem được; thiếu quét → GV chỉnh tay; có **Reset ảnh** và **Miễn quét**; dịch vụ nhận diện bằng **Python** (R11). (6) `HOLD` hết giờ → `NOT_ADMITTED` (R5.7). (7) Xoá hoàn toàn vãng lai, kể cả `is_guest` (R1.8). (8) Lịch sử thiết bị + khuôn mặt để rà soát cho điểm danh **và thi**, lớp hoàn thành → chỉ đọc, không ẩn; đổi thiết bị chỉ thông báo (R12). (9) **Bỏ hẳn** nhánh duyệt thiết bị và công tắc `cross-session-enforce` (D7).

**Câu hỏi mở — đã chốt 2026-10-27** (chi tiết `ARCHITECTURE.md` §16; các mục dưới là bản rút gọn):
1. `match-threshold`: đặt **giá trị khởi đầu** theo tài liệu mô hình (`[ASSUMPTION]`), hiệu chỉnh sau khi thử với người thật (R11.10).
2. Quick Tunnel đủ cho bao nhiêu SV đồng thời — **quyết định sau T10**; nếu không đủ thì cân nhắc phương án khác (ví dụ tunnel có địa chỉ cố định hoặc đặt server ở nơi có IP công khai).
3. Phạm vi miễn quét mặc định: **`SESSION`/`EXAM`** (chỉ buổi/đề này); GV chọn `UNTIL_REMOVED` khi cần.
4. Xoá hoàn toàn vãng lai: bỏ `exam.allow_unlisted`, `is_guest` (cả hai bảng) và mọi mã liên quan (R1.8).
5. Không làm màn đồng ý khuôn mặt; xoá bằng **Reset ảnh** của GV.
6. GPS cho thi: `d ≤ r` vào thi; `r < d ≤ 2r` và `d > 2r` → `HOLD` cho GV quyết, không tự từ chối.
7. Giữ quy tắc "chưa dùng thật trước R9" (xem R9 và `ARCHITECTURE.md` §15).
