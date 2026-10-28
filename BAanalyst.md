# BAanalyst.md — Phân tích Nghiệp vụ & Cải tiến Trải nghiệm Giảng viên (Góc nhìn BA + Giảng viên Thực chiến)

> **Vai trò thực hiện**: Business Analyst (BA) + System Analyst + Giảng viên trực tiếp đứng lớp sử dụng hệ thống Điểm danh QR & Thi trực tuyến (`qr-attend-exam`).
> **Phương pháp luận**: Áp dụng quy trình 7 bước của skill `ba-intake`, kết hợp `codebase-first`, `lean-flow`, `resilient-web-app`, `FE-impeccable` (Operate Mode), `security-review` và `verification-loop`.

---

## Bước 1 — Bóc tách bối cảnh & Mục tiêu thực tế tại giảng đường

### 1.1. Mục tiêu thật
Sau khi hoàn thành toàn bộ kiến trúc Đợt R (`AGENT_PROMPT_PHU_LUC_R.md` + 4 điểm tinh chỉnh thiết bị/vãng lai/lịch sử rà soát B7/R12), hệ thống đã vững chắc về mặt bảo mật, đồng thời (concurrency) và chống gian lận. Tuy nhiên, dưới góc nhìn của **một giảng viên trực tiếp đứng lớp với 60–150 sinh viên** trong giảng đường (dùng máy chiếu và chạy qua Cloudflare Quick Tunnel), giảng viên cần các **công cụ thao tác nhanh (1-click workflows)** tại các thời điểm áp lực cao:
1. **5 phút đầu giờ điểm danh**: Sinh viên ngồi cuối giảng đường cần nhìn rõ mã QR xoay vòng + mã phòng 6 số + địa chỉ web trên máy chiếu; giảng viên cần xử lý nhanh hàng chục sinh viên bị rơi vào trạng thái `PENDING` (do GPS trong nhà nhiễu hoặc hỏng camera) để kịp bấm **Chốt điểm danh**.
2. **5 phút đầu giờ thi & trong phòng giám sát (`ExamRoom`)**: Nhiều sinh viên dùng laptop hoặc GPS sai số cao bị giữ ở trạng thái `HOLD`; giảng viên cần nút **Duyệt tất cả thí sinh đang chờ (`HOLD`) vào phòng thi** chỉ bằng 1 cú bấm thay vì bấm từng người, đồng thời có các **mẫu thông báo nhanh (Quick Broadcast Templates)** để nhắc nhở cả phòng.
3. **Khi chấm bài thi tự luận & rà soát điểm (`ExamGrading`)**: Giảng viên chấm 60–100 bài tự luận cần các nút **Chấm nhanh theo mốc điểm (`0%`, `25%`, `50%`, `75%`, `100%`)** và nút **Lưu & Chuyển sang thí sinh kế tiếp** để giảm 70% thao tác chuột.

### 1.2. Yêu cầu tường minh & Yêu cầu ngầm
- **R-BA1 (`NEW-019` — Duyệt hàng loạt bản ghi `PENDING` trong buổi điểm danh)**:
  - Thêm API `POST /api/v1/attendance/sessions/{id}/records/batch-resolve` và nút bấm **"Duyệt nhanh SV chờ xử lý ({{ pendingCount }})"** trên màn `AttendanceSessionView.vue`.
  - Cho phép giảng viên chọn chuyển toàn bộ (hoặc các dòng đã chọn) từ `PENDING` sang `PRESENT` / `LATE` / `UNEXCUSED` kèm lý do bắt buộc (ghi `audit_log` và phát sự kiện WebSocket realtime).
- **R-BA2 (`NEW-020` — Chế độ Máy chiếu Toàn màn hình / Projector Mode cho QR & Mã phòng)**:
  - Trên `RotatingQrCard.vue` / `AttendanceSessionView.vue` / `ExamRoom.vue`, thêm nút **"Chiếu toàn màn hình (Máy chiếu)"**.
  - Hiển thị giao diện độ tương phản cao (chuẩn `FE-impeccable` Operate Mode, nền Tinted Slate `#0f172a`), chữ cực lớn: URL `/join`, Mã phòng 6 số (`72px` monospace), tên Ca/Phòng (`RoomBadge`), mã QR lớn (`400px`) và bộ đếm số sinh viên đã vào theo thời gian thực.
- **R-BA3 (`NEW-021` — Duyệt hàng loạt thí sinh `HOLD` vào thi & Mẫu thông báo nhanh phòng thi)**:
  - Thêm API `POST /api/v1/exams/{id}/monitor/hold/approve-all` và nút **"Cho phép tất cả ({{ holdStudents.length }}) vào thi"** trên `ExamRoom.vue`.
  - Thêm các nút **Mẫu thông báo nhanh (Quick Chips)** trong hộp thoại gửi thông báo toàn phòng thi (nhắc còn 5 phút, nhắc giữ kết nối mạng, nhắc không chuyển tab).
- **R-BA4 (`NEW-022` — Thanh công cụ Chấm nhanh Tự luận & Điều hướng Thí sinh kế tiếp)**:
  - Trên `ExamGrading.vue`, thêm các nút mốc điểm nhanh (`0đ`, `25%`, `50%`, `75%`, `Tối đa`) cạnh ô nhập điểm từng câu tự luận, nút **"Lưu & Chấm câu/SV tiếp"**, và cặp nút **`← SV trước` / `SV kế tiếp →`** trên thanh tiêu đề thí sinh.

---

## Bước 2 — Phân tích vấn đề thực tế của Giảng viên (Pain Points)

| Tình huống tại lớp | Triệu chứng trên UI hiện tại | Hậu quả thực tế | Giải pháp BA đề xuất |
|---|---|---|---|
| **Điểm danh trong phòng kín / tầng trệt** | 20–30 SV bị GPS báo `r < d ≤ 2r` (`OUT_OF_RANGE_NEAR`) hoặc thiếu camera (`FACE_MISSING`) → rơi vào `PENDING`. | Luật §3.12 chặn nút *Chốt* khi còn `PENDING`. GV phải bấm sửa từng dòng × 25 lần = mất 5–7 phút giờ giảng. | **Nút "Xử lý hàng loạt SV chờ duyệt (`PENDING`)"** (`NEW-019`) có ghi `audit_log`. |
| **Chiếu QR & Mã phòng ở giảng đường 100 chỗ** | Khung QR nằm chung với bảng danh sách nên kích thước vừa phải; URL Quick Tunnel dài khó đọc từ cuối lớp. | SV ngồi bàn cuối không quét được QR và không đọc rõ mã 6 số / URL trên máy chiếu. | **Nút "Chế độ Máy chiếu (Projector Mode)"** (`NEW-020`) phóng to toàn màn hình. |
| **Đầu ca thi trên phòng máy / laptop** | Chính sách `desktop_policy=PENDING` đưa cả lớp 40 máy PC vào danh sách `HOLD`. | GV phải bấm *Cho phép vào* 40 lần liên tiếp trước khi bấm *Bắt đầu làm bài*. | **Nút "Cho phép tất cả đang chờ (`HOLD`) vào thi"** (`NEW-021`). |
| **Chấm 80 bài thi Tự luận cuối kỳ** | GV phải gõ số điểm vào ô input, bấm Lưu, rồi nhìn sang cột trái tìm dòng SV tiếp theo. | Mỏi mắt, tốn nhiều thao tác lặp lại. | **Mốc điểm nhanh (`0%..100%`) + Điều hướng `SV trước / SV tiếp`** (`NEW-022`). |

---

## Bước 3 — Giả định an toàn (`[ASSUMPTION]`)

1. **Không thay đổi cấu trúc bảng DB**: Cả 4 cải tiến (`NEW-019` → `NEW-022`) kế thừa hoàn toàn các bảng hiện có (`attendance_record`, `exam_attempt`, `audit_log`, `exam_message`), đảm bảo `spring.jpa.hibernate.ddl-auto=validate` hoạt động tuyệt đối an toàn (`lean-flow`).
2. **Bảo toàn quy tắc kiểm toán (§3.11) & phân quyền (§3.6)**: Mọi thao tác duyệt hàng loạt (`batch-resolve` ở điểm danh, `approve-all` ở phòng thi) đều bắt buộc kiểm tra giảng viên sở hữu lớp học phần, kiểm tra lớp chưa `COMPLETED`, và ghi `audit_log` đầy đủ.

---

## Bước 4 — Thiết kế Hệ thống (API & UI Flow)

```mermaid
flowchart LR
  subgraph Attendance["Buổi Điểm Danh (AttendanceSessionView)"]
    P1["Nút: Chế độ Máy chiếu (NEW-020)"] --> M1["Overlay Toàn màn hình: QR 400px + Mã 6 số 72px + URL"]
    P2["Nút: Duyệt hàng loạt PENDING (NEW-019)"] --> API1["POST /api/v1/attendance/sessions/{id}/records/batch-resolve"]
    API1 --> WS1["AuditLog + WS RECORD_UPDATED + COUNTERS"]
  end

  subgraph ExamMonitor["Phòng Giám Sát Thi (ExamRoom)"]
    E1["Nút: Cho phép tất cả HOLD vào thi (NEW-021)"] --> API2["POST /api/v1/exams/{id}/monitor/hold/approve-all"]
    API2 --> WS2["AuditLog + WS ENTRY_APPROVED cho từng SV"]
    E2["Chips: Mẫu thông báo nhanh"] --> MSG["Broadcast cảnh báo/nhắc giờ 1 chạm"]
  end

  subgraph Grading["Chấm Điểm Bài Thi (ExamGrading)"]
    G1["Chips điểm nhanh: 0% · 25% · 50% · 75% · 100% (NEW-022)"] --> G2["Lưu & Chuyển nhanh ← SV trước | SV tiếp →"]
  end
```

---

## Bước 5 — Danh sách Task & Gán Skill phụ trách

| Mã Task | Nội dung thực thi | Skill áp dụng |
|---|---|---|
| **BA-T1 (`NEW-019`)** | Backend API `POST /api/v1/attendance/sessions/{id}/records/batch-resolve` + UI Hộp thoại duyệt nhanh tất cả bản ghi `PENDING` trong `AttendanceSessionView.vue`. | `codebase-first`, `resilient-web-app`, `security-review` |
| **BA-T2 (`NEW-020`)** | Chế độ Máy chiếu (`Projector Mode`) trong `RotatingQrCard.vue` (dùng cho cả Điểm danh và Phòng thi) với thiết kế tương phản cao theo chuẩn `FE-impeccable`. | `FE-impeccable`, `lean-flow` |
| **BA-T3 (`NEW-021`)** | Backend API `POST /api/v1/exams/{id}/monitor/hold/approve-all` + Nút duyệt nhanh toàn bộ thí sinh `HOLD` + Mẫu thông báo nhanh trong `ExamRoom.vue`. | `resilient-web-app`, `security-review`, `FE-impeccable` |
| **BA-T4 (`NEW-022`)** | Thanh công cụ chấm nhanh câu hỏi Tự luận (`0%`, `25%`, `50%`, `75%`, `100%`) và điều hướng `← SV trước / SV kế tiếp →` trong `ExamGrading.vue`. | `FE-impeccable`, `lean-flow` |
| **BA-T5** | Cập nhật bảng `NEW-019`..`NEW-022` vào `ARCHITECTURE.md` & `CHANGELOG.md`, chạy `npm run build` và `mvn test` qua `verification-loop`. | `verification-loop` |

---

## Bước 6 — Tiêu chí Nghiệm thu (Acceptance Criteria — AC)

- **AC1**: Giảng viên có thể bấm **"Xử lý nhanh SV chờ duyệt"** trên màn buổi điểm danh để chuyển toàn bộ bản ghi `PENDING` sang `PRESENT` / `LATE` / `UNEXCUSED` kèm lý do; `pendingCount` về `0` ngay lập tức và cho phép bấm **Chốt điểm danh**.
- **AC2**: Giảng viên có thể bấm **"Chiếu toàn màn hình (Máy chiếu)"** trên thẻ QR để mở màn hình trình chiếu lớn (QR + Mã phòng 6 số + URL `/join` + Tên phòng).
- **AC3**: Giảng viên có thể bấm **"Cho phép tất cả vào thi"** trong `ExamRoom.vue` khi có nhiều thí sinh `HOLD`, và chọn nhanh các mẫu câu thông báo trong hộp thoại gửi tin nhắn.
- **AC4**: Trên màn `ExamGrading.vue`, giảng viên có các nút mốc điểm nhanh (`0%`, `25%`, `50%`, `75%`, `100%`) cho câu tự luận và nút chuyển nhanh giữa các thí sinh (`← SV trước` / `SV tiếp →`).
- **AC5**: Toàn bộ build Frontend (`vue-tsc -b && vite build`) và Backend (`mvn test-compile` + unit tests) đạt 100% `SUCCESS`.

---

## Bước 7 — Truy vết Nghiệm thu (Traceability Matrix)

| Mã yêu cầu | Tính năng giảng viên | File Backend & Frontend đã triển khai | Trạng thái |
|---|---|---|---|
| **NEW-019** (`BA-T1`) | Duyệt hàng loạt bản ghi `PENDING` 1-Click kèm lý do & Audit Log | `AttendanceSessionController.java`, `AttendanceSessionService.java`, `UpdateSessionLocationRequest.java`, `attendance.ts`, `AttendanceSessionView.vue` | ✅ ĐÃ ĐẠT (`AC1`) |
| **NEW-020** (`BA-T2`) | Chế độ Máy chiếu toàn màn hình (`Full-screen Projector Mode`) | `RotatingQrCard.vue`, `AttendanceSessionView.vue`, `ExamRoom.vue` | ✅ ĐÃ ĐẠT (`AC2`) |
| **NEW-021** (`BA-T3`) | Duyệt tất cả thí sinh `HOLD` 1-Click & Mẫu câu cảnh báo nhanh phòng thi | `TeacherExamAttemptController.java`, `ExamAttemptService.java`, `attempt.ts`, `ExamRoom.vue` | ✅ ĐÃ ĐẠT (`AC3`) |
| **NEW-022** (`BA-T4`) | Mốc điểm nhanh Tự luận (`0đ/25%/50%/75%/100%`) & Điều hướng `← SV trước / SV kế tiếp →` | `ExamGrading.vue` | ✅ ĐÃ ĐẠT (`AC4`) |
| **Build & Test** (`BA-T5`) | Kiểm chứng biên dịch TypeScript + Vite SPA + Maven JUnit 5 | `PhaseRAndNoFaceLeakTest.java`, `NameNormalizerTest.java`, `AttendanceExportTest.java` | ✅ ĐÃ ĐẠT (`AC5`) |
