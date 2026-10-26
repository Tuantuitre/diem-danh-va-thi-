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
