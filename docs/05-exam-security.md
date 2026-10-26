# 05 — Bảo mật & chống gian lận khi thi

> Nguyên tắc: trình duyệt **không thể** chặn tuyệt đối gian lận. Hệ thống **phát hiện, ghi nhận, cảnh báo, báo GV** và cho GV quyền xử lý. Không hứa "chống 100%".

## 1. Sự kiện phát hiện (client `useExamGuard` → server)
| `type` | Cách phát hiện | Severity | Tính vi phạm |
|---|---|---|---|
| `TAB_HIDDEN` | `document.visibilitychange` (hidden) | WARN | ✔ |
| `WINDOW_BLUR` | `window.blur` > 3 s (không trùng TAB_HIDDEN) | WARN | ✘* |
| `FULLSCREEN_EXIT` | `fullscreenchange` khi `require_fullscreen` | WARN | ✔ |
| `PAGE_RELOAD` | cờ `sessionStorage` + `performance.getEntriesByType('navigation')`=reload, hoặc server thấy `resume` | WARN | ✔ |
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

`✘*` = nhóm **mềm**: ghi log + hiện cảnh báo trên máy SV nhưng **không** tăng `violation_count` (bật `exam.count_soft_events` để tính). Nhóm **tính vi phạm** mặc định: `TAB_HIDDEN`, `FULLSCREEN_EXIT`, `PAGE_RELOAD`, `MULTI_TAB`, `DEVICE_CHANGED`.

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
- Reload **không** mất bài: đáp án autosave (debounce 800 ms, retry), thứ tự câu từ `attempt_question`, `expires_at` từ server.
- Quay lại: `GET /public/attempts/me` bằng token trong `sessionStorage` (+ `device_id` trong `localStorage`). Ghi `PAGE_RELOAD` (WARN, tính vi phạm).
- Token mất (xoá storage) → vào lại cần GV *Cho vào lại* `[AGENT-ADDED]`.

## 4. Chống lộ đáp án / gian lận phía server
- DTO SV không chứa `is_correct`/`reference_answer`; test: duyệt JSON response `/attempts/me` đảm bảo không có khoá cấm.
- Không trả đáp án đúng sau nộp (chỉ điểm). GV *Hiện đáp án* → audit.
- Server là nguồn thời gian; chặn PUT đáp án sau `expires_at` hoặc sau nộp.
- Xáo câu/đáp án mỗi lượt (D4).
- `attemptToken`: 32 byte ngẫu nhiên (SecureRandom, base64url); DB chỉ lưu SHA-256; gắn `device_id`; so khớp mỗi request.
- Nội dung SV nhập (tên, tự luận): lưu nguyên văn, **escape khi render** (Vue `{{ }}`), không `v-html`; giới hạn độ dài (tự luận ≤ 20 000 ký tự).

## 5. Bảo mật hệ thống
| Hạng mục | Quy định |
|---|---|
| Mật khẩu | BCrypt cost 10; tối thiểu 8 ký tự; bắt đổi lần đầu; khoá tạm luỹ tiến 1/3/5/10/20 phút sau mỗi 5 lần sai; admin khoá/mở thủ công (`02` §4) |
| JWT | HS256, secret từ env `JWT_SECRET`, hết hạn 8 h; không lưu `localStorage` nếu có cách khác — chấp nhận `sessionStorage` cho local |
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
