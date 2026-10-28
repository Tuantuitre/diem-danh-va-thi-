# PHỤ LỤC AGENT PROMPT — Đợt R: Review, Vào phòng, Đồng thời, Go-live qua Cloud Tunnel

> Phụ lục của `AGENT_PROMPT.md`. Mọi quy tắc cứng §3, quy trình tài liệu §4, DoD §5 **vẫn áp dụng**, trừ các mục được ghi đè ở §1 dưới đây.
> Thêm các phase R1–R12 vào cuối `docs/08-development-plan.md` (checkbox, làm tuần tự).
> **Ưu tiên khi mâu thuẫn (A40)**: Khi file này (`AGENT_PROMPT_PHU_LUC_R.md`) và `ARCHITECTURE.md` mâu thuẫn với `docs/01–09` hoặc phần code đã viết trước đó (ví dụ R1.1–R1.3 cũ), thì **phụ lục này và `ARCHITECTURE.md` thắng**. Code cũ không khớp logic phải được **ghi đè và xoá hẳn logic cũ**, không giữ tương thích ngược.

## 0. Prompt khởi động (dán vào MỖI phiên mới)
```
Đọc AGENT_PROMPT.md, AGENT_PROMPT_PHU_LUC_R.md, ARCHITECTURE.md và 30 dòng đầu CHANGELOG.md.
Mở docs/08-development-plan.md, tiếp tục từ task R#.# chưa tick đầu tiên.
Tuân thủ §3 của AGENT_PROMPT.md và §1 của phụ lục (mục ghi đè). Xong mỗi task: tick, cập nhật
ARCHITECTURE + CHANGELOG (+ SQL-NOTES/schema.sql/SchemaPatch nếu đổi DB), commit, rồi mới sang task kế.
Thứ tự làm: R1 → R6, rồi R11 (khuôn mặt), rồi R7 (tunnel), R8 (kiểm thử), R10 (tài liệu). R9 hoãn.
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
| D7 *(cập nhật 2026-10-28)* | B3 / R11.7: thiết bị lạ → `NEW_DEVICE` + bắt buộc quét mặt + GV duyệt | **Bỏ hẳn nhánh duyệt thiết bị (`cross-session-enforce`)**: không có công tắc `app.device.cross-session-enforce`, không có màn/API duyệt thiết bị (`DeviceApprovalList`, `/devices/**`), không có cột `approved` trong `student_device`. Khi SV dùng máy khác lần đầu: chỉ gắn cờ thông tin `NEW_DEVICE` (“Thiết bị đã thay đổi so với lần đầu”), báo cho GV đang xem qua WS `DEVICE_ALERT` và ghi vào lịch sử rà soát (B7/R12). **Ngoại lệ duy nhất giữ lại**: SV **đang được miễn quét mặt (`FACE_EXEMPT`)** mà đổi thiết bị thì **GV phải mở khoá** (vì không còn khuôn mặt để kiểm). |
| D8 *(bổ sung 2026-10-28)* | Đã bỏ vãng lai trên UI nhưng còn cột DB cũ | **Gỡ hẳn 3 cột vãng lai trên DB cũ (`SchemaPatch`)**: (1) xoá bản ghi điểm danh vãng lai (`DELETE FROM attendance_record WHERE is_guest = 1`), chuyển từ `AttendanceWalkInCleanup` vào bước nâng cấp rồi xoá class đó; (2) giữ lại các dòng `exam_attempt` cũ (để không mất bài/điểm đã làm); (3) `DROP COLUMN` cả 3 cột `exam.allow_unlisted`, `attendance_record.is_guest`, `exam_attempt.is_guest`. Nhắc sao lưu DB (`mysqldump -u root -p <tên_db> > backup.sql`) trước khi chạy bản mới. |
| D9 *(bổ sung 2026-10-28)* | Chưa có màn rà soát tổng hợp xuyên buổi/đề | **Thêm Lịch sử rà soát (B7 / R12) cho cả điểm danh và thi**: Điểm danh hiển thị ma trận tăng dần theo buổi; Thi hiển thị lịch sử theo từng đề (gồm cả các lần quét lại ngẫu nhiên trong giờ thi, thêm cột `exam_attempt.device_changed` và endpoint lịch sử theo đề), hiện trên màn chấm điểm trước khi *Chốt điểm* và trong ngăn kéo chi tiết từng SV ("Các bài thi" cạnh phần điểm danh). Khi lớp chuyển sang trạng thái `COMPLETED` (Đã hoàn thành), màn rà soát **chỉ đọc, không ẩn đi**. |

Các quy tắc DB giữ nguyên: chỉ `schema.sql` + `sample-data.sql` + `SQL-NOTES.md`; không Flyway; `ddl-auto=validate`. Cột/bảng mới: sửa `schema.sql`, ghi `SQL-NOTES.md`, **và** thêm vào `SchemaPatch` theo mẫu hiện có (kiểm tra `information_schema`) để DB cũ tự cập nhật khi khởi động.

---

## 2. Luật nghiệp vụ bất biến mới (viết vào `docs/02-business-rules.md`)

- **B1 – Định danh bắt buộc**: điểm danh và vào thi đều phải nhập **MSSV + họ tên khớp danh sách** (lớp/lớp học phần). So khớp họ tên sau chuẩn hoá: Unicode NFC → trim → gộp khoảng trắng → không phân biệt hoa/thường → bỏ dấu tiếng Việt (`đ→d`). MSSV: UPPER + trim (giữ như hiện tại). Sai → **một** thông báo chung "Thông tin không khớp danh sách lớp" — không tiết lộ trường nào sai, không tiết lộ MSSV có tồn tại hay không. Sai không tạo bản ghi nào.
- **B2 – Sức chứa**: mỗi SV **tối đa 1 bản ghi / buổi** và **1 lượt / đề**; tổng bản ghi ≤ sĩ số danh sách. Không còn SV vãng lai. Đảm bảo 3 lớp: service, `UNIQUE` ở DB, gửi lặp = **idempotent** (trả lại bản ghi hiện có, không lỗi 500).
- **B3 – Một SV một thiết bị (xuyên buổi)**: buổi đầu tiên thiết bị điểm danh cho MSSV nào thì **gắn thiết bị với MSSV đó** (bảng `student_device`, không có cột `approved`). Các buổi sau, khi SV dùng thiết bị khác lần đầu → chỉ gắn cờ thông tin `NEW_DEVICE` (“Thiết bị đã thay đổi so với lần đầu”), báo cho GV đang xem qua WS `DEVICE_ALERT` và ghi vào lịch sử rà soát (B7/R12); **không** chặn và **không** bắt GV duyệt thiết bị mới. Một thiết bị nhiều MSSV → cờ `DEVICE_DUP` (cờ **cộng dồn**, không bị ghi đè khi nâng cấp trạng thái). `deviceId` web (localStorage) đổi/giả được nên chỉ là tín hiệu; lớp chống gian lận chính là khuôn mặt (B6). **Ngoại lệ duy nhất**: SV **đang được miễn quét mặt (`FACE_EXEMPT`)** mà đổi thiết bị thì **GV phải mở khoá** (điểm danh: `PENDING` + `NEW_DEVICE`; thi: `DEVICE_MISMATCH` + NEW-018) vì không còn khuôn mặt để kiểm.
- **B4 – Nhiều ca cùng lúc**: mỗi buổi/đề có **mã phòng 6 số duy nhất trong toàn hệ thống** (xem R2). Sau khi nhập mã hoặc quét QR, SV phải thấy rõ **Môn – Lớp – Ca/Phòng** và xác nhận trước khi nhập MSSV.
- **B5 – Vào lại bài thi không bị chặn**: nếu đã có lượt thi của (đề, MSSV) thì vào lại để làm tiếp **không** bị giới hạn "vào muộn". Giới hạn `late_join_minutes` chỉ áp cho lượt **mới**.
- **B6 – Xác minh khuôn mặt**: điểm danh và vào thi đều phải mở camera quét mặt. Lần đầu = **đăng ký tự động**; các lần sau = so khớp với mẫu đã đăng ký. Không quét được → `FACE_MISSING` ("Thiếu quét khuôn mặt"); quét không khớp → `FACE_FAILED` ("Khuôn mặt không khớp"). Cả hai bắt GV xử lý thủ công (có `audit_log`): SV báo trực tiếp, GV sửa tay. GV có thể **reset ảnh** (cho quét lại) hoặc **miễn quét** (hỏng camera, ngoại lệ). Đây là biện pháp răn đe, không phải bảo đảm tuyệt đối; sai sót do GV sửa tay.
- **B7 – Lịch sử rà soát (điểm danh + thi)**:
  - **Điểm danh**: ma trận tăng dần theo buổi của lớp học phần (máy dùng, có đổi thiết bị so với lần đầu không, kết quả quét mặt Khớp / Không khớp / Thiếu quét / Miễn quét).
  - **Thi**: lịch sử theo từng đề (máy dùng, cột `device_changed`, kết quả quét mặt lúc vào thi và cả các lần quét lại ngẫu nhiên trong giờ thi `EXAM_RECHECK`), hiển thị ngay trên màn chấm điểm trước khi *Chốt điểm* (`FINALIZE`) và trong ngăn kéo chi tiết từng SV (mục **“Các bài thi”** cạnh phần điểm danh).
  - **Không** xuất ra file, **không** có ảnh/vector, chỉ GV chủ lớp xem.
  - Khi lớp/lớp học phần chuyển sang trạng thái `COMPLETED` (Đã hoàn thành): màn rà soát **chỉ đọc, không ẩn đi** (để tra cứu khi SV khiếu nại sau học kỳ).

---

## 3. Danh sách phase

### R1 — Định danh & sức chứa (B1, B2, B3)
- [ ] R1.1 `NameNormalizer` (package `common`): `normalize(String)` + `matches(a,b)` + unit test (có dấu/không dấu, hoa/thường, khoảng trắng thừa, `Đ/đ`, tên có nhiều từ).
- [ ] R1.2 `AttendanceCheckInService.checkIn`: bắt buộc `fullName`, so khớp theo B1 **trước** khi tạo bản ghi; lỗi chung `IDENTITY_MISMATCH`.
- [ ] R1.3 `ExamAttemptService.joinExam`: cùng quy tắc B1; nguồn danh sách = logic roster hiện có của đề. **Bỏ hẳn cột `exam.allow_unlisted`** (xoá khỏi entity/DTO/UI, `schema.sql`, `SchemaPatch` — chủ dự án chốt 2026-10-27).
- [ ] R1.4 Thiết bị khác cho cùng MSSV: trả 409 + sự kiện WS cho GV (B3). Sửa lỗi ghi đè `flags` khi nâng cấp `PENDING→đạt` (cộng dồn cờ).
- [ ] R1.5 Kiểm tra bất biến sức chứa (B2) + test: không thể có > sĩ số bản ghi; SV bị xoá khỏi danh sách giữa chừng → bản ghi được đánh dấu cho GV rà soát.
- [ ] R1.6 **Vùng đệm GPS (chủ dự án đã chốt: dung sai không quá gấp đôi bán kính)**. Gọi `r` = bán kính GV đặt, `d` = khoảng cách: `d ≤ r` → đạt; `r < d ≤ 2r` → **`PENDING`** + cờ `OUT_OF_RANGE_NEAR` (GV quyết); `d > 2r` → **`UNEXCUSED`** tự động + cảnh báo SV (vẫn điểm danh lại được để nâng cấp nếu vào lại vùng). Sai số GPS báo cáo > `geo_max_accuracy_m` → `PENDING` như cũ. Ví dụ `r = 20 m`: 15 m → đạt; 35 m → PENDING; 60 m → UNEXCUSED. `[ASSUMPTION]` chủ dự án sửa nếu hiểu sai "gấp đôi".
- [ ] R1.7 Frontend: 2 ô bắt buộc (họ tên, MSSV), trim, `autocomplete="off"`, hiển thị lỗi chung.
- [ ] R1.8 **Gỡ hẳn vãng lai trên DB cũ & code (`D8`)**: trong `SchemaPatch`, trước khi xoá cột, chạy `DELETE FROM attendance_record WHERE is_guest = 1` (xoá điểm danh người ngoài danh sách; chuyển từ `AttendanceWalkInCleanup` sang rồi xoá class `AttendanceWalkInCleanup`), giữ nguyên các dòng `exam_attempt` cũ (để không mất bài/điểm), sau đó `DROP COLUMN` cả 3 cột `exam.allow_unlisted`, `attendance_record.is_guest`, `exam_attempt.is_guest`. Xoá toàn bộ `isGuest`/`is_guest`/`allowUnlisted` khỏi entity, DTO, service, export, report, `schema.sql`, `sample-data.sql` và FE. Nhắc sao lưu DB (`mysqldump -u root -p <tên_db> > backup.sql`) trong `SQL-NOTES.md`.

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
- [ ] R11.7 **Gắn thiết bị xuyên buổi** theo B3 (D7 cập nhật 2026-10-28): bảng `student_device` (không có cột `approved`); buổi đầu gắn tự động; khi SV dùng thiết bị khác lần đầu → gắn cờ thông tin `NEW_DEVICE` (“Thiết bị đã thay đổi so với lần đầu”) + WS `DEVICE_ALERT` + ghi lịch sử rà soát (B7/R12); **bỏ hẳn** nhánh `cross-session-enforce=true`, không có màn/API duyệt thiết bị (`DeviceApprovalList`, `/devices/**`). **Ngoại lệ duy nhất**: SV đang `FACE_EXEMPT` đổi thiết bị thì cần GV mở khoá (`DEVICE_MISMATCH` + NEW-018 ở thi; `PENDING` + `NEW_DEVICE` ở điểm danh).
- [ ] R11.8 **UI quét mặt (SV)**: hướng dẫn ngắn (đủ sáng, nhìn thẳng, bỏ khẩu trang/kính râm); dùng màn chặn R3.2 cho HTTPS/trình duyệt nhúng/**quyền camera bị từ chối** (hướng dẫn bật theo Android/iOS/Windows/macOS); laptop dùng webcam, iPhone Safari qua HTTPS; hạ độ phân giải trên máy yếu; **không ghi video**; `track.stop()` ngay khi xong. Dòng thông báo cố định: "Việc quét mặt do hệ thống tự động xác nhận; giảng viên không xem được ảnh của bạn." Khi không khớp: "Hệ thống chưa nhận ra bạn. Hãy báo giảng viên để xác nhận trực tiếp."
- [ ] R11.9 **Màn "Khuôn mặt" cho GV (không hiển thị ảnh)**:
  - Danh sách SV của lớp + trạng thái: *Chưa đăng ký / Đã đăng ký / Đang được miễn*.
  - Danh sách `FACE_MISSING/FACE_FAILED` của buổi/đề hiện tại kèm điểm số + nút **đặt trạng thái thủ công** (lý do bắt buộc) — dùng khi SV báo trực tiếp.
  - **Reset ảnh**: xoá ảnh + vector đã đăng ký của SV (đặt `DELETED`) → lần điểm danh/vào thi kế tiếp SV **đăng ký lại như buổi đầu**.
  - **Miễn quét** (hỏng camera, ngoại lệ): chọn phạm vi `UNTIL_REMOVED` (đến khi bỏ miễn) | `SESSION`/`EXAM` (chỉ buổi/đề này) — **mặc định `SESSION`/`EXAM` theo ngữ cảnh, GV chọn `UNTIL_REMOVED` khi cần** (chốt 2026-10-27) — lý do bắt buộc, hạn tuỳ chọn. Trong thời gian miễn SV vẫn qua B1 + GPS + thiết bị, chỉ bỏ bước mặt; bản ghi `face_status=FACE_EXEMPT`. Có nút **Bỏ miễn**.
  - Có thể thao tác ngay từ dòng của SV trong bản ghi điểm danh/lượt thi.
  - Mọi thao tác phá huỷ có hộp thoại xác nhận (§3.10), ghi `audit_log` (ai, khi nào, SV nào, lý do — §3.11), có tác dụng ngay theo realtime (§3.2). Chỉ GV sở hữu lớp; ADMIN không có quyền (§3.6). Khi lớp học phần ở trạng thái `COMPLETED`, màn chỉ đọc (không sửa/reset/thêm miễn quét).
- [ ] R11.10 **Hiệu chỉnh ngưỡng**: 1–2 buổi thử với người thật để xem phân bố điểm khớp và tỉ lệ từ chối nhầm, rồi chọn `match-threshold`; ghi kết quả THẬT vào `docs/09`.
- [ ] R11.11 **Hiệu năng**: tính năng tăng tải CPU lên máy chạy server; có hàng đợi, thông báo "đang xử lý…", tự thử lại khi 503; đo ở T14.
- [ ] R11.12 Ghi vào `docs/02`: khuôn mặt là biện pháp răn đe, chủ dự án chấp nhận giới hạn; sai sót được xử lý bằng cách GV sửa tay sau khi SV báo trực tiếp.
- [ ] R11.13 **Kịch bản kiểm thử**:
  - T11 Đăng ký tự động ở buổi đầu → buổi sau quét đạt.
  - T12 Người khác dùng MSSV đã đăng ký → `FACE_FAILED`, GV thấy điểm số, không thấy ảnh.
  - T14 100 SV quét cùng lúc → không sập, vượt giới hạn trả 503 và UI tự thử lại; đo p95.
  - T15 Từ chối quyền camera → `FACE_MISSING`; file xuất ghi "Thiếu quét khuôn mặt"; không *Chốt* được tới khi GV xử lý.
  - T16 `face-service` tắt → `UNAVAILABLE`, lớp vẫn điểm danh được, mọi người ghi `FACE_MISSING`.
  - T17 Reset ảnh → ảnh/vector bị xoá, lần sau đăng ký lại được; Miễn quét theo từng phạm vi (hết hạn, bỏ miễn) đúng; có `audit_log`.
  - T18 **Tự động quét toàn bộ endpoint/DTO**: không có đường nào trả ảnh/vector khuôn mặt cho GV, ADMIN hay SV.

### R12 — Lịch sử rà soát thiết bị & khuôn mặt cho điểm danh và thi (B7, D9)
- [ ] R12.1 **Điểm danh (ma trận tăng dần theo buổi)**: API `GET /api/v1/face/review/course-sections/{courseSectionId}` trả danh sách buổi điểm danh + danh sách SV kèm ô rà soát từng buổi (máy dùng `device_class`, thiết bị có đổi so với lần đầu không `NEW_DEVICE`/`DEVICE_DUP`, kết quả quét mặt `OK/ENROLLED/FACE_FAILED/FACE_MISSING/FACE_EXEMPT`).
- [ ] R12.2 **Thi (lịch sử theo từng đề)**: thêm cột `device_changed TINYINT(1) NOT NULL DEFAULT 0` vào `exam_attempt` (ghi nhận thiết bị đổi so với lần đầu của SV). API `GET /api/v1/exams/{id}/review-history` (và `/api/v1/face/review/exams/{id}`) trả lịch sử từng lượt thi của đề: máy dùng, `deviceChanged`, kết quả quét mặt lúc vào thi và danh sách các lần quét lại ngẫu nhiên trong giờ thi (`EXAM_RECHECK`).
- [ ] R12.3 **Hiển thị trên màn Chấm điểm (`ExamGrading.vue`) & Ngăn kéo chi tiết SV**:
  - Trên màn chấm điểm của đề: hiển thị cột/bảng rà soát thiết bị & khuôn mặt (gồm cả `EXAM_RECHECK`) để GV xem trước khi bấm *Chốt điểm* (`FINALIZE`).
  - Trong ngăn kéo chi tiết từng SV ở màn Khuôn mặt / Rà soát: có mục **“Các bài thi”** cạnh phần **“Điểm danh”**.
- [ ] R12.4 **Khi lớp Đã hoàn thành (`COMPLETED`)**: màn rà soát vẫn mở để xem lại (phục vụ tra cứu khi SV khiếu nại sau học kỳ), nhưng ở chế độ **chỉ đọc** (không sửa trạng thái, không reset ảnh, không thêm/bỏ miễn quét). Không xuất ra file, không chứa ảnh/vector, chỉ GV chủ lớp xem.

### R10 — Tài liệu (làm cuối mỗi phase, tổng rà ở đây)
- [ ] R10.1 `docs/02` (B1–B7 + ngoại lệ QR xoay so với §3.12), `docs/04` (endpoint mới: `public/join/resolve`, `public/diagnostics`, `public/health`, `exams/{id}/review-history`, trường mới), `docs/06` (sự kiện WS mới), `docs/08` (phase R), `docs/09` (kịch bản T1–T10), `ARCHITECTURE.md` (quy ước thứ tự khoá, `ClientIpResolver`, `active_join_code`, chế độ tunnel, B7/R12, A40), `SQL-NOTES.md`, `CHANGELOG.md`, bảng *Tính năng do agent bổ sung* (`NEW-xxx`).
- [ ] R10.2 Chừa chỗ cho `docs/10-tunnel-setup.md` (chủ dự án sẽ nhận hướng dẫn cài đặt từng bước riêng). Agent chỉ tạo mục lục rỗng, không tự bịa lệnh cài đặt.

---

## 4. Tổng hợp thay đổi DB (để agent đồng bộ `schema.sql` + `SQL-NOTES.md` + `SchemaPatch`)

| Bảng | Thay đổi |
|---|---|
| `attendance_session` | `qr_rotate_seconds INT NOT NULL DEFAULT 30`, `allow_manual_code TINYINT(1) NOT NULL DEFAULT 1`, `room_label VARCHAR(80) NULL`, `desktop_policy VARCHAR(10) NOT NULL DEFAULT 'PENDING'` |
| `exam` | `allow_manual_code`, `room_label`, `desktop_policy` (như trên); `face_recheck_count TINYINT NOT NULL DEFAULT 0`; **bỏ cột `allow_unlisted`** (R1.3/R1.8) |
| `attendance_record` | `device_class VARCHAR(10) NULL`, `version BIGINT NOT NULL DEFAULT 0`; **xoá các dòng `is_guest=1` rồi bỏ cột `is_guest`** (R1.8) |
| `exam_attempt` | `device_class`, `version`, `first_join_ip VARCHAR(45)`, `first_join_ua VARCHAR(255)`, `device_changed TINYINT(1) NOT NULL DEFAULT 0` (R12.2); **giữ dòng cũ và bỏ cột `is_guest`** (R1.8) |
| `attempt_answer` | `client_seq BIGINT NOT NULL DEFAULT 0` |
| bảng mới `active_join_code` | `code CHAR(6) PK`, `kind VARCHAR(12)`, `ref_id BIGINT`, `created_at DATETIME(3)` |
| `attendance_record` / `exam_attempt` (mặt) | `face_status VARCHAR(16) NULL` (`OK/ENROLLED/FACE_MISSING/FACE_FAILED/FACE_EXEMPT`), `face_score DECIMAL(5,4) NULL` |
| bảng mới `face_profile` | `id`, `student_code`, `teacher_id`, `image_path` (file mã hoá), `template_enc VARBINARY`, `enc_iv`, `model_version`, `status` (`ACTIVE/DELETED`), `enrolled_at`; `UNIQUE (student_code, teacher_id)`. **Không có API trả ảnh/vector.** |
| bảng mới `face_check` | `id`, `kind`, `ref_id`, `student_code`, `result`, `face_score`, `flags`, `model_version`, `created_at` (**không lưu ảnh** của các lần quét sau) |
| bảng mới `student_device` | `id`, `student_code`, `teacher_id`, `device_id`, `device_label`, `first_session_id`, `created_at`, `last_seen_at`; `UNIQUE (student_code, teacher_id, device_id)` (**không có cột `approved`**) |
| bảng mới `face_exemption` | `id`, `student_code`, `teacher_id`, `scope` (`UNTIL_REMOVED/SESSION/EXAM`), `ref_id NULL`, `reason`, `created_by`, `created_at`, `expires_at NULL`, `removed_at NULL` |

## 5. Cấu hình mới (`application.properties` / env)
`app.rate-limit.public-per-minute`, `app.rate-limit.join-fail-per-minute`, `app.exam.essay-max-chars=20000`, `app.public.allowed-hosts`, `PUBLIC_BASE_URL`, `BIND_ADDRESS`, `app.qr.rotate-default-seconds=30`. Khuôn mặt: `app.face.enabled=true`, `app.face.service-url=http://127.0.0.1:8099`, `app.face.service-secret` (env), `FACE_DATA_KEY` (env; thiếu thì tự sinh `data/face/.key` lần chạy đầu), `app.face.match-threshold`, `app.face.max-attempts=5`, `app.face.max-concurrency=<số core>`, `app.face.python-workers=2`, `app.face.recheck-default=0`. *(Đã bỏ `app.device.cross-session-enforce`, D7).*

## 6. Quyết định đã chốt & câu hỏi mở
**Đã chốt**: (1) `MULTIPLE` giữ tất cả-hoặc-không (R5.5). (2)(3) Dung sai GPS không quá gấp đôi bán kính; vùng đệm → `PENDING`, ngoài gấp đôi → `UNEXCUSED` (R1.6, R7.11). (4) Chỉ Quick Tunnel miễn phí, không tên miền (R7). (5) Quét mặt mỗi lần điểm danh/thi, đăng ký tự động ở lần đầu, **không** kiểm tra sống động, **không** GV duyệt ảnh, ảnh không ai xem được; thiếu quét → GV chỉnh tay; có **Reset ảnh** và **Miễn quét**; dịch vụ nhận diện bằng **Python** (R11). (6) Bỏ nhánh duyệt thiết bị `cross-session-enforce`, chỉ giữ ngoại lệ cho SV đang `FACE_EXEMPT` (D7). (7) Gỡ hẳn 3 cột vãng lai trên DB cũ sau khi xoá `attendance_record` vãng lai và giữ `exam_attempt` (D8). (8) Lịch sử rà soát B7/R12 cho cả điểm danh và thi; lớp `COMPLETED` mở chỉ đọc, không ẩn (D9).

**Câu hỏi mở — đã chốt** (chi tiết `ARCHITECTURE.md` §16; các mục dưới là bản rút gọn):
1. `match-threshold`: đặt **giá trị khởi đầu** theo tài liệu mô hình (`[ASSUMPTION]`), hiệu chỉnh sau khi thử với người thật (R11.10).
2. Quick Tunnel đủ cho bao nhiêu SV đồng thời — **quyết định sau T10**; nếu không đủ thì cân nhắc phương án khác (ví dụ tunnel có địa chỉ cố định hoặc đặt server ở nơi có IP công khai).
3. Phạm vi miễn quét mặc định: **`SESSION`/`EXAM`** (chỉ buổi/đề này); GV chọn `UNTIL_REMOVED` khi cần.
4. Bỏ hẳn 3 cột vãng lai `exam.allow_unlisted`, `attendance_record.is_guest`, `exam_attempt.is_guest` (khớp họ tên + MSSV với danh sách là bắt buộc).
5. Không làm màn đồng ý khuôn mặt; xoá bằng **Reset ảnh** của GV.
6. GPS cho thi: `d ≤ r` vào thi; `r < d ≤ 2r` và `d > 2r` → `HOLD` cho GV quyết, không tự từ chối.
7. Giữ quy tắc "chưa dùng thật trước R9" (xem R9 và `ARCHITECTURE.md` §15).
8. Bỏ hẳn công tắc `cross-session-enforce` và màn duyệt thiết bị; chỉ thông báo `NEW_DEVICE` (ngoại lệ duy nhất: SV đang `FACE_EXEMPT` đổi thiết bị thì cần GV mở khoá).
9. Sau khi lớp chuyển sang `COMPLETED` (Đã hoàn thành): màn rà soát **chỉ đọc, không ẩn đi**.
