# 09 — Cấu hình, chạy LAN, kiểm thử

## 1. `application.properties` (mẫu)
```properties
server.port=${PORT:8088}
server.address=0.0.0.0
# HTTPS tự ký (bắt buộc cho Geolocation) — tạo keystore bằng tools/gen-cert (xem §3)
server.ssl.enabled=${SERVER_SSL_ENABLED:false}   # LAN: true + keystore (§3); profile tunnel: false (TLS ở Cloudflare)
server.ssl.key-store=file:./config/keystore.p12
server.ssl.key-store-type=PKCS12
server.ssl.key-store-password=${SSL_PASSWORD:changeit}
spring.application.name=qr-attend-exam

# --- MySQL (tài khoản root; tự tạo DB rỗng nếu chưa có) ---
spring.datasource.url=jdbc:mysql://localhost:3306/qr_attend_exam?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Ho_Chi_Minh&allowPublicKeyRetrieval=true&useSSL=false
spring.datasource.username=${DB_USER:root}
spring.datasource.password=${DB_PASSWORD:123456}
spring.datasource.hikari.maximum-pool-size=60

# --- JPA: ddl-auto=validate; SchemaPatch tự khởi tạo db/schema.sql + db/sample-data.sql khi DB trống ---
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.open-in-view=false
spring.jpa.properties.hibernate.jdbc.time_zone=Asia/Ho_Chi_Minh
spring.sql.init.mode=never

# --- Bảo mật ---
app.jwt.secret=${JWT_SECRET:<chuỗi hex mặc định trong application.properties — R9.1 sẽ bỏ khi KÍCH HOẠT R9>}
app.jwt.expire-hours=8

# --- Ứng dụng ---
app.public-base-url=${PUBLIC_BASE_URL:}        # trống = ưu tiên runtime tunnel URL → Origin/Forwarded → IPv4 LAN :8088
app.join-by-code-enabled=true                   # cho phép vào phòng bằng mã 6 số (/join, /j/:code)
app.attendance.penalty.late=0.5
app.attendance.penalty.excused=0.5
app.attendance.penalty.unexcused=1.0
app.attendance.default-sessions-per-credit=5
app.exam.heartbeat-timeout-seconds=20
app.exam.heartbeat-grace-seconds=45
app.attendance.geo.default-radius-m=20          # dùng chung cho điểm danh và thi
app.attendance.geo.max-accuracy-m=40
app.attendance.geo.min-radius-m=5
app.attendance.geo.max-radius-m=500
app.auth.max-failed-attempts=5
app.auth.lock-minutes=1,3,5,10,20
app.rate-limit.public-per-minute=10
app.face.enabled=true
app.face.service-url=${FACE_SERVICE_URL:http://127.0.0.1:8099}
app.face.match-threshold=${FACE_MATCH_THRESHOLD:0.55}
```
> Mật khẩu DB/secret là giá trị dev local. Khi triển khai thật ngoài LAN/Tunnel công cộng, đổi bằng biến môi trường và kích hoạt R9.

> **Đã đồng bộ code thực tế (2026-11-25)**: cổng mặc định `8088`, DB mật khẩu mặc định `123456`, tự động tạo schema + nạp dữ liệu mẫu qua `DatabaseConfig` & `SchemaPatch` khi DB trống, `app.join-by-code-enabled=true`, `app.attendance.geo.max-accuracy-m=40`, `app.face.match-threshold=0.55`, `RateLimitService` hoạt động trên toàn bộ endpoint công khai.

## 2. Chạy
```bash
# 1) DB: tự động khởi tạo khi chạy backend lần đầu trên MySQL trống (hoặc chạy tay xem database/SQL-NOTES.md)
# 2) Dev
cd backend  && ./mvnw spring-boot:run       # :8088 (Windows: .\mvnw.cmd spring-boot:run)
cd frontend && npm i && npm run dev         # :5173 (host 0.0.0.0, proxy /api /ws → :8088)
# 3) Local chạy lớp học (1 jar + tự in QR LAN trên CMD)
run-local.bat                               # hoặc build lại: run-local.bat build
# 4) Chạy kèm Cloudflare Quick Tunnel HTTPS cho điện thoại (4G / khác Wi-Fi)
run-tunnel.bat
```
SPA fallback: `SpaWebMvcConfig` chuyển mọi đường dẫn giao diện (không phải `/api`, `/ws`, file tĩnh) về `index.html`.

## 3. LAN & HTTPS cho điện thoại (bắt buộc HTTPS để dùng GPS & Camera)
- **Cách 1 — Khuyến nghị (Cloudflare Quick Tunnel, chứng chỉ HTTPS hợp lệ ngay trên cả iPhone Safari & Android Chrome)**: chạy `run-tunnel.bat` (gọi `run-tunnel.ps1`). Script tự tải `tools/cloudflared.exe` nếu chưa có, chạy `--protocol http2` trỏ vào `http://localhost:8088`, ghi `runtime/public-url.txt` và đăng ký động với backend để mọi mã QR điểm danh / thi trả về **1 URL HTTPS sạch duy nhất** tự tương thích mọi thiết bị quét.
- **Cách 2 — Thuần LAN nội bộ (HTTPS tự ký trên cổng `8088`)**:
  1. Máy GV và điện thoại SV cùng Wi-Fi/LAN (tắt "AP isolation" trên router nếu SV không vào được).
  2. Mở firewall cổng `8088` (Windows: *Inbound rule* TCP 8088, profile Private).
  3. Tạo chứng chỉ tự ký bằng `tools/gen-cert.sh|bat`, tương đương:
     `keytool -genkeypair -alias qrae -keyalg RSA -keysize 2048 -validity 825 -storetype PKCS12 -keystore config/keystore.p12 -storepass changeit -dname "CN=qr-attend-exam" -ext "SAN=ip:<IP-LAN>,dns:localhost"`
  4. Bật `SERVER_SSL_ENABLED=true`; QR chứa `https://<IP-LAN>:8088/a/{token}` (hoặc đặt `PUBLIC_BASE_URL=https://192.168.x.x:8088`).
  5. Lần đầu điện thoại báo chứng chỉ tự ký → *Nâng cao → Tiếp tục truy cập*, sau đó cấp quyền Vị trí & Camera.
  6. Kiểm tra nhanh bằng `https://<IP>:8088/diag` hoặc `/api/v1/public/time`.

## 4. Kịch bản kiểm thử chấp nhận
**Điểm danh**
| # | Kịch bản | Kỳ vọng |
|---|---|---|
| A1 | SV quét QR, nhập MSSV + Họ tên khớp danh sách lớp (chuẩn hoá B1) | GV thấy dòng mới < 1 s; trạng thái PRESENT |
| A2 | SV quét sau `late_after` | LATE |
| A3 | Quét 2 lần cùng MSSV | Không tạo bản ghi mới, báo "đã điểm danh" |
| A4 | MSSV ngoài roster | Luôn từ chối (không có SV vãng lai); thêm tay SV ngoài lớp cũng bị từ chối |
| A5 | 1 điện thoại nhập 2 MSSV | Bản ghi thứ 2 gắn `DEVICE_DUP` |
| A6 | GV *Hoàn thành* | QR vô hiệu; SV chưa quét → UNEXCUSED; GV sửa tay được |
| A7 | *Chốt* rồi sửa | Bị chặn; unlock cần lý do + audit |
| A8 | Môn 3 tín, 20%: SV nghỉ KP 3 → vàng, 4 → đỏ | Khớp `02` §1.3 |
| A9 | SV đỏ vào thi | Bị từ chối `EXAM_BANNED`; có `ban_override` thì vào được |
| A10 | Xuất xlsx/pdf/docx | Tiếng Việt đúng, màu đúng |
| A11 | SV **trong** bán kính điểm danh | PRESENT/LATE bình thường |
| A12 | SV **ngoài** bán kính (> `geo_radius_m`) | Máy SV hiện cảnh báo khoảng cách; bản ghi `UNEXCUSED` + cờ `OUT_OF_RANGE`; GV thấy dòng cam < 1 s |
| A13 | SV ngoài phạm vi, sau đó vào trong và điểm danh lại (buổi còn OPEN) | Nâng lên PRESENT/LATE, bỏ cờ |
| A14 | Tắt GPS / từ chối quyền / sai số > 30 m | Bản ghi `PENDING` — **ô trạng thái để trống**; SV thấy thông báo chờ xác nhận; bật GPS và thử lại (buổi còn OPEN) thì được ghi nhận |
| A15 | GV sửa tay bản ghi `OUT_OF_RANGE` rồi SV điểm danh lại | Không bị ghi đè (`source=MANUAL`) |
| A16 | Còn ô `PENDING`, GV bấm *Chốt* | Bị chặn (409 `STATE_INVALID` + danh sách); nút Chốt khoá |
| A17 | GV chọn thủ công trạng thái cho mọi ô trống rồi Chốt | Thành công; buổi được cộng vào bảng điểm danh toàn phần của môn |
| A18 | GV chọn bán kính 50 m khi mở QR; SV cách 35 m quét | `OK` → PRESENT/LATE (cùng SV bị `OUT_OF_RANGE` nếu bán kính 20 m) |
| A19 | GV đổi bán kính khi buổi đang OPEN; nhập 3 m hoặc 800 m | Giá trị hợp lệ áp cho lần quét sau; ngoài 5–500 m bị `VALIDATION_ERROR` |

**Tài khoản & đăng nhập**
| # | Kịch bản | Kỳ vọng |
|---|---|---|
| L1 | Đăng nhập tài khoản mới tạo | Bị bắt đổi mật khẩu; API khác 403 `MUST_CHANGE_PASSWORD` tới khi đổi |
| L2 | Sai 5 lần | Khoá 1 phút (`ACCOUNT_TEMP_LOCKED` + `retryAfterSeconds`); nhập đúng lúc đang khoá vẫn bị từ chối |
| L3 | Hết khoá rồi sai thêm 5 lần liên tiếp | Khoá 3 phút; các đợt sau 5 → 10 → 20 phút, sau đó giữ 20 |
| L4 | Đăng nhập đúng sau khi hết khoá | Reset bộ đếm và cấp khoá |
| L5 | Admin khoá tài khoản đang đăng nhập | Request kế tiếp bị từ chối; đăng nhập báo `ACCOUNT_LOCKED` |
| L6 | Admin mở khoá (kể cả đang khoá tạm) | Đăng nhập được ngay |
| L7 | Username không tồn tại | Thông báo chung, không lộ, không đếm |

**Thi**
| # | Kịch bản | Kỳ vọng |
|---|---|---|
| E1 | Nhập đề từ Excel hoặc thêm câu MCQ/ESSAY trong `ExamEditor` | Giảng viên luôn thấy sẵn đáp án đúng (`forceIncludeAnswers=true`); lưu đề kiểm tra tuần tự từ câu 1 → N (câu tự luận không bắt buộc đáp án) |
| E2 | 2 SV vào cùng đề | Thứ tự câu/đáp án khác nhau; reload giữ nguyên |
| E3 | Response `/public/attempts/me` và `/exams/{id}/preview` (khi `answers_hidden=true`) | Tuyệt đối không có `isCorrect`/`referenceAnswer` cho SV (test tự động) |
| E4 | Nộp đề thuần MCQ | Hiện điểm ngay đúng thang + thông báo nộp thành công |
| E5 | Nộp đề tự luận hoặc hỗn hợp (MCQ + ESSAY) | Hiện "Đã nộp bài — chờ giảng viên chấm"; GV chấm xong và bấm *Chốt điểm* (nếu bài đang `RUNNING` mà hết SV làm bài thì tự động chuyển `ENDED` rồi `FINALIZED`) |
| E6 | SV chuyển tab / thoát fullscreen / copy | GV thấy VIOLATION < 1 s; SV thấy modal n/N |
| E7 | Reload (`F5`) khi đang thi | Tiếp tục đúng chỗ, ghi sự kiện `PAGE_RELOAD` mức `INFO` (`counted=0`, không tăng vi phạm), đồng hồ không reset |
| E8 | Mở bài ở tab thứ 2 | `MULTI_TAB` CRITICAL |
| E9 | GV ép nộp 1 SV / tất cả | Máy SV nộp ngay, vào màn Done |
| E10 | Đạt `max_violations` + auto-submit | Tự nộp `VIOLATION_LIMIT` |
| E11 | Hết giờ | Server tự nộp dù client tắt |
| E12 | Chấm tự luận, sửa điểm, chốt | Tổng đúng; sau chốt không sửa nếu chưa unlock |
| E13 | GV B truy cập đề GV A | 403/404 |
| E14 | 150 SV đồng thời | Event < 1 s; không lỗi pool/DB |
| E15 | SV chuyển câu, đổi đáp án, ngồi im > 60 s | GV thấy timeline hành động; không có nội dung bài làm trong `meta` |
| E16 | SV copy/chuột phải (mặc định) | Có cảnh báo + log, `violation_count` **không** tăng; bật `count_soft_events` thì tăng |
| E17 | Vào thi sau `started_at + late_join_minutes` | `EXAM_NOT_OPEN` |
| E18 | Mở *Xem trước kiểu SV* (`/preview`) khi `answers_hidden=true` | Ẩn hoàn toàn đáp án đúng trên màn chiếu để tránh lộ đề trước lớp; còn trong trình soạn đề (`ExamEditor`) GV luôn thấy đáp án đúng |
| E19 | SV trong 20 m vào thi | `JOINED` bình thường |
| E20 | SV tắt GPS hoặc ngoài 20 m vào thi | `HOLD`: không nhận đề; GV thấy dòng cam; *Cho phép vào* → vào được (audit); *Từ chối* → `DENIED` |
| E21 | SV `HOLD` bật GPS, vào phạm vi, bấm *Thử lại* | Tự chuyển `JOINED` |
| E22 | Kết thúc thi khi còn lượt `HOLD` | → `DENIED`, không có điểm |
| E23 | 30 SV cùng đề trắc nghiệm | Thứ tự câu/đáp án khác nhau, mỗi thứ tự là hoán vị đủ câu; reload giữ nguyên; đáp án `pin_last` luôn ở cuối; điểm chấm đúng |

## 5. Kiểm thử tự động tối thiểu
- Unit: `AttendanceScoreService` (bảng `02` §1.3 + biên `maxAllowed=0`), `ExamGradingService` (SINGLE/MULTIPLE/thang), `ShuffleService` (hoán vị hợp lệ, cùng seed → cùng kết quả, đồng đều χ², `pin_last`), `GeoService` (haversine, ngưỡng 20 m/30 m, 4 `locationStatus`), state machine session/exam.
- Integration (`@SpringBootTest` + Testcontainers MySQL hoặc DB test riêng): phân quyền ADMIN/TEACHER, sở hữu dữ liệu, check-in công khai, join bị cấm thi, DTO SV không lộ đáp án.
- FE: vitest cho `useCountdown`, store upsert; Playwright cho luồng A1 và E6 nếu khả thi.
- **Đợt R — test tự động bắt buộc** (chi tiết §7.4): `NameNormalizerTest`, `GeoServiceTest` (vùng đệm r/2r/biên), `RotatingQrServiceTest`, `JoinCodeServiceTest` (va chạm PK), `RateLimitServiceTest`, `UserAgentClassifierTest`, `ClientIpResolverTest` (giả mạo `CF-Connecting-IP`), `TxRetryTest`, `FaceCryptoTest`, `NoFaceLeakTest` (T18), integration trên **MySQL thật** cho T1–T8.

## 6. Đợt R — chạy qua Cloudflare Quick Tunnel (R7)
> **Đọc trước**: Quick Tunnel đưa app ra internet ngay từ R7 trong khi cấu hình bảo mật hoãn tới R9 (D15). Cho tới khi R9 xong, URL tunnel **chỉ dùng thử với người tin cậy**: không điểm danh/thi thật, không đăng ký khuôn mặt thật qua internet (`ARCHITECTURE.md` §15, `docs/05` §8). Hướng dẫn cài `cloudflared` từng bước: `docs/10-tunnel-setup.md` (hiện chỉ có mục lục rỗng — sẽ được cung cấp riêng).

### 6.1 Thuộc tính / biến môi trường Đợt R & vận hành thực tế
| Thuộc tính | Mặc định | Task | Ghi chú |
|---|---|---|---|
| `app.join-by-code-enabled` | `true` | R2.1 | cho phép vào phòng qua `/join`, `/j/:code` |
| `app.rate-limit.public-per-minute` | `10` | R2.4 | thực thi qua `RateLimitService` |
| `app.rate-limit.join-fail-per-minute` | `10` | R2.4 | T6: sai lần thứ 11/phút → 429 |
| `app.exam.essay-max-chars` | `20000` | R4.9 | |
| `app.exam.heartbeat-timeout-seconds` | `20` | R5.6 | đọc cấu hình động trong scheduler |
| `app.exam.heartbeat-grace-seconds` | `45` | R5.6 | mất tín hiệu < 45 s không tạo log mạng |
| `app.qr.rotate-default-seconds` | `30` | R2.5 | `0` = QR cố định; hợp lệ `0` hoặc 10–300 |
| `app.qr.grace-seconds` | `5` | R2.5 | |
| `app.checkin-ticket-ttl-seconds` | `180` | R2.5 | `checkInTicket` ~3 phút (bảo toàn qua `F5`) |
| `app.public.allowed-hosts` | trống (dev) | R7.3 | R9.3 siết: `*.trycloudflare.com` |
| `app.public.allow-localhost-qr` | `false` | R7.3 | công tắc dev cho banner `QR_BASE_URL_LOCALHOST` |
| `PUBLIC_BASE_URL` | trống | R7.3 | trống → ưu tiên runtime tunnel URL → Origin/Forwarded → LAN IP |
| `BIND_ADDRESS` | `127.0.0.1` (profile `tunnel`) | R7.1 | |
| `app.face.enabled` | `true` | R11 | tắt → `face_status = NULL` |
| `app.face.service-url` / `service-secret` | `http://127.0.0.1:8099` / env | R11.2 | giao tiếp qua HTTP/1.1 `/embed-base64` |
| `FACE_DATA_KEY` | env; thiếu → tự sinh `data/face/.key` | R11.1 | **sao lưu khoá tách dữ liệu** |
| `app.face.match-threshold` | `0.55` | R11.5 | ngưỡng cosine similarity thực tế (`FACE_MATCH_THRESHOLD`) |
| `app.face.max-attempts` | `5` | R11.6 | |
| `app.face.max-concurrency` | số core | R11.2 | vượt → 503 `FACE_BUSY` |
| `app.face.python-workers` | `2` | R11.2 | |
| `app.face.recheck-default` | `0` | R11.5 | `exam.face_recheck_count` |

### 6.2 `application-tunnel.properties` (R7.1)
```properties
server.address=${BIND_ADDRESS:127.0.0.1}
server.ssl.enabled=false
server.shutdown=graceful
server.tomcat.remoteip.remote-ip-header=CF-Connecting-IP
server.tomcat.remoteip.protocol-header=X-Forwarded-Proto
server.tomcat.remoteip.internal-proxies=127\\.0\\.0\\.1|::1|0:0:0:0:0:0:0:1
spring.servlet.multipart.max-file-size=5MB
```
Header chuyển tiếp **chỉ được tin khi kết nối đến từ loopback** (cloudflared chạy cùng máy). Test bắt buộc: gửi `CF-Connecting-IP: 1.2.3.4` từ nguồn không phải loopback → bị bỏ qua (`ClientIpResolverTest`).

### 6.3 Luồng `run-tunnel.bat` / `run-tunnel.ps1` / `run-tunnel.sh` (R7.9, cập nhật 2026-11-25)
1. Kiểm tra `cloudflared` trong `tools/cloudflared.exe` hoặc `PATH` — nếu thiếu trên Windows, `run-tunnel.ps1` **tự động tải** bản chính thức từ GitHub Releases về `tools/cloudflared.exe`.
2. Kiểm tra MySQL (3306); nếu `app.face.enabled=true` → tự khởi động `face-service` (`127.0.0.1:8099`).
3. Khởi động backend cổng `8088` nếu chưa chạy; chờ `GET /api/v1/public/health` trả `UP`.
4. Chạy `cloudflared tunnel --url http://localhost:8088 --protocol http2` (tránh lỗi QUIC/UDP dẫn tới HTTP 530); trích xuất URL `https://….trycloudflare.com`, ghi `runtime/public-url.txt`, đồng thời đẩy sang `POST /api/v1/public/tunnel-url` để backend tự động cập nhật toàn bộ link QR sang HTTPS công khai.
5. `Ctrl+C` dọn sạch tiến trình. `runtime/`, `data/face/`, `tools/cloudflared.exe`, `.env` đều nằm trong `.gitignore`.

### 6.4 Checklist cho GV trước mỗi buổi (qua tunnel)
- [ ] Chạy `run-tunnel.*`, chờ URL hiện; **chỉ sau đó** mới mở điểm danh/xuất bản đề (URL cũ đã hết hiệu lực).
- [ ] Mở `/diag` trên máy GV: HTTPS, WS, độ trễ, lệch đồng hồ đều ổn; và trên 1 điện thoại qua 4G.
- [ ] Không có banner đỏ `QR_BASE_URL_LOCALHOST`; QR/mã/địa chỉ hiển thị **to** (SV dùng laptop phải gõ tay địa chỉ + mã phòng).
- [ ] `room_label` đã đặt nếu có nhiều ca cùng lúc; `allow_manual_code` đúng ý; `desktop_policy` đã chọn.
- [ ] Banner `face-service` không báo "không khả dụng" (nếu bật khuôn mặt).
- [ ] Đã đổi mật khẩu tài khoản mẫu; URL không bị lộ trên màn chiếu khi chưa cần.

### 6.5 Nếu tunnel đứt / đổi URL giữa buổi (D20)
- `localStorage` gắn với **origin** → ở URL mới `deviceId`, `attemptToken` và bản nháp chưa đồng bộ ở origin cũ không đọc sang được. Đáp án đã `synced` lên server **không mất**.
- **Quy trình khôi phục (D20)**: GV phát URL mới (hoặc chạy lại `run-tunnel.bat` để QR tự cập nhật HTTPS mới) → SV vào lại bằng MSSV + họ tên (B5, bỏ qua `late_join_minutes`) → server nhận `deviceId` mới nhưng **không chặn cứng**: yêu cầu **quét mặt lại**, tự ghi nhận thiết bị, gắn cờ `NEW_DEVICE` và báo thông tin cho GV. Nếu quét mặt lại thất bại → `HOLD` chờ GV *Cho phép vào / Reset lượt*.
- **Ngoại lệ**: SV **đang được miễn quét mặt (`FACE_EXEMPT`)** mà đổi thiết bị giữa giờ thi → `DEVICE_MISMATCH` + nút "Yêu cầu giáo viên mở khoá" → GV chấp nhận (`unlock-device`, ghi `audit_log`).
- Nên gia hạn thời gian cho cả bài (`/extend`) bù thời gian mất kết nối; `expires_at` vẫn do server quyết định.

### 6.6 Giới hạn Quick Tunnel cần đo (không tự mặc định con số)
Theo phụ lục: có giới hạn request đồng thời, không hỗ trợ SSE, không cam kết uptime — **xác minh lại**. Phải đo ở T9/T10: WebSocket/SockJS có hoạt động qua tunnel không (nếu không → A31 polling); số SV tối đa ổn định; độ trễ so với localhost. Ghi kết quả vào §8.5.

### 6.7 Tiêu chí hoàn tất R7
`/diag` xanh trên iPhone Safari + Android Chrome + laptop qua 4G; GPS hoạt động; QR/mã trỏ đúng URL công khai (không localhost); rate limit nhận đúng IP từng SV; `run-tunnel` tắt sạch bằng `Ctrl+C`; T9 + T10 đã chạy và ghi kết quả.

## 7. Đợt R — kịch bản kiểm thử
### 7.0 Quy tắc chung & kiểm tra deadlock
- Chạy trên **MySQL thật** (không H2). Dùng khung test dùng chung N4 (`docs/08`): chạy N luồng, đếm mã trả về, đọc trạng thái InnoDB. Trước khi chạy: `SET GLOBAL innodb_print_all_deadlocks = ON;` (ghi mọi deadlock vào error log MySQL).
- Sau **mỗi** kịch bản: `SHOW ENGINE INNODB STATUS\G` → mục `LATEST DETECTED DEADLOCK` phải **trống** (không có dòng đó), và error log MySQL không có bản ghi deadlock mới.
- Ghi cho mỗi lần chạy: máy/CPU/RAM, chạy qua `localhost` hay URL công khai, p50/p95/max, tỉ lệ 2xx/4xx/5xx, số 503 có `Retry-After`.
- Quy ước: **0 lỗi 500**. 503 `SERVER_BUSY`/`FACE_BUSY` có `Retry-After` là phản hồi chủ động (không tính lỗi) nhưng phải liệt kê số lượng.
- Công cụ: mở rộng `tools/load-test.js` (hoặc k6) — hiện đã mô phỏng 150 SV join + autosave + events (P9.3).

### 7.1 T1–T10 — đồng thời, tải, E2E (R8)
| # | Kịch bản | Kỳ vọng (đạt khi) | Phụ thuộc |
|---|---|---|---|
| T1 | 200 SV khác nhau điểm danh cùng lúc (lớp 200 SV, buổi `OPEN`) | đúng **200** bản ghi, 0 lỗi 5xx, **p95 < 1 s**; chạy 2 lần: mặt tắt (đo lõi) và mặt bật (khi có R11) | R1, R4 |
| T2 | **cùng 1 SV** gửi 20 check-in song song | đúng **1** bản ghi; mọi phản hồi 200/409; **không có 500**; cờ không bị ghi đè | R4.5 |
| T3 | 200 SV `join` + `GET attempts/me` + 50 lần `saveAnswer`/SV song song | không deadlock; **không mất đáp án** (so đáp án gửi với DB theo `seq`) | R4.3, R4.4, R6.4 |
| T4 | Đua `saveAnswer` với `submitExam` 1000 vòng | 0 đáp án lưu **sau** lúc chấm; trạng thái **không bao giờ** quay về `IN_PROGRESS` | R4.2, R4.3 |
| T5 | `endExam` với 300 lượt (bơm lỗi 1 bài) | ghi thời gian; bài lỗi vào danh sách thử lại, **các bài khác nộp đủ** | R4.7 |
| T6 | 2 ca đồng thời, 2 mã khác nhau; nhập sai mã 11 lần/phút | `resolve` đúng ca; lần thứ 11 → **429** + `Retry-After`; khoá leo thang 1/3/5/10 phút; **chạy cả qua tunnel** để chắc nhận đúng IP từng SV | R2, R7.2 |
| T7 | họ tên sai / MSSV sai / MSSV không tồn tại | cùng 422 `IDENTITY_MISMATCH`, cùng body; **không tạo bản ghi** (đếm trước/sau); không lộ MSSV có tồn tại | R1 |
| T8 | F5; đóng/mở lại tab; tắt Wi-Fi 30 s lúc đang làm; kill trình duyệt Android | **không mất đáp án đã điền** (đối chiếu DB); banner "Đã khôi phục bài làm"; chỉ báo `saved/saving/offline` đúng | R5.1, R6 |
| T9 | **E2E qua tunnel thật, 4G**: Android Chrome, iPhone Safari, laptop Chrome/Edge/Firefox; mở link trong Zalo | Zalo → `DeviceGate`; GPS hoạt động; QR xoay đúng; điểm danh + thi trọn vẹn; **WS/SockJS qua tunnel hoạt động?** (quyết A31); bảng năng lực thiết bị `docs/05` §7.4 được xác nhận/sửa | R3, R7 |
| T10 | Tải qua **URL công khai** (không chỉ localhost), tăng dần 50/100/150/200 SV | ghi p95, lỗi, đứt kết nối; **khuyến nghị số SV tối đa**; xác minh giới hạn Quick Tunnel; so sánh với localhost | R7 |

### 7.2 T11–T18 — khuôn mặt (R11.13; **không có T13**)
| # | Kịch bản | Kỳ vọng |
|---|---|---|
| T11 | Đăng ký tự động ở buổi đầu → buổi sau quét | buổi đầu `ENROLLED`; buổi sau `OK` |
| T12 | Người khác dùng MSSV đã đăng ký | `FACE_FAILED`; GV thấy **điểm số**, không thấy ảnh |
| T14 | 100 SV quét cùng lúc | không sập; vượt `max-concurrency` → 503 `FACE_BUSY` + `Retry-After` và UI **tự thử lại**; đo **p95** (mục tiêu < 500 ms/lần) |
| T15 | Từ chối quyền camera | `FACE_MISSING`; file xuất ghi "Thiếu quét khuôn mặt"; **không *Chốt* được** tới khi GV xử lý |
| T16 | Tắt `face-service` | trạng thái `UNAVAILABLE`; lớp vẫn điểm danh được; mọi người ghi `FACE_MISSING`; GV thấy banner |
| T17 | Reset ảnh; Miễn quét theo từng phạm vi (hết hạn, bỏ miễn) | ảnh/vector bị xoá (file không còn, cột NULL); lần sau đăng ký lại được; miễn đúng phạm vi (**mặc định `SESSION`/`EXAM` khi GV không chọn thêm**, A36); có `audit_log` |
| T18 | **Tự động quét** mọi `@RestController`/DTO/cấu hình static | không đường nào trả ảnh/vector cho GV, ADMIN hay SV; `face-service` chỉ nghe loopback (gọi từ máy khác trong LAN bị từ chối) |

### 7.3 Kịch bản chấp nhận bổ sung (nối tiếp §4)
| # | Kịch bản | Kỳ vọng |
|---|---|---|
| A20 | MSSV đúng + họ tên gõ không dấu / sai hoa-thường / thừa khoảng trắng | chấp nhận (B1) |
| A21 | Họ tên sai | 422 chung, không tạo bản ghi |
| A22 | `r = 20 m`: SV cách 15 / 35 / 60 m | đạt / `PENDING` + `OUT_OF_RANGE_NEAR` / `UNEXCUSED` + `OUT_OF_RANGE` |
| A23 | Điểm danh lại nâng `PENDING → đạt` khi đã có cờ `DEVICE_DUP` | cờ **còn** (cộng dồn) |
| A24 | Quét ảnh chụp QR cũ hơn 2 chu kỳ | 401 `TOKEN_INVALID` (`QR_ROTATED`) — "QR đã đổi, hãy quét lại"; slice hiện tại/trước hợp lệ |
| A25 | Nhập mã 6 số → màn xác nhận **Môn – Lớp – Ca/Phòng** → điểm danh; `allow_manual_code=0` | vào được; khi tắt → `JOIN_CODE_INVALID` chung |
| A26 | Mở link trong Zalo/Facebook | `DeviceGate` + nút Sao chép link (Android: `intent://`) |
| A27 | Laptop với `desktop_policy` = `PENDING` / `RELAXED` / `BLOCK` | chờ GV / nới sai số 150 m / `DEVICE_NOT_ALLOWED` |
| A28 | Cùng MSSV trên 2 thiết bị trong 1 buổi | 409 `DEVICE_MISMATCH` + `DEVICE_CONFLICT` + WS `DEVICE_ALERT`, `status` không đổi (A32) |
| A29 | SV bị xoá khỏi danh sách giữa buổi | bản ghi có cờ `NOT_IN_ROSTER` + banner `ROSTER_CHANGED` cho GV |
| E24 | SV đã có lượt vào lại sau `late_join_minutes`; SV mới vào sau hạn | vào lại **được** (B5); SV mới → `EXAM_LATE_ENTRY` |
| E25 | `DEVICE_MISMATCH` → "Yêu cầu giáo viên mở khoá" → GV chấp nhận | SV vào lại được; `audit_log`; (NEW-018) |
| E26 | Mất mạng 30 s và 60 s khi đang thi | 30 s: không vi phạm; 60 s: sự kiện `NETWORK` (INFO, `counted=0`); không tăng `violation_count` (A33) |
| E27 | iPhone Safari vào thi | không yêu cầu fullscreen; không tính `FULLSCREEN_EXIT`; Wake Lock nếu có |
| E28 | **Mô phỏng tunnel đổi URL giữa giờ thi** (`enforce=false`) | đáp án đã `synced` còn; SV vào lại bằng URL mới được sau B1 + **quét mặt lại**, có cờ `NEW_DEVICE` + `DEVICE_ALERT` cho GV, **không** cần mở khoá; SV đang miễn quét thì bị `DEVICE_MISMATCH` và cần GV mở khoá; ghi lại phần nháp mất |
| E29 | **Thi, GPS** (`r = 20 m`): SV cách 15 / 35 / 60 m; SV tắt GPS | 15 m → `JOINED`; 35 m → `HOLD` + `OUT_OF_RANGE_NEAR`; 60 m → `HOLD` + `OUT_OF_RANGE`; tắt GPS → `HOLD` + `NO_GPS`. **Không** có trường hợp tự `DENIED`; GV *Cho phép vào / Từ chối* (A13) |
| E30 | `exam.allow_unlisted` đã bị bỏ (R1.3): MSSV không có trong danh sách / họ tên sai khi vào thi | 422 `IDENTITY_MISMATCH` chung, không tạo lượt thi; ứng dụng khởi động được trên DB cũ (có cột) và DB mới (không có cột) qua `ddl-auto=validate` |

### 7.4 Kiểm thử tự động tối thiểu cho Đợt R
| Test | Kiểm | Task |
|---|---|---|
| `NameNormalizerTest` | ≥ 12 ca (có/không dấu, hoa/thường, khoảng trắng, `Đ/đ`, NFD từ Mac, null/rỗng, khác 1 ký tự) | R1.1 |
| `GeoServiceTest` | `r=20`: 15/35/60 m; biên `d==r`, `d==2r`, `accuracy==A`; `RELAXED` | R1.6 |
| `RotatingQrServiceTest` | slice hiện tại/trước hợp lệ; cũ hơn/giả (đổi 1 byte)/sai `sessionId` → từ chối; ticket hết hạn/đã dùng | R2.5 |
| `JoinCodeServiceTest` | 2 luồng cùng lấy mã (ép trùng bằng RNG giả) → không trùng; xoá đúng lúc | R2.2 |
| `RateLimitServiceTest` | ngưỡng, bậc khoá 1/3/5/10, reset, dọn bộ nhớ | R2.4 |
| `UserAgentClassifierTest` | iPhone Safari, iPadOS desktop-mode, Android Chrome, Windows Edge, macOS Safari, Zalo in-app | R3.1 |
| `ClientIpResolverTest` | `CF-Connecting-IP` từ loopback → tin; từ nguồn khác → bỏ qua | R7.1–2 |
| `TxRetryTest` | retry tối đa 3, hết lượt → 503 `Retry-After`; optimistic → 409 | R4.6 |
| `FaceCryptoTest` | round-trip; sai khoá → lỗi; sửa 1 byte → lỗi | R11.1 |
| `NoFaceLeakTest` (T18) | reflection mọi controller/DTO/static resource | R11.13 |
| Integration MySQL thật | T1–T8 (§7.1) | R8 |

## 8. Kết quả đo & hiệu chỉnh Đợt R (điền khi chạy — **chưa có số liệu nào**)
> Các bảng dưới đây để trống có chủ ý. Agent **không được điền số ước lượng**; chỉ ghi kết quả đo thật (quy tắc của R4.10, R11.10).

### 8.1 Tổng hợp T1–T18
| # | Ngày chạy | Môi trường (localhost / URL công khai, máy) | p50 / p95 / max | 2xx / 4xx / 5xx / 503 | Deadlock? | Đạt? | Ghi chú |
|---|---|---|---|---|---|---|---|
| T1 | — | — | — | — | — | — | |
| T2–T10 | — | — | — | — | — | — | |
| T11, T12, T14–T18 | — | — | — | — | — | — | (không có T13) |

### 8.2 Hiệu chỉnh ngưỡng khuôn mặt (R11.10 — LAN/localhost, người tham gia tự nguyện)
| Mô hình / `model_version` | Số người thử | Phân bố điểm cùng người | Phân bố điểm khác người | Tỉ lệ từ chối nhầm | Tỉ lệ chấp nhận nhầm | `match-threshold` chọn |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | — |

### 8.3 Benchmark `face-service` (R11.2)
| Cấu hình (worker, số khung, độ phân giải) | p50 | p95 | Mục tiêu p95 < 500 ms đạt? | CPU/RAM |
|---|---|---|---|---|
| — | — | — | — | — |

### 8.4 Kết luận chỉnh pool / luồng (R4.10)
`hikari.maximum-pool-size` (hiện 60), `connection-timeout` (hiện 20000), `tomcat.threads.max` (hiện 200): **giữ nguyên cho tới khi có số đo T3/T4/T10**. Kết luận: —

### 8.5 Quick Tunnel — giới hạn đo được & khuyến nghị (T9, T10)
| Hạng mục | Kết quả |
|---|---|
| WebSocket/SockJS qua tunnel | — |
| Số SV đồng thời ổn định | — |
| Độ trễ so với localhost | — |
| Khuyến nghị số SV tối đa / phương án dự phòng | — |

### 8.6 Diễn tập sao lưu / khôi phục (R9.8 — sau khi “KÍCH HOẠT R9”)
| Ngày | `mysqldump` | Khôi phục thử OK? | Sao lưu `FACE_DATA_KEY` tách dữ liệu? |
|---|---|---|---|
| — | — | — | — |

## Chạy nhanh trên Windows (P11.3)
- Chuột phải `run-local.bat` → **Run as administrator** (hoặc bấm đúp). Mở http://localhost:8088 sau khi khởi động.
- Kiểm tra môi trường mà không bật server: mở CMD tại thư mục project rồi gõ `run-local.bat check` (báo Java, MySQL cổng 3306, cổng 8088, file JAR, Maven).
- Build lại JAR rồi chạy: `run-local.bat build` (cần Maven). Nếu sửa mã nguồn mà không build lại thì bản JAR cũ vẫn chạy.
- PowerShell: `powershell -ExecutionPolicy Bypass -File .\run-local.ps1` (thêm `-Check` hoặc `-Build`); script tự xin quyền Administrator qua UAC.

