# 06 — Thiết kế Frontend (Vue 3)

## 1. Công nghệ
Vue 3 `<script setup>` + TypeScript · Vite · Pinia · Vue Router (history mode, fallback về `index.html`) · Axios · `@stomp/stompjs` + `sockjs-client` · Element Plus (table/form/dialog) · `@vueuse/core`, `@vueuse/motion` · `qrcode` (render QR từ URL server cấp) · `echarts` (Dashboard) · `dayjs`.

## 2. Cấu trúc
```
frontend/src/
├─ api/            # axios instance (interceptor JWT/attempt token, lỗi chuẩn), module theo domain
├─ stores/         # auth, catalog, attendance, exam, monitor, ui (Pinia)
├─ composables/    # useStomp, useRealtimeList, useCountdown, useExamGuard, useQrDisplay, useConfirm
├─ router/         # guards theo role; route công khai /a/:token, /e/:token
├─ layouts/        # AdminLayout, TeacherLayout, ManagerLayout, PublicLayout (mobile-first)
├─ views/
│  ├─ auth/        # Login
│  ├─ admin/       # Users, ActivityLog
│  ├─ teacher/     # Dashboard, catalog/*, attendance/*, exams/*, history/*, report/Reports
│  ├─ manager/     # ManagerDashboard, ManagerClasses, ManagerAttendance, ManagerBans, ManagerGrades
│  └─ public/      # AttendanceJoin, ExamJoin, ExamLobby, ExamTake, ExamDone, ResultLookup
├─ components/     # DataTable, QrCard, LiveBadge, CountUp, ViolationBadge, ConfirmDialog, …
└─ styles/         # tokens (màu, spacing), transitions.scss
```

## 3. Route
| Path | View | Quyền |
|---|---|---|
| `/login` | Login | public |
| `/change-password` | đổi mật khẩu bắt buộc (chặn mọi route khác khi `mustChangePassword`) | any |
| `/admin/users` | Users | ADMIN |
| `/admin/activity-log` | ActivityLog (nhật ký hành vi, lịch sử đăng nhập) | ADMIN |
| `/` | Dashboard | TEACHER |
| `/catalog/{faculties,classes,subjects,students,sections}` | CRUD tables | TEACHER |
| `/reports` | Reports (thống kê cấm thi, điểm số, xuất file R5/R6) | TEACHER |
| `/attendance` · `/attendance/:id` | danh sách · phòng điểm danh live (OPEN) / rà soát (REVIEW) / xem (FINALIZED) | TEACHER |
| `/attendance/:id/present` | **Chế độ chiếu**: QR lớn + mã số bên dưới + đếm live (có số SV ngoài phạm vi) | TEACHER |
| `/exams` · `/exams/:id/edit` | danh sách · soạn đề | TEACHER |
| `/exams/:id/preview` | xem trước đề kiểu SV | TEACHER |
| `/exams/:id/room` | lobby → giám sát live | TEACHER |
| `/exams/:id/grading` | chấm/sửa/chốt | TEACHER |
| `/history` | lịch sử cây Khoa→Lớp→Môn→Bài thi | TEACHER |
| `/manager/dashboard` | ManagerDashboard (KPI, biểu đồ tròn/cột) | MANAGER |
| `/manager/classes` | ManagerClasses (danh sách lớp của khoa) | MANAGER |
| `/manager/attendance` | ManagerAttendance (tổng hợp điểm danh) | MANAGER |
| `/manager/bans` | ManagerBans (danh sách cấm thi / đủ ĐK) | MANAGER |
| `/manager/grades` | ManagerGrades (bảng điểm thi lớp HP) | MANAGER |
| `/a/:qrToken` | AttendanceJoin | public |
| `/e/:joinToken` | ExamJoin → Lobby → Take → Done | public (attempt token) |
| `/result` | ResultLookup | public |

> QR chứa URL `https://<LAN-IP>:8080/a/{token}` hoặc `/e/{token}` (history mode). Nếu server không cấu hình fallback, dùng hash `/#/a/{token}`. Lần đầu SV phải chấp nhận cảnh báo chứng chỉ tự ký (xem `09` §3).

## 4. Cập nhật không reload (nguyên tắc)
1. **Mutation**: gọi REST → dùng response cập nhật Pinia ngay (upsert/remove theo `id`) → UI phản ứng tức thì (optimistic nhẹ cho đổi trạng thái, rollback khi lỗi).
2. **Realtime**: `useStomp` (singleton) tự reconnect (backoff 1→10 s), re-subscribe, rồi gọi `resync()` của store tương ứng.
3. **`useRealtimeList(topic, store)`**: nhận `CREATED/UPDATED/DELETED` → upsert/remove; bỏ qua event do chính mình gây ra (`originId`).
4. Danh sách lớn (> 200 dòng): `el-table-v2` / virtual scroll; cập nhật theo lô `requestAnimationFrame`.
5. Mọi view có 3 trạng thái: loading skeleton · empty · error + nút thử lại.

## 5. Màn hình chính

**Đăng nhập & tài khoản**
- Login: khi bị khoá tạm hiện đếm ngược "Thử lại sau mm:ss" (từ `retryAfterSeconds`); khoá thủ công hiện "Liên hệ quản trị viên".
- Đổi mật khẩu bắt buộc: route guard chỉ cho vào `/change-password` khi `mustChangePassword`.
- Admin > Users: cột Trạng thái (*Hoạt động · Khoá tạm đến hh:mm (cấp n) · Bị khoá*), nút Khoá / Mở khoá (có xác nhận), cập nhật live qua `/topic/entities/users`.

**Phòng điểm danh (`/attendance/:id`)**
- Thanh trạng thái: DRAFT/OPEN/REVIEW/FINALIZED + nút hành động (Mở · Hoàn thành · Chốt · Mở lại · Xuất).
- Hộp thoại **Mở điểm danh**: **Lấy vị trí của tôi** (lấy mẫu ~10 s, hiện sai số; khuyên dùng điện thoại trong phòng) hoặc nhập tay lat/lng; **ô bán kính** (preset 20/30/50/100 m hoặc nhập 5–500 m; mặc định lấy từ lớp học phần); *Lưu làm mặc định lớp học phần*; công tắc `geo_required` (tắt cần xác nhận). Khi buổi đang OPEN có nút đổi nhanh bán kính.
- OPEN: QR + mã 6 số dưới QR (ghi chú "chưa dùng nhập"), bộ đếm Có mặt / Muộn / Ngoài phạm vi / Chờ xác nhận / Chưa quét (CountUp), bảng SV live (dòng mới trượt vào + highlight 1 s; dòng **cam "Ngoài phạm vi (xxx m)"**; dòng **vàng với ô trạng thái trống** cho SV chưa xác minh được GPS).
- REVIEW: bảng CRUD inline (đổi status bằng select, ghi chú, thêm/xoá), lọc theo trạng thái, cờ `DEVICE_DUP`/ngoài danh sách; **ô trạng thái trống (`PENDING`) tô vàng + banner "Còn n ô chưa quyết định"**; nút *Chốt* bị khoá tới khi n = 0; hộp thoại chốt ghi rõ "Chốt sẽ cộng buổi này vào điểm danh toàn phần của môn".
- Tổng hợp lớp học phần: ma trận SV × buổi, cột điểm trừ/điểm chuyên cần, nền **vàng/đỏ** theo luật `02`.

**Soạn đề (`/exams/:id/edit`)**
- Danh sách câu kéo-thả sắp xếp; editor câu (SINGLE/MULTIPLE/ESSAY), đáp án đúng đánh dấu; sau lưu: đáp án đúng **bị che** (••••) + nút *Hiện đáp án* (ghi log, tự che lại sau 15 giây). Badge "Sẽ xáo cho mỗi SV".
- Cấu hình: thời lượng, max_violations, auto-submit, fullscreen, hiện điểm ngay, giờ mở/đóng, **vị trí phòng thi (mặc định lấy từ lớp học phần); bán kính GV chọn trong hộp thoại *Xuất bản* (mặc định 20 m)**, xáo câu/đáp án; mỗi đáp án có tuỳ chọn *Ghim cuối*.

**Phòng thi GV (`/exams/:id/room`)**
- Lobby: QR + mã số, danh sách vào live, nút *Bắt đầu*; dòng **cam** cho SV `HOLD` (không GPS / sai số lớn / ngoài 20 m) với nút *Cho phép vào* · *Từ chối*.
- Giám sát: thẻ số liệu (Đã vào · Đang làm · Đã nộp · Vi phạm), bảng attempts (online chấm xanh, tiến độ progress bar, badge vi phạm, hành động), feed sự kiện bên phải, bộ lọc "chỉ vi phạm"; click 1 SV → timeline hành động (xem câu, đổi đáp án, nhàn rỗi > 60 s) lẫn vi phạm. Dòng vi phạm mới nháy đỏ 1.5 s + âm báo tuỳ chọn.
- Hành động: Cảnh báo (dialog nhập nội dung) · Ép nộp · Ép nộp tất cả · Gia hạn · Cho vào lại · Kết thúc.

**Chấm điểm (`/exams/:id/grading`)**
- Danh sách SV bên trái (trạng thái: chưa chấm/đã chấm), bài làm bên phải: từng câu — nội dung, trả lời SV, điểm tối đa, ô nhập điểm + nhận xét (autosave); tổng điểm tự cộng; *Sửa điểm tổng* (lý do); *Chốt điểm*.

**Nhật ký hoạt động (`/admin/activity-log`)**
- 3 tab phân loại: *Lịch sử đăng nhập*, *Thao tác Quản trị*, *Thao tác Giảng viên*.
- Bảng nhật ký với bộ lọc: người dùng, vai trò, hành vi, đối tượng, khoảng thời gian.
- Hiển thị đầy đủ: Thời gian (ISO formatted), Người thực hiện (Username + Role), Hành vi, Đối tượng & ID, Chi tiết payload JSON, Địa chỉ IP, User Agent.

**Cải tiến Danh mục (Catalog)**
- **Khoa (`/catalog/faculties`)**: Bỏ nút Sửa/Xóa; thêm nút "Xem chi tiết" điều hướng sang `/catalog/subjects?facultyId={id}` lọc môn học theo khoa. Admin hỗ trợ gán khoa cho GV.
- **Môn học (`/catalog/subjects`)**: Thêm nút "+ Thêm môn học", thêm 2 nút điều hướng nhanh: "Lớp học phần" (`/catalog/sections?subjectId={id}`) và "Lớp dạy" (`/catalog/classes?subjectId={id}`). Click tên môn mở Drawer xem chi tiết thông tin và danh sách SV trong các lớp học phần.
- **Lớp dạy (`/catalog/classes`)**: Đổi tên hiển thị từ "Lớp sinh hoạt" thành "Lớp dạy". Drawer danh sách SV có nút Sửa thông tin SV trực tiếp trước nút Xóa.
- **Sinh viên (`/catalog/students`)**: Cung cấp đầy đủ Thêm/Sửa/Xóa sinh viên; bảng hiển thị cột Lớp mà SV trực tiếp theo học.
- **Lớp học phần (`/catalog/sections`)**: Cố định min-width cho cột "Điểm gốc" chuyên cần tránh tràn chữ hoặc co kéo giao diện.

**Thống kê & Báo cáo Giảng viên (`/reports`)**
- Thống kê sinh viên cấm thi / đủ điều kiện thi theo lớp học phần; thống kê phân bố điểm, điểm trung bình lớp.
- Nút xuất báo cáo R5 (cấm thi / đủ ĐK) và R6 (phân bố điểm thi) theo 3 định dạng Excel (.xlsx), PDF (.pdf), Word (.docx).

**Dashboard Quản lý Khoa (`/manager/**`)**
- Bố cục `ManagerLayout` với thanh điều hướng riêng: Tổng quan, Lớp dạy, Điểm danh, Cấm thi, Điểm thi.
- 4 thẻ thống kê tổng quan khoa: Giảng viên, Lớp dạy, Sinh viên, Lớp học phần.
- Biểu đồ tròn ECharts: Tỷ lệ chuyên cần (Có mặt/Muộn/Nghỉ CP/Nghỉ KP), Tỷ lệ cấm thi.
- Biểu đồ cột ECharts: Phân bố phổ điểm theo khoảng (Kém, TB, Khá, Giỏi, Xuất sắc), So sánh tỷ lệ điểm danh giữa các lớp.
- Tương tác Drill-down: Click vào cột/miếng biểu đồ để mở danh sách chi tiết sinh viên tương ứng.
- Xem chi tiết lớp dạy, sinh viên, điểm danh, điểm thi và xuất báo cáo tổng hợp cấp khoa.

**Phía SV (mobile-first)**
- `AttendanceJoin`: card thông tin buổi → nhập MSSV (tự điền tên nếu có trong roster) → bấm *Điểm danh* → trình duyệt xin quyền vị trí (có giải thích lý do) → thành công: màn có giờ + animation tick; **ngoài phạm vi**: màn cảnh báo cam "Bạn cách lớp xxx m, bị ghi vắng" + nút *Thử lại*; **không GPS / sai số lớn**: màn "Đang chờ giảng viên xác nhận" + hướng dẫn bật vị trí chính xác cao + nút *Thử lại*.
- `ExamJoin/Lobby`: nhập thông tin + cho phép vị trí → "Đang chờ giảng viên bắt đầu" (pulse); nếu `HOLD`: màn "Chưa xác minh vị trí / chờ giảng viên cho phép" + *Thử lại*.
- `ExamTake`: thanh đồng hồ cố định (server-synced), thanh điều hướng câu (đã làm/chưa làm), nội dung câu, nút Trước/Sau/Nộp (xác nhận). Modal cảnh báo vi phạm. Yêu cầu fullscreen khi bật (nút "Vào chế độ thi").
- `ExamDone`: MCQ hiện điểm (CountUp); ESSAY: "Đã nộp bài — điểm sẽ được thông báo sau". Hiện mã tra cứu `[AGENT-ADDED]`.

## 6. `useExamGuard` (tóm tắt)
Đăng ký listener khi vào `ExamTake`, gỡ khi nộp; gom sự kiện → hàng đợi → `POST /events` (gửi ngay với WARN/CRITICAL, batch 5 s với INFO); phát `onViolation` để hiện modal cục bộ ngay (không chờ server); chặn `copy/cut/paste/contextmenu/selectstart` trên vùng đề; `beforeunload` cảnh báo rời trang. Chi tiết sự kiện: `05`.

## 7. Animation (hiệu năng trước, đẹp sau)
- Chỉ animate `transform` + `opacity`; 150–300 ms; easing `cubic-bezier(.2,.8,.2,1)`.
- Chuyển trang: `<Transition mode="out-in">` fade + trượt 8 px. Danh sách live: `<TransitionGroup>` (enter: trượt xuống + highlight; leave: fade; move: FLIP).
- Số liệu: `CountUp`. Badge vi phạm: pulse. Skeleton shimmer khi loading.
- Đồng hồ thi: vòng tròn SVG đếm ngược, chuyển đỏ khi còn < 5 phút; thẻ giám sát rung nhẹ khi có vi phạm; dialog scale + fade 200 ms.
- Tắt khi `prefers-reduced-motion: reduce`. Trên trang SV (điện thoại yếu) dùng bộ animation rút gọn.
- Không animate từng dòng khi cập nhật > 50 dòng cùng lúc (batch, bỏ hiệu ứng).

## 8. Quản lý token & trạng thái
- JWT GV: `sessionStorage` (xoá khi đóng tab) — axios interceptor gắn header; 401 → về `/login`.
- SV: `attemptToken` + `deviceId` (UUID, `localStorage`) + hàng đợi sự kiện chưa gửi (`sessionStorage`).
- Đồng hồ: `useCountdown(expiresAt, serverNow)` tính `offset = serverNow − Date.now()` lúc nhận dữ liệu; đồng bộ lại khi nhận `TIME_SYNC` (mỗi 60 s).
- **[Đợt R]** `attemptToken`/`deviceId`/bản nháp đáp án chuyển sang `localStorage` (bảng khoá ở §9.5); đồng hồ dùng `useServerClock` (§9.2). JWT GV vẫn `sessionStorage`.

---

## 9. Đợt R — Frontend (`PLANNED`)
> Nguồn: `AGENT_PROMPT_PHU_LUC_R.md`; luật `02` §7; API `04` §10; task `08` Phase R. UI tiếng Việt, identifier tiếng Anh (§3.8). Chuỗi hiển thị dưới đây là **bản nháp copy**, phải kiểm lại trên thiết bị thật (T9).

### 9.1 Route mới / thay đổi
| Path | View | Quyền | Ghi chú |
|---|---|---|---|
| `/join` | `public/Join` | public | 2 tab: **Quét/Mở link** · **Nhập mã 6 số**; tab quét dùng webcam trên laptop (R3.6) |
| `/j/:code` | `public/Join` (tự điền mã) | public | link ngắn ≡ nhập mã; **không** chứa token |
| `/diag` | `public/Diag` | public | chẩn đoán, không lộ dữ liệu (R7.7) |
| `/a/:qrToken`, `/e/:joinToken` | giữ nguyên | public | thêm bước **xác nhận Môn – Lớp – Ca/Phòng** trước khi nhập MSSV (B4) |
| `/face` | `teacher/face/FaceManagement` | TEACHER | màn "Khuôn mặt" (R11.9) — **không ảnh** |
| `/attendance/:id`, `/exams/:id/room` | mở rộng | TEACHER | `RoomBadge`, QR xoay, banner localhost, cảnh báo thiết bị/mặt, thống kê GPS |
SPA fallback phải phục vụ `/join`, `/j/**`, `/diag`, `/exam/**` (`SpaWebMvcConfig`, R7.4). Thứ tự luồng SV: **`/join` (mã) hoặc quét QR → xác nhận ca/phòng → `DeviceGate` → nhập MSSV + họ tên → GPS → quét mặt → kết quả**.

### 9.2 Composable & component mới
| Tên | Vai trò | Task |
|---|---|---|
| `useDeviceProfile` | phát hiện `os`, `formFactor`, `browser`, `inAppBrowser`, `isSecureContext`, `hasGeolocation`, `fullscreenSupported`, `hasCamera`, trạng thái quyền vị trí/camera; **chỉ để chọn màn hình**, server mới quyết `device_class` | R3.1 |
| `useAnswerOutbox` | outbox đáp án + backoff + flush (§9.5) | R6 |
| `useServerClock` | `serverTime` + hiệu chỉnh lệch (không dùng `Date.now()` trực tiếp để đếm ngược); dùng chung cho `/diag` | R7.8 |
| `useFaceCapture` | `getUserMedia` camera trước, chụp ~3 khung/~2 s, nén JPEG ~480 px, **`track.stop()` ngay**, không ghi video | R11.4 |
| `useJoinFlow` | state machine luồng SV (§9.3), tự thử lại khi 503/429 | R2, R11 |
| `DeviceGate.vue` | màn chặn trước form (HTTPS, trình duyệt nhúng, quyền vị trí, quyền camera) | R3.2 |
| `RoomBadge.vue` | tên ca/phòng **lớn** cạnh QR/mã (GV) và trên màn xác nhận (SV) | R2.3 |
| `RotatingQrCard.vue` | QR tự đổi + vòng đếm ngược; poll `GET …/qr` tại `validUntil` | R2.5 |
| `FaceCaptureDialog.vue` | khung xem trước camera + hướng dẫn + "đang xử lý…" | R11.8 |
| `DeviceApprovalList.vue` | thiết bị mới chờ GV duyệt (chỉ hiện khi `cross-session-enforce=true`, D7) | R11.7 |
| `GeoStatsChart.vue` | phân bố `accuracy_m`/`distance_m` (ECharts) | R7.11 |

### 9.3 State machine luồng SV
```mermaid
stateDiagram-v2
  [*] --> Resolve: nhập mã /join /j/{code}
  [*] --> Info: quét QR /a/{token} /e/{token}
  Resolve --> Confirm: 200 resolve
  Resolve --> Resolve: 404 JOIN_CODE_INVALID (thông báo chung)
  Info --> Confirm: 200 thông tin + checkInTicket + captureNonce
  Info --> Info: 401 TOKEN_INVALID (QR đã đổi) → yêu cầu quét lại
  Confirm --> Gate: SV xác nhận Môn – Lớp – Ca/Phòng
  Gate --> Form: đủ HTTPS + không phải trình duyệt nhúng + quyền OK
  Gate --> Gate: chặn (hướng dẫn theo OS)
  Form --> Geo: nhập MSSV + họ tên
  Geo --> Face: lấy GPS (watchPosition ≤ 15 s)
  Face --> Submit: chụp ~3 khung (hoặc bỏ qua nếu miễn/tắt)
  Submit --> Done: 200 (PRESENT/LATE/PENDING/UNEXCUSED, faceStatus)
  Submit --> Form: 422 IDENTITY_MISMATCH (lỗi chung)
  Submit --> Submit: 503/429/mất mạng → tự thử lại (idempotent)
  Done --> [*]
```
Mất mạng khi gửi điểm danh → nút **Thử lại** (đã idempotent ở server, R4.5). Camera/GPS không lấy được **không** chặn gửi: server ghi `PENDING`/`FACE_MISSING` và SV thấy thông báo chờ GV xác nhận.

### 9.4 Chuỗi hiển thị cố định cho SV (bản nháp)
| Tình huống | Nội dung |
|---|---|
| `IDENTITY_MISMATCH` | "Thông tin không khớp danh sách lớp. Hãy kiểm tra lại MSSV và họ tên." *(không nêu trường nào sai)* |
| `JOIN_CODE_INVALID` | "Mã không đúng hoặc phòng đã đóng. Hãy kiểm tra lại với giảng viên." |
| QR xoay hết hạn | "Mã QR đã đổi. Hãy quét lại mã đang hiển thị trên màn hình lớp." |
| Không HTTPS | "Trang này chưa dùng kết nối an toàn (https) nên không thể lấy vị trí/camera. Hãy mở đúng đường dẫn https mà giảng viên cung cấp." |
| Trình duyệt nhúng | "Bạn đang mở trong ứng dụng (Zalo/Facebook/…). Ứng dụng này thường chặn vị trí và camera. Hãy sao chép link rồi mở bằng Chrome hoặc Safari." + nút **Sao chép link** (Android: link `intent://` mở Chrome) |
| Quyền vị trí bị từ chối | hướng dẫn theo OS: **Android Chrome** — biểu tượng cài đặt cạnh thanh địa chỉ → Quyền → Vị trí → Cho phép (và bật Vị trí trong Cài đặt máy); **iPhone Safari** — Cài đặt → Quyền riêng tư & Bảo mật → Dịch vụ định vị → bật, rồi Safari (Website) → Cho phép; **Windows** — Cài đặt → Quyền riêng tư → Vị trí → bật + biểu tượng ổ khóa trên thanh địa chỉ → Cho phép vị trí; **macOS** — Cài đặt hệ thống → Quyền riêng tư & Bảo mật → Dịch vụ định vị → bật cho trình duyệt |
| Quyền camera bị từ chối | hướng dẫn tương tự theo OS (mục Camera); nút **Thử lại**; nếu không được: "Không quét được khuôn mặt. Điểm danh của bạn sẽ chờ giảng viên xác nhận." |
| Hướng dẫn trước khi quét | "Đủ sáng, nhìn thẳng vào camera, bỏ khẩu trang/kính râm." |
| **Dòng cố định khi quét mặt** | "Việc quét mặt do hệ thống tự động xác nhận; giảng viên không xem được ảnh của bạn." |
| `FACE_FAILED` | "Hệ thống chưa nhận ra bạn. Hãy báo giảng viên để xác nhận trực tiếp." |
| `OUT_OF_RANGE_NEAR` | "Bạn hơi xa vị trí lớp ({d} m, cho phép {r} m); điểm danh đang chờ giảng viên xác nhận." |
| `OUT_OF_RANGE` | "Bạn cách lớp {d} m (cho phép {r} m) nên bị ghi vắng. Nếu đang trong lớp, hãy bật GPS chính xác cao và điểm danh lại." |
| `NEW_DEVICE` (`enforce=true`) | "Đây là thiết bị mới của bạn. Cần quét khuôn mặt và giảng viên xác nhận thiết bị." |
| `NEW_DEVICE` (`enforce=false`, Quick Tunnel — D7) | "Bạn đang dùng thiết bị hoặc địa chỉ mới. Hãy quét lại khuôn mặt để tiếp tục; giảng viên sẽ được thông báo." |
| Đổi thiết bị khi đang được miễn quét | "Bạn đang được miễn quét mặt nên cần giảng viên xác nhận khi đổi thiết bị." + (thi) nút **Yêu cầu giáo viên mở khoá thiết bị** / (điểm danh) màn chờ GV |
| `DEVICE_MISMATCH` (thi) | "Lượt thi này đang gắn với thiết bị khác." + nút **Yêu cầu giáo viên mở khoá thiết bị** |
| `DEVICE_NOT_ALLOWED` | "Buổi này yêu cầu dùng điện thoại." |
| `NOT_ADMITTED` (thi, đề đã kết thúc) | "Bạn chưa được vào thi vì chưa được giảng viên xác nhận. Hãy liên hệ giảng viên." (không dùng chữ "bị từ chối") |
| 429 | "Bạn thao tác quá nhanh. Thử lại sau mm:ss." (đếm ngược từ `Retry-After`) |
| 503 | "Hệ thống đang bận, đang tự thử lại…" |
| Đã khôi phục bài | banner "Đã khôi phục bài làm" |
| Chỉ báo lưu | `Đã lưu lúc hh:mm:ss` · `Đang lưu…` · `Mất kết nối — bài được lưu tạm trên máy, đừng đóng trang` |

### 9.5 Outbox đáp án & khoá `localStorage` (R6)
| Khoá | Nội dung | Vòng đời |
|---|---|---|
| `qae:attempt:{examId}` | `{attemptToken, deviceId, studentCode, fullName, expiresAt}` | hết hạn `expiresAt + 10 phút`; xoá khi đã nộp |
| `qae:draft:{attemptId}` | `{ [questionId]: { value, seq, ts, synced } }` | xoá sau khi nộp thành công |
| `deviceId` | UUID (giữ nguyên khoá hiện có) | lâu dài; **chỉ là tín hiệu** |
Mọi thao tác `localStorage` bọc `try/catch` (Safari chế độ riêng tư, quota); lỗi → chỉ báo "không lưu tạm được trên máy" và vẫn gửi server.

```
onAnswerChange(q, value):
  seq[q] = (seq[q] ?? 0) + 1
  draft[q] = { value, seq: seq[q], ts: now, synced: false }   // ghi local ĐỒNG BỘ ngay (essay throttle ~300 ms)
  schedule send(q)
send(q):
  PUT /answers/{q} { value, clientSeq: draft[q].seq }
    200 (kể cả stale:true)      → nếu draft[q].seq == seq gửi đi: synced = true
    mạng/5xx/503/408/429        → backoff 1→2→4… ≤ 15 s, thử lại (tôn trọng Retry-After)
    4xx khác                   → không thử lại, báo lỗi
flush(): gửi mọi draft có synced=false   // gọi khi: online, visibilitychange→visible, pagehide, beforeunload (fetch keepalive + X-Attempt-Token, KHÔNG sendBeacon), mỗi 10 s, trước đổi câu/nộp
submit(): flush ≤ 10 s; còn unsynced → POST /submit kèm toàn bộ answers[] + seq
restore(): gộp draft local unsynced với GET /attempts/me theo seq; bản local mới hơn → gửi lại
```
Trạng thái chỉ báo: `saved` (tất cả synced) · `saving` (có unsynced + đang gửi) · `offline` (unsynced + mạng lỗi). `beforeunload` cảnh báo khi còn unsynced.

### 9.6 WebSocket phía client (R7.5)
- URL **tương đối** `/ws`; scheme suy từ `location.protocol` (https → wss). Không hard-code host/port.
- STOMP heartbeat ≤ 25 s mỗi chiều (cần cấu hình `TaskScheduler` ở server); reconnect backoff **có jitter** 1→10 s; **resync REST sau mỗi lần nối lại** (`monitor`, `records`, `attempts/me`).
- Giữ SockJS fallback. **Dự phòng (A31)**: nếu T9 cho thấy WS/SockJS hỏng qua Quick Tunnel → SV poll `GET attempts/me` 3 s, GV poll `/monitor` 3 s (công tắc cấu hình, không phải mặc định).

### 9.7 Màn hình Giảng viên thay đổi
- **Hộp thoại *Mở điểm danh* / *Xuất bản*** thêm: **Tên ca/phòng** (≤ 80 ký tự) · **QR xoay** (`0` = tắt; mặc định 30 s; chỉ điểm danh) · **Cho phép nhập mã 6 số** (mặc định bật; lưu ý "mã không xoay") · **Máy tính/laptop** (`PENDING`/`RELAXED`/`BLOCK`) · **Sai số GPS tối đa** (gợi ý = 2× bán kính, tự đổi khi đổi bán kính, sửa tay được 5–500) · (thi) **Quét lại mặt giữa giờ** 0–5.
- **Panel "Vào phòng" / chế độ chiếu**: `RoomBadge` lớn + **địa chỉ (host)** + QR + **mã 6 số** rất lớn (SV dùng laptop phải gõ tay địa chỉ Quick Tunnel) + nút **Sao chép địa chỉ**; `RotatingQrCard` có vòng đếm ngược. **Banner đỏ + chặn nút "Hiện QR cho sinh viên"** khi `warnings` có `QR_BASE_URL_LOCALHOST` (có công tắc dev).
- **Thống kê GPS** (sau buổi): histogram `accuracy_m` và `distance_m`, vạch dọc tại `r`, `2r` và `A`; dòng gợi ý bán kính (chỉ gợi ý).
- **Thiết bị & mặt trong bảng live**: huy hiệu `Thiết bị mới`, `Thiết bị trùng`, `Thiếu quét mặt`, `Mặt không khớp`, `Hơi xa`; cột `Thiết bị` (`phone/tablet/desktop`); ô `PENDING` do mặt/GPS tô vàng + nhãn lý do ("Thiếu quét khuôn mặt" / "Khuôn mặt không khớp" / "Chờ xác nhận vị trí"). Banner `ROSTER_CHANGED` ("SV này đã bị xoá khỏi danh sách lớp"). Banner `face-service` không chạy ("Quét mặt tạm không khả dụng — mọi SV sẽ ghi *Thiếu quét khuôn mặt*").
- **Màn "Khuôn mặt" (`/face`)** — **không avatar, không xem trước ảnh ở bất kỳ đâu**: 3 tab *Sinh viên* (Chưa đăng ký / Đã đăng ký / Đang được miễn) · *Cần xử lý* (`FACE_MISSING`/`FACE_FAILED` + **điểm số** + nút đặt trạng thái thủ công, lý do bắt buộc) · *Miễn quét* (danh sách + **Bỏ miễn**). Menu từng dòng: **Reset ảnh** (hộp thoại xác nhận: "Xóa ảnh và dữ liệu khuôn mặt đã đăng ký của {tên}? Sinh viên sẽ đăng ký lại ở lần điểm danh/vào thi tiếp theo.") · **Miễn quét** (phạm vi `Đến khi bỏ miễn` / `Chỉ buổi này` / `Chỉ đề này`, lý do, hạn tùy chọn; **chọn sẵn `Chỉ buổi này`/`Chỉ đề này` theo ngữ cảnh đang mở, `Đến khi bỏ miễn` phải chọn tay; mở từ danh sách SV không có buổi/đề hiện tại thì GV phải chọn tường minh** — A36) · **Đặt trạng thái**. Thao tác cũng có ngay từ dòng SV ở bảng điểm danh/lượt thi. Cập nhật realtime qua `/topic/teacher/{id}/face` (§3.2). Banner trạng thái `face-service`.
- **Duyệt thiết bị mới** (`DeviceApprovalList`): nhãn thiết bị + lần dùng đầu; nút **Duyệt** (xác nhận) / **Thu hồi**. Chỉ hiện khi `cross-session-enforce=true`; với `false` (Quick Tunnel, D7) GV chỉ thấy huy hiệu `Thiết bị mới` + toast `DEVICE_ALERT` (không cần thao tác); riêng SV đang miễn quét đổi thiết bị vẫn cần GV xử lý.
- **Yêu cầu mở khoá thiết bị** (thi): thẻ/toast realtime `DEVICE_UNLOCK_REQUESTED` với nút **Chấp nhận** (xác nhận, ghi `audit_log`).
- **Toast đổi thiết bị (điểm danh)**: khi SV điểm danh bằng thiết bị khác lần đầu, GV **đang xem buổi** thấy toast "Thiết bị đã thay đổi so với lần đầu — {Họ tên} ({MSSV})" + huy hiệu `Thiết bị mới` trong bảng live (không cần thao tác, không chặn SV). Luôn được ghi vào lịch sử (§9.9).
- **Trạng thái `NOT_ADMITTED`** ở bảng giám sát thi: nhãn "Chưa được vào thi" (xám outline), nút **Từ chối chính thức** (xác nhận → `DENIED`, `audit_log`).

### 9.8 Responsive & thiết bị (R3.5)
| Breakpoint | Layout |
|---|---|
| `< 640px` | 1 cột; thanh điều hướng câu dạng lưới thu gọn/ngăn kéo; nút ≥ 44 px |
| `640–1023px` | 1 cột rộng, form căn giữa |
| `≥ 1024px` | 2 cột: nội dung câu hỏi + bảng điều hướng câu |
- `viewport`: bỏ `maximum-scale`/`user-scalable=no`; thêm `viewport-fit=cover`; dùng `100dvh`, `env(safe-area-inset-*)`.
- Kiểm 360×640, 390×844, 768×1024, 1366×768, 1920×1080. iPhone: không hiện nút "Vào chế độ thi" (không có Fullscreen API); Wake Lock nếu có.
- Animation: giữ §7; không animate nặng trên `FaceCaptureDialog` (máy yếu).

### 9.9 Màn Rà soát lịch sử thiết bị & khuôn mặt (B7, R12.5)
- **Hai nơi duy nhất**: tab **"Lịch sử"** trong màn buổi khi `OPEN/REVIEW` (trước *Chốt*) và màn **"Rà soát học phần"** (ma trận SV × buổi). Không xuất hiện ở bảng live, báo cáo, màn SV hay file xuất; **không có nút xuất**.
- **Ma trận**: hàng = SV, cột = buổi 1…N (N = số buổi đã tạo, tối đa `total_sessions`; buổi chưa diễn ra hiển thị "—"; cột mới xuất hiện khi GV tạo buổi). Mỗi ô: trạng thái điểm danh + biểu tượng khuôn mặt (**Khớp** xanh · **Không khớp** đỏ · Thiếu quét xám · Miễn quét tím · Đăng ký lần đầu xanh dương) + biểu tượng máy (⚠ "Thiết bị đã thay đổi so với lần đầu").
- **Ngăn kéo chi tiết một SV**: từng buổi với nhãn máy ("iPhone · Safari"), loại thiết bị, số lần thử quét mặt và **điểm số**, mốc Reset ảnh / Miễn quét. **Không avatar, không ảnh ở bất kỳ đâu.**
- **Dòng tóm tắt** mỗi SV (số lần đổi thiết bị · số lần Không khớp · số buổi Thiếu quét) để GV chú ý; chỉ để xem, không tự đổi trạng thái.
- Sau khi lớp "Đã hoàn thành": màn chỉ đọc, ma trận không thêm cột `[ASSUMPTION A38]`.
