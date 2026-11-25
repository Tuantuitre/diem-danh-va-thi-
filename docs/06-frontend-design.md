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

> QR chứa 1 URL HTTPS sạch duy nhất `https://<domain-tunnel-hoặc-LAN:8088>/a/{token}` hoặc `/e/{token}` (history mode, không gắn query `?device=...`; thiết bị quét tự động thích nghi giao diện theo `User-Agent` và `useDeviceProfile`).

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
- OPEN: QR xoay vòng + mã phòng 6 số dưới QR (dùng để nhập tay trên `/join` khi bật `allow_manual_code`), nút **Chiếu QR** (`@present` điều hướng tới `/attendance/:id/present`), bộ đếm Có mặt / Muộn / Ngoài phạm vi / Chờ xác nhận / Chưa quét (CountUp), bảng SV live + silent polling 3 s.
- REVIEW: bảng CRUD inline (đổi status bằng select, ghi chú, thêm/xoá) + nút **Duyệt hàng loạt SV chờ xử lý (`NEW-019`)**, lọc theo trạng thái, cờ `DEVICE_DUP`/`NEW_DEVICE`; **ô trạng thái trống (`PENDING`) tô vàng + banner "Còn n ô chưa quyết định"**; nút *Chốt* bị khoá tới khi n = 0; hộp thoại chốt ghi rõ "Chốt sẽ cộng buổi này vào điểm danh toàn phần của môn".
- Tổng hợp lớp học phần: ma trận SV × buổi, cột điểm trừ/điểm chuyên cần, nền **vàng/đỏ** theo luật `02`.

**Soạn đề (`/exams/:id/edit`)**
- Danh sách câu hỏi hỗ trợ cả trắc nghiệm (`SINGLE`, `MULTIPLE`) và tự luận (`ESSAY`) trong cùng đề thi; **đáp án đúng luôn hiển thị trực tiếp cho Giảng viên** (kể cả ngay sau khi nhập từ file Excel — đã gỡ bỏ hoàn toàn cơ chế che giấu & đếm ngược 15 giây phía GV).
- Khi bấm **Lưu đề thi**: kiểm tra tuần tự từ thấp đến cao (`Câu 1 → Câu N`), báo chính xác câu đầu tiên thiếu đáp án và tự cuộn tới câu đó; câu tự luận (`ESSAY`) không bắt buộc nhập đáp án mẫu hay phương án trả lời.
- Khi mở đề khác trạng thái `DRAFT`, hiển thị thanh thông báo chế độ chỉ xem đúng nghiệp vụ theo từng trạng thái (`PUBLISHED`, `RUNNING`, `ENDED/GRADING`, `FINALIZED` — *Đã chốt điểm* / *Đã hoàn thành*).

**Phòng thi GV (`/exams/:id/room`)**
- Lobby: QR + mã 6 số, danh sách vào live, nút *Bắt đầu thi*; dòng **cam** cho SV `HOLD` (không GPS / sai số lớn / ngoài bán kính / khuôn mặt chưa khớp) với nút *Cho phép vào*, *Cho phép tất cả (`NEW-021`)*, *Từ chối*, *Reset lượt*.
- Giám sát: bố cục 2 cột `.cockpit-layout` **khoá cố định** trên máy tính (`minmax(0, 1fr) 340px`: bảng thí sinh bên trái cuộn ngang độc lập `overflow-x: auto`, cột `Nhật ký vi phạm & Hoạt động` bên phải rộng `340px` `position: sticky; top: 20px` không bị trôi xa hay tụt xuống đáy khi zoom trình duyệt `Ctrl +`/`Ctrl -`; chỉ gập 1 cột ở điện thoại `≤ 640px`).
- Hành động: Cảnh báo (kèm mẫu câu nhanh) · Ép nộp · Ép nộp tất cả · Gia hạn · Đặt lại lượt thi · Kết thúc thi.

**Chấm điểm (`/exams/:id/grading`)**
- Danh sách SV bên trái (kèm điều hướng `← SV trước / SV kế tiếp →`), bài làm bên phải: chấm câu tự luận với các mốc điểm nhanh (`0đ / 25% / 50% / 75% / 100%`, `NEW-022`), hỗ trợ điều chỉnh điểm câu trắc nghiệm kèm lý do (`OVERRIDE_MCQ_SCORE`) và chấm lại trắc nghiệm tự động; khối tổng kết điểm đặt gọn dưới cuối bài tránh tràn viền; KPI *Đã hoàn thành chấm* tính cả `GRADED` và `FINAL`; nút *Quay lại danh sách*.
- **Chốt điểm bài thi**: nếu bài thi đang `RUNNING` nhưng toàn bộ thí sinh đã nộp bài (`IN_PROGRESS = 0`), bấm *Chốt điểm bài thi* sẽ tự động kết thúc ca thi và khoá bảng điểm sang `FINALIZED` ngay tại chỗ; hiển thị rõ trạng thái *Đã chốt điểm* hoặc *Đã hoàn thành* (khi đã bật công bố kết quả).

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
- `AttendanceJoin`: xác nhận Môn – Lớp – Ca/Phòng → `DeviceGate` → nhập MSSV + Họ và tên (khớp chuẩn hoá B1; `checkInTicket` giữ nguyên khi `F5` trong ~3 phút) → lấy GPS → quét khuôn mặt (`FaceCaptureDialog` có nút chụp lại) → kết quả: thành công có giờ + animation tick; **ngoài phạm vi**: cảnh báo cam khoảng cách + nút *Thử lại*; **không GPS / sai số lớn / lỗi mặt**: màn chờ giảng viên xác nhận + hướng dẫn theo thiết bị + nút *Thử lại*.
- `ExamJoin/Lobby`: xác nhận ca/phòng + nhập MSSV + Họ tên + GPS + khuôn mặt → sảnh chờ ("Đang chờ giảng viên bắt đầu"); nếu `HOLD` (vị trí hoặc khuôn mặt chưa đạt): hỗ trợ nút **Cập nhật lại khuôn mặt / vị trí** ngay tại Lobby hoặc chờ GV *Cho phép vào*.
- `ExamTake`: thanh đồng hồ cố định (`useServerClock`), thanh điều hướng câu (đã làm/chưa làm), nội dung câu (hỗ trợ đề hỗn hợp cả Trắc nghiệm + Tự luận), outbox lưu nháp đáp án cục bộ, nút Trước/Sau/Nộp (xác nhận, thông báo thành công tức thì). Modal cảnh báo vi phạm. Yêu cầu fullscreen khi trình duyệt hỗ trợ (iPhone Safari miễn fullscreen).
- `ExamDone`: MCQ đơn thuần hiện điểm (CountUp); đề có câu tự luận (ESSAY hoặc hỗn hợp): "Đã nộp bài — điểm sẽ được thông báo sau khi giảng viên chấm". Hiện mã tra cứu `[AGENT-ADDED]`.

## 6. `useExamGuard` (tóm tắt)
Đăng ký listener khi vào `ExamTake`, gỡ khi nộp; gom sự kiện → hàng đợi → `POST /events` (gửi ngay với WARN/CRITICAL, batch 5 s với INFO); phát `onViolation` để hiện modal cục bộ ngay (không chờ server); chặn `copy/cut/paste/contextmenu/selectstart` trên vùng đề; dùng `pagehide` (thay `unload`) và navigation entry để ghi nhận `PAGE_RELOAD` ở mức `INFO` (`counted=0`, không trừ lượt vi phạm); `beforeunload` cảnh báo khi còn đáp án chưa đồng bộ. Chi tiết sự kiện: `05`.

## 7. Animation (hiệu năng trước, đẹp sau)
- Chỉ animate `transform` + `opacity`; 150–300 ms; easing `cubic-bezier(.2,.8,.2,1)`.
- Chuyển trang: `<Transition mode="out-in">` fade + trượt 8 px. Danh sách live: `<TransitionGroup>` (enter: trượt xuống + highlight; leave: fade; move: FLIP).
- Số liệu: `CountUp`. Badge vi phạm: pulse. Skeleton shimmer khi loading.
- Đồng hồ thi: vòng tròn SVG đếm ngược, chuyển đỏ khi còn < 5 phút; thẻ giám sát rung nhẹ khi có vi phạm; dialog scale + fade 200 ms.
- Tắt khi `prefers-reduced-motion: reduce`. Trên trang SV (điện thoại yếu) dùng bộ animation rút gọn.
- Không animate từng dòng khi cập nhật > 50 dòng cùng lúc (batch, bỏ hiệu ứng).

## 8. Quản lý token & trạng thái
- JWT GV / Admin / Manager: lưu ở **`localStorage`** (kèm đọc fallback `sessionStorage`) để giữ phiên đăng nhập chung ổn định giữa các tab — axios interceptor tự gắn header `Authorization: Bearer`; khi gặp `401` trên route nội bộ mới xoá token và chuyển về `/login` (không redirect trên các route công khai `/a/`, `/e/`, `/join`, `/j/`, `/result`, `/diag`).
- SV: `attemptToken`, `deviceId` (UUID), bản nháp đáp án (`qae:draft:{attemptId}`) lưu ở `localStorage` (§9.5); đồng hồ đếm ngược dùng `useServerClock` (§9.2).

---

## 9. Đợt R — Frontend (`COMPLETED` — cập nhật 2026-11-25)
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
| `RotatingQrCard.vue` | 1 URL HTTPS sạch duy nhất tự tương thích mọi thiết bị quét + vòng đếm ngược; poll `GET …/qr` tại `validUntil`; phát `@present` mở `/attendance/:id/present` | R2.5 |
| `FaceCaptureDialog.vue` | khung xem trước camera + chụp nhiều frame + nút chụp lại ngay khi ảnh lỗi + thông báo thân thiện khi mất kết nối tunnel (502/504/530) | R11.8 |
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
| `NEW_DEVICE` (D20) | "Bạn đang dùng thiết bị hoặc địa chỉ mới. Hãy quét lại khuôn mặt để tiếp tục; giảng viên sẽ được thông báo." |
| Đổi thiết bị khi đang được miễn quét (`FACE_EXEMPT`) | "Bạn đang được miễn quét mặt nên cần giảng viên xác nhận khi đổi thiết bị." + (thi) nút **Yêu cầu giáo viên mở khoá thiết bị** / (điểm danh) màn chờ GV |
| `DEVICE_MISMATCH` (thi) | "Lượt thi này đang gắn với thiết bị khác." + nút **Yêu cầu giáo viên mở khoá thiết bị** |
| `DEVICE_NOT_ALLOWED` | "Buổi này yêu cầu dùng điện thoại." |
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

### 9.6 WebSocket & đồng bộ ngầm phía client (R7.5, A31)
- URL **tương đối** `/ws`; scheme suy từ `location.protocol` (https → wss). Không hard-code host/port.
- STOMP heartbeat ≤ 25 s mỗi chiều (`TaskScheduler` ở server); reconnect backoff **có jitter** 1→10 s; **resync REST sau mỗi lần nối lại** (`monitor`, `records`, `attempts/me`).
- Giữ SockJS fallback kết hợp **silent polling định kỳ 3 s** ở phòng giám sát và trang làm bài SV (kèm heartbeat 5 s) để trạng thái luôn cập nhật mượt ngay cả khi WebSocket qua Cloudflare Quick Tunnel bị gián đoạn tạm thời.

### 9.7 Màn hình Giảng viên thay đổi
- **Hộp thoại *Mở điểm danh* / *Xuất bản*** thêm: **Tên ca/phòng** (≤ 80 ký tự) · **QR xoay** (`0` = tắt; mặc định 30 s; chỉ điểm danh) · **Cho phép nhập mã 6 số** (mặc định bật; lưu ý "mã không xoay") · **Máy tính/laptop** (`PENDING`/`RELAXED`/`BLOCK`) · **Sai số GPS tối đa** (mặc định 40 m hoặc gợi ý = 2× bán kính, sửa tay được 5–500) · (thi) **Quét lại mặt giữa giờ** 0–5.
- **Panel "Vào phòng" / chế độ chiếu**: `RoomBadge` lớn + **địa chỉ HTTPS công khai / LAN** + **1 mã QR sạch duy nhất** (tự tương thích mọi thiết bị quét, không gắn query string cưỡng bức) + **mã 6 số** lớn + nút **Sao chép địa chỉ** + nút **Chế độ trình chiếu** (`/attendance/:id/present`); `RotatingQrCard` có vòng đếm ngược. **Banner cảnh báo** khi `warnings` có `QR_BASE_URL_LOCALHOST`.
- **Thống kê GPS** (sau buổi): histogram `accuracy_m` và `distance_m`, vạch dọc tại `r`, `2r` và `A`; dòng gợi ý bán kính (chỉ gợi ý).
- **Thiết bị & mặt trong bảng live**: huy hiệu `Thiết bị mới`, `Thiết bị trùng`, `Thiếu quét mặt`, `Mặt không khớp`, `Tạm ngưng dịch vụ mặt (UNAVAILABLE)`, `Hơi xa`; cột `Thiết bị` (`phone/tablet/desktop`); ô `PENDING` do mặt/GPS tô vàng + nhãn lý do + chọn nhiều dòng xử lý hàng loạt (`batch-resolve`) hoặc duyệt nhanh toàn bộ (`approve-all`). Banner `ROSTER_CHANGED` ("SV này đã bị xoá khỏi danh sách lớp"). Banner `face-service` không chạy.
- **Màn "Khuôn mặt & Thiết bị" (`/face`)** — **không avatar, không xem trước ảnh ở bất kỳ đâu**: các tab *Hàng đợi cần xử lý* (`FACE_MISSING`/`FACE_FAILED` + điểm số + đặt trạng thái thủ công có lý do) · *Hồ sơ khuôn mặt* (Chưa đăng ký / Đã đăng ký / Đang được miễn + Reset mẫu khuôn mặt) · *Miễn quét* (`TODAY` trong ngày hoặc `SEMESTER` cả học kỳ + Bỏ miễn) · *Lịch sử rà soát* (`review-history`). Cập nhật qua `/topic/teacher/{id}/face`.
- **Theo dõi thiết bị mới (D20)**: không khoá cứng thiết bị gián đoạn giữa các buổi (vì origin Quick Tunnel thay đổi); tự động ghi nhận `student_device`, gắn cờ `NEW_DEVICE` và cảnh báo thông tin cho GV. Riêng SV đang được miễn quét mặt (`FACE_EXEMPT`) đổi thiết bị giữa giờ thi hoặc khác thiết bị cùng buổi vẫn cần GV bấm **Mở khoá thiết bị** (`unlock-device`, ghi `audit_log`).

### 9.8 Responsive & thiết bị (R3.5)
| Breakpoint | Layout |
|---|---|
| `< 640px` | 1 cột; thanh điều hướng câu dạng lưới thu gọn/ngăn kéo; nút ≥ 44 px |
| `640–1023px` | 1 cột rộng, form căn giữa |
| `≥ 1024px` | 2 cột: nội dung câu hỏi + bảng điều hướng câu |
- `viewport`: bỏ `maximum-scale`/`user-scalable=no`; thêm `viewport-fit=cover`; dùng `100dvh`, `env(safe-area-inset-*)`.
- Kiểm 360×640, 390×844, 768×1024, 1366×768, 1920×1080. iPhone: không hiện nút "Vào chế độ thi" (không có Fullscreen API); Wake Lock nếu có.
- Animation: giữ §7; không animate nặng trên `FaceCaptureDialog` (máy yếu).
