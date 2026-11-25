# 05 — Bảo mật & chống gian lận khi thi

> Nguyên tắc: trình duyệt **không thể** chặn tuyệt đối gian lận. Hệ thống **phát hiện, ghi nhận, cảnh báo, báo GV** và cho GV quyền xử lý. Không hứa "chống 100%".

## 1. Sự kiện phát hiện (client `useExamGuard` → server)
| `type` | Cách phát hiện | Severity | Tính vi phạm |
|---|---|---|---|
| `TAB_HIDDEN` | `document.visibilitychange` (hidden) | WARN | ✔ |
| `WINDOW_BLUR` | `window.blur` > 3 s (không trùng TAB_HIDDEN) | WARN | ✘* |
| `FULLSCREEN_EXIT` | `fullscreenchange` khi `require_fullscreen` | WARN | ✔ |
| `PAGE_RELOAD` | cờ `sessionStorage` (`pagehide`) + `performance.getEntriesByType('navigation')`=reload, hoặc server thấy `resume` | INFO | ✘ *(S4: không phạt oan khi F5)* |
| `COPY` / `CUT` / `PASTE` | sự kiện clipboard (chặn + ghi) | WARN | ✘* |
| `CONTEXT_MENU` | `contextmenu` (chặn) | INFO | ✘ |
| `DEVTOOLS_KEY` | F12, Ctrl+Shift+I/J/C, Ctrl+U | WARN | ✘* |
| `PRINT_SCREEN` | `keyup` PrintScreen / Ctrl+P | WARN | ✘* |
| `MULTI_TAB` | `BroadcastChannel` + khoá `localStorage`; server: 2 WS cùng attempt | CRITICAL | ✔ |
| `DEVICE_CHANGED` | `device_id` khác lúc `join` | CRITICAL | ✔ (server từ chối) |
| `NETWORK_OFFLINE` / `WS_DISCONNECT` | `offline` event / STOMP mất kết nối | INFO | ✘ |
| `HEARTBEAT_MISSED` | server: > 20 s không heartbeat khi RUNNING | WARN | ✘ (chỉ đánh dấu offline) |
| `RESIZE_SUSPICIOUS` | `resize` giảm mạnh (chia đôi màn hình) | INFO | ✘ |
| `FORCE_SUBMITTED` / `AUTO_SUBMIT_LIMIT` | server | INFO | ✘ |

`✘*` = nhóm **mềm**: ghi log + hiện cảnh báo trên máy SV nhưng **không** tăng `violation_count` (bật `exam.count_soft_events` để tính). Nhóm **tính vi phạm** mặc định: `TAB_HIDDEN`, `FULLSCREEN_EXIT`, `MULTI_TAB`, `DEVICE_CHANGED` (`PAGE_RELOAD` chỉ ghi `INFO`, `counted=0`).

### 1.1 Hành động làm bài (timeline, INFO, không tính vi phạm)
| `type` | Khi nào | `meta` |
|---|---|---|
| `QUESTION_VIEW` | SV mở một câu | `questionId` |
| `ANSWER_CHANGE` / `ANSWER_CLEAR` | đổi / xoá đáp án | `questionId` (**không** chứa nội dung bài làm) |
| `MARK_QUESTION` | đánh dấu xem lại | `questionId` |
| `IDLE_60S` / `IDLE_END` | không thao tác > 60 s / thao tác lại | — |

Gửi **batch mỗi 5 s** (khác với WARN/CRITICAL gửi ngay). GV bấm 1 SV trên bảng giám sát để xem timeline hành động lẫn vi phạm, realtime và xem lại sau khi thi. Lưu ý khối lượng: 150 SV × vài sự kiện/phút — dùng `saveAll` theo lô, index `exam_event(attempt_id, server_ts)`.


**Debounce**: các sự kiện trong vòng 2 s sau một sự kiện tính-vi-phạm cùng attempt được ghi nhưng `counted=0` (tránh `TAB_HIDDEN`+`WINDOW_BLUR` đếm đôi).

## 2. Luồng xử lý
```
Client guard ─► POST /public/attempts/me/events (batch, gửi ngay khi WARN/CRITICAL)
Server: validate token + attempt đang IN_PROGRESS
     ├─ lưu exam_event
     ├─ nếu counted: violation_count++ ; tạo exam_message(SYSTEM, WARNING)
     ├─ publish /topic/exam/{id}/monitor  VIOLATION   → GV (đỏ/nhấp nháy dòng SV, feed)
     ├─ publish /user/queue/exam           WARNING     → máy SV (modal "Cảnh báo n/N")
     └─ nếu violation_count ≥ max_violations: đánh dấu RED; nếu auto_submit_on_max → submit(VIOLATION_LIMIT)
```
- **Máy SV**: modal toàn màn hình, nội dung ví dụ "Bạn vừa chuyển tab (vi phạm 2/3)"; SV phải bấm *Đã hiểu* (ack) để tiếp tục; đồng hồ vẫn chạy.
- **Máy GV**: bảng giám sát có cột Online · Tiến độ (đã trả lời/tổng) · Vi phạm (badge xanh/vàng/đỏ) · Sự kiện cuối · Hành động (Cảnh báo, Ép nộp, Gia hạn, Cho vào lại). Feed bên phải liệt kê sự kiện theo thời gian; click → timeline chi tiết SV.
- Nếu client không gửi được (mất mạng): xếp hàng trong `sessionStorage`, gửi bù khi có mạng (`clientTs` giữ thời điểm thật).

## 3. Reload / resume
- Reload **không** mất bài: đáp án autosave qua outbox `localStorage` (`clientSeq`), thứ tự câu từ `attempt_question`, `expires_at` từ server.
- Quay lại: `GET /public/attempts/me` bằng token trong `localStorage`/`sessionStorage` (+ `device_id` trong `localStorage`). Ghi `PAGE_RELOAD` mức `INFO` (`counted=0`, không phạt oan).
- **[Đợt R — R6/B5]** Vào lại bằng MSSV + họ tên không bị chặn bởi `late_join_minutes`; nếu đổi thiết bị thì quét mặt lại (chỉ SV đang `FACE_EXEMPT` đổi thiết bị mới cần GV mở khoá — R5.2/D20).

## 4. Chống lộ đáp án / gian lận phía server
- DTO SV (`/public/exams/**`, `/public/attempts/me/**`) **tuyệt đối không bao giờ** chứa `is_correct`/`reference_answer`; test tự động kiểm tra JSON response không có khoá cấm.
- Không trả đáp án đúng cho SV sau nộp (chỉ trả điểm số/biên nhận). Phía Giảng viên soạn đề (`ExamEditor`) luôn hiển thị đáp án đúng để soạn/nhập Excel thuận tiện; chế độ *Xem trước kiểu SV (`/preview`)* ẩn đáp án khi `answers_hidden=true`.
- Server là nguồn thời gian; chặn PUT đáp án sau `expires_at` hoặc sau nộp.
- Xáo câu/đáp án mỗi lượt (D4).
- `attemptToken`: 32 byte ngẫu nhiên (SecureRandom, base64url); DB chỉ lưu SHA-256; gắn `device_id`; so khớp mỗi request.
- Nội dung SV nhập (tên, tự luận): lưu nguyên văn, **escape khi render** (Vue `{{ }}`), không `v-html`; giới hạn độ dài (tự luận ≤ 20 000 ký tự).

## 5. Bảo mật hệ thống
| Hạng mục | Quy định |
|---|---|
| Mật khẩu | BCrypt cost 10; tối thiểu 8 ký tự; bắt đổi lần đầu; khoá tạm luỹ tiến 1/3/5/10/20 phút sau mỗi 5 lần sai; admin khoá/mở thủ công (`02` §4) |
| JWT | HS256, secret từ env `JWT_SECRET`, hết hạn 8 h; lưu ở `localStorage` (kèm đọc fallback `sessionStorage`) để giữ phiên đăng nhập chung giữa các tab |
| Phân quyền | `@PreAuthorize` theo role + kiểm tra sở hữu ở service (`assertOwner`) |
| Rate limit | `/public/**`: 10 req/phút/IP cho `join`/`check-in`; `events` ≤ 60 req/phút/attempt |
| CORS | chỉ origin dev (`http://localhost:5173`) khi `dev`; prod local cùng origin |
| Truyền tải | HTTPS tự ký (SAN = IP LAN) vì Geolocation cần secure context; WebSocket dùng `wss` |
| Dữ liệu vị trí | Chỉ lưu `lat,lng,accuracy,distance` lúc điểm danh; không theo dõi liên tục; chỉ GV chủ buổi xem |
| CSRF | tắt (API stateless JWT/token header) |
| Log | không log token, mật khẩu, nội dung bài làm |
| Cấu hình nhạy cảm | mật khẩu DB/secret đọc từ env (mặc định local theo `09`), không commit secret thật ra ngoài local |

## 6. Giới hạn đã biết (ghi rõ cho GV)
- Không phát hiện được: điện thoại thứ hai, máy ảo/remote desktop, người ngồi cạnh, phần mềm bên thứ ba không kích hoạt sự kiện trình duyệt.
- `visibilitychange`/`blur` có thể kích hoạt do thông báo hệ thống → GV xem timeline trước khi kết luận.
- Fullscreen API khác nhau theo trình duyệt di động (iOS Safari hạn chế) → với SV dùng điện thoại, bỏ yêu cầu fullscreen và dựa vào `TAB_HIDDEN`.
- Phát hiện DevTools qua kích thước cửa sổ **không** dùng để tính vi phạm (nhiều false positive).

---

## 7. Đợt R — Mô hình đe doạ & chống gian lận bổ sung (`COMPLETED` — cập nhật 2026-11-25)
> Nguồn: `AGENT_PROMPT_PHU_LUC_R.md`; luật ở `02` §7; API ở `04` §10. Nguyên tắc không đổi: **phát hiện, ghi nhận, cảnh báo, GV quyết định** — không hứa chống 100%.

### 7.1 Gian lận → lớp phòng vệ → rủi ro còn lại
| Kiểu gian lận | Lớp chống (Phase) | Rủi ro còn lại (nói thẳng với GV) |
|---|---|---|
| Điểm danh hộ bằng QR chụp màn hình gửi bạn | QR xoay (R2.5) + GPS (R1.6) + B1 | **Mã 6 số không xoay** (đường vòng có chủ ý, D12). Người có mã + biết MSSV/họ tên bạn + ở gần lớp vẫn vào được; chủ yếu còn mặt (R11). GV có thể tắt `allow_manual_code` |
| Điểm danh hộ bằng MSSV + họ tên bạn | B1 (bắt buộc cả hai) + khuôn mặt (B6) + gắn thiết bị (B3) | Họ tên/MSSV là thông tin công khai trong lớp → B1 chỉ là rào cản nhỏ; **khuôn mặt là lớp chính**, nhưng không có liveness (ảnh in/màn hình có thể qua mặt) |
| Dò MSSV/họ tên bằng thử hàng loạt (enumeration) | thông báo lỗi chung `IDENTITY_MISMATCH` + rate limit theo IP/mã (R2.4) | Qua tunnel phải lấy IP thật (R7.1–R7.2), nếu không cả lớp dùng chung `127.0.0.1` |
| Giả GPS (mock location / devtools) | vùng đệm (R1.6), `OUT_OF_RANGE_NEAR`→`PENDING`, GV rà soát | Không chặn được ứng dụng giả GPS; geofence không đủ một mình khi đi qua internet — người ở xa chỉ cần giả toạ độ |
| Đổi/thêm thiết bị để qua mặt | B3 xuyên buổi (D20): thiết bị lạ gắn cờ thông tin `NEW_DEVICE` + WS `DEVICE_ALERT` + ghi lịch sử rà soát (`B7/R12`); vào lại thi yêu cầu quét mặt lại (trừ SV đang `FACE_EXEMPT` đổi thiết bị phải chờ GV mở khoá) | `deviceId` là UUID ở `localStorage` — xóa/giả được; chỉ là **tín hiệu**. Lớp chính là khuôn mặt (không liveness) |
| Chiếm lượt thi bằng MSSV người khác | B1 + `first_join_ip/ua` + cảnh báo khi join lần 2 khác thiết bị (R5.3) + mặt | Phụ thuộc GV phản ứng khi có cảnh báo |
| Người thứ hai thi hộ sau khi vào | **chưa có** (`face_recheck_count` 0–5 là tùy chọn, mặc định 0) | Chỉ giảm bớt khi GV bật quét lại; thất bại chỉ gắn cờ |
| Chia sẻ đáp án/đề ngoài lề | đáp án đúng không rời server; xáo đề theo seed | Không chặn được chụp/chuyển đề sang thiết bị khác |

### 7.2 Mô hình đe doạ khi chạy qua Quick Tunnel (trước R9)
| Mối đe doạ | Vì sao có | Giảm thiểu trong R7 | Chốt ở |
|---|---|---|---|
| URL `trycloudflare.com` bị lộ (chụp màn chiếu, chia sẻ) → người ngoài gọi API | URL ngẫu nhiên **không phải cơ chế bảo mật** | rào cản: rate limit, B1, GPS; **không đăng ký khuôn mặt thật, không điểm danh/thi thật** (A22, §8) | R9 |
| Giả header `CF-Connecting-IP` / `X-Forwarded-*` | nếu tin header từ mọi nguồn | `remoteip.internal-proxies` chỉ loopback; test giả mạo từ nguồn khác (R7.1) | R7.1 |
| Giả header `Host` để QR trỏ sai | `getEffectivePublicBaseUrl()` suy từ Host khi `PUBLIC_BASE_URL` trống | `app.public.allowed-hosts` (mẫu `*.trycloudflare.com`), QR chỉ sinh từ request **GV đã đăng nhập** | R9.3 siết |
| Rate limit sai vì mọi SV cùng IP `127.0.0.1` | cloudflared đứng giữa | `ClientIpResolver` một chỗ (R7.2); test T6 chạy **qua tunnel** | R7.2 |
| Nghe trộm/phát sai WS (không phân quyền `SUBSCRIBE`) | hiện trạng (§8) | **chưa giảm được** — chỉ dùng với người tin cậy | R9.4 |
| Tunnel ngắt/đổi URL giữa buổi | Quick Tunnel không cam kết uptime | outbox đáp án (R6), QR chỉ phát sau khi tunnel chạy, `/diag` trước buổi | R6, R7.7 |
| Quota/giới hạn đồng thời của Quick Tunnel | theo tài liệu Cloudflare (**xác minh lại**) | T10 đo với số SV thật; phương án khác nếu không đủ | T10 |

### 7.3 Mất mạng ≠ gian lận (R5.6, R6)
| Thời gian mất heartbeat | Hiển thị GV | Ghi nhận | Tính vi phạm? |
|---|---|---|---|
| < 20 s | bình thường | — | không |
| 20–45 s | "mất tín hiệu" (vàng) | — | không |
| > 45 s | offline (xám) | `exam_event` `NETWORK` (INFO, `counted=0`, kèm số giây) | **không** |
- **Đã triển khai**: `ExamAttemptScheduler` đọc ngưỡng từ `application.properties` (`heartbeat-timeout-seconds=20`, `heartbeat-grace-seconds=45`), ghi sự kiện `NETWORK` (`INFO`, `counted=0`) khi mất kết nối > 45 s; `NETWORK_OFFLINE`/`WS_DISCONNECT` trên client đều là `INFO`, tuyệt đối không biến mất mạng thành vi phạm tính điểm.
- Bài làm không mất khi mất mạng: outbox `localStorage` + `clientSeq` (`06` §9.5); nộp kèm `answers[]` nếu không flush được. Đồng hồ đếm ngược theo `serverTime` + hiệu chỉnh lệch; `expires_at` do server quyết (§3.4) — mất mạng **không** kéo dài thời gian.

### 7.4 Năng lực thiết bị (R3)
| Thiết bị | Fullscreen | Wake Lock | Ghi chú |
|---|---|---|---|
| iPhone Safari | **không có** → bỏ `requireFullscreen`, không tính `FULLSCREEN_EXIT` | có (iOS đủ mới) — dùng nếu có | camera/GPS cần HTTPS (Quick Tunnel đáp ứng) |
| Android Chrome | có | có | — |
| iPad (giả Mac) | tuỳ | tuỳ | phát hiện bằng `maxTouchPoints`, không chỉ UA |
| Laptop/PC | có | — | GPS = định vị Wi-Fi/IP, sai số lớn → `desktop_policy` |
| Trình duyệt nhúng (Zalo/FB/Messenger/Instagram/TikTok/Line) | không đáng tin | không | **chặn** bằng `DeviceGate`, yêu cầu mở Chrome/Safari (quyền vị trí/camera thường hỏng trong webview) |
> Bảng này là giả định thiết kế; **phải kiểm chứng trên thiết bị thật ở T9** (iPhone Safari, Android Chrome, laptop Chrome/Edge/Firefox, link mở trong Zalo).

### 7.5 Bảo vệ dữ liệu khuôn mặt (R11) — ràng buộc kiểm được bằng test
| Ràng buộc | Cách đảm bảo | Test |
|---|---|---|
| Không ai (SV/GV/ADMIN) lấy được ảnh/vector qua UI/API | không controller/DTO nào chứa; không endpoint trả file `data/face/` (không map static) | **T18** quét reflection mọi `@RestController` + DTO + cấu hình static resource |
| Ảnh/vector mã hoá khi lưu | AES-GCM, IV ngẫu nhiên mỗi bản ghi; khoá `FACE_DATA_KEY` tách DB | `FaceCryptoTest`: round-trip đúng, **sai khoá → lỗi xác thực**, sửa 1 byte → lỗi |
| Không ghi ảnh vào log/file xuất | log chỉ `studentCode`, kết quả, điểm; xuất file chỉ nhãn trạng thái | grep log sau T11–T17; kiểm 3 định dạng xuất |
| Không ghi video; tắt camera ngay | `track.stop()` sau khi chụp đủ khung; không `MediaRecorder` | review code + kiểm đèn camera tắt |
| `face-service` chỉ nghe loopback | bind `127.0.0.1:8099` + secret nội bộ (header) | thử gọi từ máy khác trong LAN → từ chối kết nối |
| Reset ảnh thật sự xoá | xoá file + NULL cột mã hoá | **T17** kiểm file không còn + cột NULL |
| Quét sau không lưu ảnh | `face_check` chỉ kết quả | đếm file `data/face/` không tăng sau lần quét thứ 2 |
- **Mất `FACE_DATA_KEY`/`.key` = mất toàn bộ mẫu** → sao lưu khoá tách khỏi dữ liệu (R9.8). Khoá tự sinh lần đầu chỉ dành cho dev, có cảnh báo log.
- **Đã chốt (2026-10-27, `ARCHITECTURE.md` §16 câu 5)**: không làm màn đồng ý / quy trình pháp lý riêng; cơ chế xoá duy nhất là **Reset ảnh** của GV. Lưu ý: dữ liệu sinh trắc thường được coi là dữ liệu cá nhân nhạy cảm — nên xác nhận với nhà trường (không phải tư vấn pháp lý).

### 7.6 Giới hạn đã biết mới (ghi rõ cho GV)
- Khuôn mặt không có liveness: ảnh in/màn hình/video có thể đánh lừa; có thể nhận nhầm hoặc không nhận ra (ánh sáng, khẩu trang, kính) → **GV sửa tay** sau khi SV báo trực tiếp.
- Mã phòng 6 số không xoay → chia sẻ được cho người ở xa nếu họ biết MSSV + họ tên + giả được GPS; chống bằng B1 + B3 + GPS + rate limit + mặt.
- `deviceId` web chỉ là tín hiệu (xoá `localStorage` là đổi).
- Qua Quick Tunnel: không bảo đảm uptime; có thể đổi URL khi chạy lại.

---

## 8. R9 — Go-live gate: hiện trạng đã xác minh & cách kiểm chứng (HOÃN tới "KÍCH HOẠT R9")
> **D15**: cấu hình bảo mật hoãn vì đang demo. Nhưng Quick Tunnel đưa app ra internet từ R7 → danh sách dưới đây là **điều kiện chặn** trước buổi thật. Agent **không sửa trước R9** (trừ phần R7.1 chỉ tin header từ loopback, vì nó thuộc chức năng tải).

| Mục | Hiện trạng (đã đọc code 2026-10-27) | Đích | Kiểm chứng |
|---|---|---|---|
| R9.1 JWT secret | `AppProperties.Jwt.secret` và `application.properties` đều có **chuỗi hex mặc định** `c7f8a9e0…` (không phải `change-me…` như tài liệu cũ ghi) | `JWT_SECRET` từ env ≥ 32 byte ngẫu nhiên; profile `tunnel/prod` **từ chối khởi động** nếu còn giá trị mặc định | test khởi động với secret mặc định → context fail; đổi secret → JWT cũ bị từ chối |
| R9.2 DB | `root` + mật khẩu mặc định **`123456`** trong code (`AGENT_PROMPT`/`09` cũ ghi `1234566` — **kiểm máy của bạn**, đặt `DB_PASSWORD`), `useSSL=false`, `allowPublicKeyRetrieval=true` | user riêng quyền tối thiểu trên schema `qr_attend_exam`; mật khẩu mạnh từ env; MySQL `bind-address=127.0.0.1` | `SHOW GRANTS`; `netstat` không thấy 3306 nghe ngoài loopback |
| R9.3 CORS/Origin | `WebSocketConfig`: `setAllowedOriginPatterns("*")` (cả SockJS và native); CORS HTTP **chưa đọc lại** (theo rà soát trước: `allowedOriginPatterns("*")` + `allowCredentials(true)`) | CORS đúng origin (cùng origin nên gần như không cần); WS `allowedOrigins` = host thật; `app.public.allowed-hosts` | gọi từ `Origin` lạ → bị từ chối; test Host giả |
| R9.4 WS phân quyền | `CONNECT` chỉ **gắn Principal nếu token hợp lệ, không từ chối** khi thiếu/sai; **không có** kiểm quyền `SUBSCRIBE` | bắt buộc xác thực ở `CONNECT`; `SUBSCRIBE`: SV chỉ `/user/queue/*` + `/topic/exam/{examId}/state` của đề mình; GV chỉ topic tài nguyên mình sở hữu; SV **không** subscribe kênh GV | test tự động: SV subscribe `/topic/exam/{id}/monitor` → bị chặn; GV A subscribe tài nguyên GV B → bị chặn |
| R9.5 Bí mật | `server.ssl.key-store-password=${SSL_PASSWORD:changeit}`; `.gitignore` chỉ 4 dòng, **không** loại `config/keystore.p12`/`.env`; mật khẩu tài khoản mẫu trong `sample-data.sql` (chưa đọc) | `.env` + `.gitignore`; xoá keystore/mật khẩu mặc định khỏi repo, xoay khoá nếu đã lộ; đổi mật khẩu tài khoản mẫu; log không ghi token | `git log -p` tìm secret; grep log |
| R9.6 Header & lỗi | chưa kiểm | `X-Content-Type-Options`, `Referrer-Policy`, `frame-ancestors 'none'`, CSP cơ bản; lỗi API không lộ stack (**đã đúng**: `GlobalExceptionHandler` trả thông báo chung cho `Exception`); tắt Swagger/actuator nhạy cảm | `curl -I` kiểm header; gọi `/actuator/*`, `/swagger-ui` |
| R9.7 Cloudflare | — | rate limiting `/api/v1/public/*`, Bot Fight Mode, tuỳ chọn Turnstile, tuỳ chọn Access cho GV/Admin (**Quick Tunnel không có tài khoản/dashboard → nhiều mục chỉ áp dụng khi có tunnel đặt tên**) | hướng dẫn ở `docs/10`; ghi rõ mục nào không khả dụng với Quick Tunnel |
| R9.8 Sao lưu | — | `mysqldump` hằng ngày + trước mỗi kỳ thi; **đã thử khôi phục 1 lần**; sao lưu `FACE_DATA_KEY` tách dữ liệu | diễn tập khôi phục ghi vào `09` §8 |

**Quy tắc vận hành trước R9** (đã chốt 2026-10-27 — `ARCHITECTURE.md` §16 câu 7): URL tunnel chỉ để **thử với người tin cậy**; không điểm danh/thi thật; không đăng ký khuôn mặt thật qua internet; đổi mật khẩu tài khoản mẫu; không để lộ URL trên màn chiếu khi chưa cần.
