# 09 — Cấu hình, chạy LAN, kiểm thử

## 1. `application.properties` (mẫu)
```properties
server.port=8080
server.address=0.0.0.0
# HTTPS tự ký (bắt buộc cho Geolocation) — tạo keystore bằng tools/gen-cert (xem §3)
server.ssl.enabled=true
server.ssl.key-store=file:./config/keystore.p12
server.ssl.key-store-type=PKCS12
server.ssl.key-store-password=${SSL_PASSWORD:changeit}
spring.application.name=qr-attend-exam

# --- MySQL (tài khoản root theo yêu cầu) ---
spring.datasource.url=jdbc:mysql://localhost:3306/qr_attend_exam?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Ho_Chi_Minh&allowPublicKeyRetrieval=true&useSSL=false
spring.datasource.username=${DB_USER:root}
spring.datasource.password=${DB_PASSWORD:1234566}
spring.datasource.hikari.maximum-pool-size=20

# --- JPA: KHÔNG tự tạo/sửa bảng (SQL chạy thủ công) ---
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.open-in-view=false
spring.jpa.properties.hibernate.jdbc.time_zone=Asia/Ho_Chi_Minh
spring.sql.init.mode=never

# --- Bảo mật ---
app.jwt.secret=${JWT_SECRET:change-me-local-only-please-use-32+chars-secret}
app.jwt.expire-hours=8

# --- Ứng dụng ---
app.public-base-url=${PUBLIC_BASE_URL:}        # trống = tự dò IPv4 LAN + server.port
app.join-by-code-enabled=false                  # mã 6 số chỉ hiển thị (D8)
app.attendance.penalty.late=0.5
app.attendance.penalty.excused=0.5
app.attendance.penalty.unexcused=1.0
app.attendance.default-sessions-per-credit=5
app.exam.heartbeat-timeout-seconds=20
app.attendance.geo.default-radius-m=20     # dùng chung cho điểm danh và thi
app.attendance.geo.max-accuracy-m=30
app.attendance.geo.min-radius-m=5
app.attendance.geo.max-radius-m=500
app.auth.max-failed-attempts=5
app.auth.lock-minutes=1,3,5,10,20
app.rate-limit.public-per-minute=10
```
> Mật khẩu DB/secret là giá trị dev local. Nếu đưa ra ngoài LAN, đổi bằng biến môi trường.

## 2. Chạy
```bash
# 1) DB (thủ công): xem database/SQL-NOTES.md
# 2) Dev
cd backend  && mvn spring-boot:run          # :8080
cd frontend && npm i && npm run dev         # :5173 (host 0.0.0.0, proxy /api /ws)
# 3) Local chạy lớp học (1 jar)
cd frontend && npm run build                # → copy dist/ vào backend/src/main/resources/static
cd backend  && mvn -DskipTests package && java -jar target/qr-attend-exam.jar
```
SPA fallback: controller chuyển mọi đường dẫn không phải `/api`, `/ws`, file tĩnh về `index.html`.

## 3. LAN cho điện thoại (HTTPS bắt buộc để dùng GPS)
1. Máy GV và điện thoại SV cùng Wi-Fi/LAN (tắt "AP isolation" trên router nếu SV không vào được).
2. Mở firewall cổng `8080` (Windows: *Inbound rule* TCP 8080, profile Private).
3. Tạo chứng chỉ tự ký (1 lần; tạo lại khi đổi IP LAN) bằng `tools/gen-cert.sh|bat` (agent viết ở P0.5), tương đương:
   `keytool -genkeypair -alias qrae -keyalg RSA -keysize 2048 -validity 825 -storetype PKCS12 -keystore config/keystore.p12 -storepass changeit -dname "CN=qr-attend-exam" -ext "SAN=ip:<IP-LAN>,dns:localhost"`
4. QR chứa `https://<IP-LAN>:8080/a/{token}`; nếu dò IP sai (nhiều card mạng), đặt `PUBLIC_BASE_URL=https://192.168.x.x:8080`.
5. Lần đầu mỗi điện thoại báo "kết nối không riêng tư" → *Nâng cao / Hiển thị chi tiết → Tiếp tục truy cập*. Sau đó trình duyệt hỏi quyền vị trí → *Cho phép* (nên bật "vị trí chính xác").
6. Kiểm tra: điện thoại mở `https://<IP>:8080/api/v1/public/time` thấy JSON.
7. **Rủi ro cần thử thật (P0.5)**: Geolocation chỉ chạy ở secure context. Chưa có bằng chứng trong dự án này rằng chứng chỉ tự ký + ngoại lệ do người dùng chấp nhận cho phép lấy vị trí trên cả iPhone Safari và Android Chrome. Nếu một nền tảng thất bại → báo người dùng để chọn phương án khác (cài chứng chỉ gốc tin cậy lên máy SV, hoặc dùng tên miền + chứng chỉ hợp lệ).
8. SV quét QR bằng app Camera mặc định (không cần camera trong trang web).

## 4. Kịch bản kiểm thử chấp nhận
**Điểm danh**
| # | Kịch bản | Kỳ vọng |
|---|---|---|
| A1 | SV quét QR, nhập MSSV có trong roster | Tên tự điền; GV thấy dòng mới < 1 s; trạng thái PRESENT |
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
| E1 | Thêm câu MCQ rồi lưu | Đáp án đúng bị che trên UI GV; API không trả `isCorrect` |
| E2 | 2 SV vào cùng đề | Thứ tự câu/đáp án khác nhau; reload giữ nguyên |
| E3 | Response `/public/attempts/me` | Không có `isCorrect`/`referenceAnswer` (test tự động) |
| E4 | Nộp MCQ | Hiện điểm ngay đúng thang |
| E5 | Nộp tự luận | Chỉ "Đã nộp"; GV chấm sau |
| E6 | SV chuyển tab / thoát fullscreen / copy | GV thấy VIOLATION < 1 s; SV thấy modal n/N |
| E7 | Reload khi đang thi | Tiếp tục đúng chỗ, +1 `PAGE_RELOAD`, đồng hồ không reset |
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
| E18 | Bấm *Hiện đáp án* | Hiện, ghi audit, tự che sau 15 s |
| E19 | SV trong 20 m vào thi | `JOINED` bình thường |
| E20 | SV tắt GPS hoặc ngoài 20 m vào thi | `HOLD`: không nhận đề; GV thấy dòng cam; *Cho phép vào* → vào được (audit); *Từ chối* → `DENIED` |
| E21 | SV `HOLD` bật GPS, vào phạm vi, bấm *Thử lại* | Tự chuyển `JOINED` |
| E22 | Kết thúc thi khi còn lượt `HOLD` | → `DENIED`, không có điểm |
| E23 | 30 SV cùng đề trắc nghiệm | Thứ tự câu/đáp án khác nhau, mỗi thứ tự là hoán vị đủ câu; reload giữ nguyên; đáp án `pin_last` luôn ở cuối; điểm chấm đúng |

## 5. Kiểm thử tự động tối thiểu
- Unit: `AttendanceScoreService` (bảng `02` §1.3 + biên `maxAllowed=0`), `ExamGradingService` (SINGLE/MULTIPLE/thang), `ShuffleService` (hoán vị hợp lệ, cùng seed → cùng kết quả, đồng đều χ², `pin_last`), `GeoService` (haversine, ngưỡng 20 m/30 m, 4 `locationStatus`), state machine session/exam.
- Integration (`@SpringBootTest` + Testcontainers MySQL hoặc DB test riêng): phân quyền ADMIN/TEACHER, sở hữu dữ liệu, check-in công khai, join bị cấm thi, DTO SV không lộ đáp án.
- FE: vitest cho `useCountdown`, store upsert; Playwright cho luồng A1 và E6 nếu khả thi.

## Chạy nhanh trên Windows (P11.3)
- Chuột phải `run-local.bat` → **Run as administrator** (hoặc bấm đúp). Mở http://localhost:8088 sau khi khởi động.
- Kiểm tra môi trường mà không bật server: mở CMD tại thư mục project rồi gõ `run-local.bat check` (báo Java, MySQL cổng 3306, cổng 8088, file JAR, Maven).
- Build lại JAR rồi chạy: `run-local.bat build` (cần Maven). Nếu sửa mã nguồn mà không build lại thì bản JAR cũ vẫn chạy.
- PowerShell: `powershell -ExecutionPolicy Bypass -File .\run-local.ps1` (thêm `-Check` hoặc `-Build`); script tự xin quyền Administrator qua UAC.

