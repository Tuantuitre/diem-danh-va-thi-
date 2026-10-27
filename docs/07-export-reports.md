# 07 — Xuất báo cáo (Excel · PDF · Word)

Endpoint trả `Content-Disposition: attachment; filename*=UTF-8''…`. Tên file: `DiemDanh_{mon}_{lop}_Buoi{n}_{yyyyMMdd}.xlsx` (bỏ dấu, thay khoảng trắng bằng `_`). Xuất cho phép khi trạng thái `REVIEW` (đóng dấu "TẠM TÍNH") hoặc `FINALIZED`.

## 1. Thư viện
| Định dạng | Thư viện | Ghi chú |
|---|---|---|
| Excel `.xlsx` | Apache POI (XSSF; `SXSSF` nếu > 5 000 dòng) | tô màu ô, freeze header, auto-width, số điểm dạng `0.00` |
| Word `.docx` | Apache POI (XWPF) | bảng + tiêu đề, khổ A4 dọc/ngang tuỳ số cột |
| PDF | OpenPDF (LGPL) | **nhúng font Unicode** (`NotoSans-Regular.ttf` + Bold trong `resources/fonts/`) để hiển thị tiếng Việt |

Thiết kế mỗi bộ xuất qua interface chung: `Exporter<T> { byte[] export(T data, Format f) }`, mỗi báo cáo = 1 DTO + 3 renderer; dùng chung hàm map DTO→bảng để 3 định dạng cho nội dung giống hệt nhau.

## 2. Báo cáo
### R1 — Điểm danh 1 buổi
Đầu trang: Khoa · Lớp · Môn · Học kỳ · Buổi số · Ngày · Giảng viên. Bảng: STT · MSSV · Họ tên · Trạng thái (Có mặt/Muộn/Nghỉ có phép/Nghỉ không phép) · Giờ quét · Ghi chú. Cuối: tổng Có mặt / Muộn / Nghỉ CP / Nghỉ KP; chữ ký GV.

### R2 — Tổng hợp chuyên cần lớp học phần
Ma trận SV × buổi (ký hiệu `P`, `L`, `E`, `A`), cột: Số muộn · Nghỉ CP · Nghỉ KP · **Điểm trừ** · **Điểm chuyên cần** · Cảnh báo (Xanh/Vàng/Đỏ) · **Cấm thi (Có/Không)**. Ô/hàng tô **vàng** / **đỏ** theo luật `02`. Chú thích công thức ở cuối.

### R3 — Kết quả bài thi
Thông tin bài thi; bảng: STT · MSSV · Họ tên · Giờ nộp · Lý do nộp · Điểm TN · Điểm TL · **Tổng điểm** · Số vi phạm · Ghi chú. Trang/sheet 2: **nhật ký vi phạm** (SV · thời điểm · loại · mô tả). Chỉ xuất bản **FINALIZED** là "chính thức"; trước đó đóng dấu "NHÁP".

### R4 — Bài làm chi tiết 1 SV (tuỳ chọn)
Câu hỏi, đáp án SV, đúng/sai (MCQ), điểm + nhận xét (TL). Dùng khi phúc khảo.

### R5 — Danh sách SV Cấm thi & Đủ điều kiện thi
- **Đầu trang**: Tên trường / Khoa · Lớp học phần · Tên môn học · Học kỳ · Giảng viên giảng dạy · Ngày xuất báo cáo.
- **Bảng dữ liệu**: STT · Mã SV · Họ và tên · Số buổi vắng KP · Số buổi vắng CP · Số buổi muộn · Điểm chuyên cần · Trạng thái (ĐỦ ĐIỀU KIỆN / CẤM THI) · Ghi chú (Ngoại lệ nếu có).
- **Định dạng**: Hàng/ô cấm thi được highlight màu đỏ nhạt (hoặc text bold đỏ); đủ điều kiện màu xanh.
- **Cuối trang**: Tổng số SV, Tổng đủ điều kiện thi, Tổng cấm thi, Tỷ lệ cấm thi (%), Chữ ký xác nhận của Giảng viên và Trưởng Khoa.

### R6 — Thống kê & Phân bố điểm thi lớp
- **Đầu trang**: Tên trường / Khoa · Lớp học phần · Môn học · Tên bài thi · Ngày thi · Giảng viên.
- **Bảng chi tiết**: STT · Mã SV · Họ và tên · Điểm trắc nghiệm · Điểm tự luận · Tổng điểm (thang 10).
- **Khối thống kê tổng hợp**:
  - Tổng số bài thi đã nộp
  - Điểm trung bình lớp
  - Điểm cao nhất / Điểm thấp nhất
  - Bảng phân bố tần số & tỷ lệ % theo khoảng điểm: Kém (< 4.0), Trung bình (4.0 – 5.4), Khá (5.5 – 6.9), Giỏi (7.0 – 8.4), Xuất sắc (8.5 – 10.0).
- **Cuối trang**: Chữ ký Giảng viên phụ trách.

## 3. Kiểm thử xuất file
- Ký tự tiếng Việt có dấu hiển thị đúng trong cả 3 định dạng.
- 300 dòng xuất < 3 s; mở được bằng Excel/LibreOffice/Word/Acrobat.
- Màu vàng/đỏ khớp bảng tổng hợp trên UI.

## 4. Đợt R — thay đổi xuất file (`PLANNED`)
> Nguồn: `AGENT_PROMPT_PHU_LUC_R.md` R11.6 + `docs/02` §7.2, §7.6, §7.9. Quy tắc riêng tư: **file xuất chỉ chứa nhãn trạng thái — không ảnh, không vector, không điểm số khuôn mặt** (`docs/05` §7.5); điểm số chỉ GV chủ lớp thấy trên UI.

### 4.1 Nhãn hiển thị (UI, Excel, PDF, Word dùng **cùng** bảng nhãn)
| Giá trị trong DB | Nhãn xuất | Ghi chú |
|---|---|---|
| `face_status = FACE_MISSING` (bản ghi `PENDING`) | **Thiếu quét khuôn mặt** | giữ nguyên nhãn này **cho tới khi GV xử lý** (R11.6) |
| `face_status = FACE_FAILED` (bản ghi `PENDING`) | **Khuôn mặt không khớp** | không kèm điểm số trong file |
| `face_status = FACE_EXEMPT` | **Miễn quét** | `status` vẫn là `PRESENT/LATE…` theo luật; ghi ở cột Khuôn mặt |
| `face_status = ENROLLED` | Đã đăng ký khuôn mặt | chỉ ở bản ghi buổi đầu |
| `PENDING` + `OUT_OF_RANGE_NEAR` | **Chờ xác nhận vị trí (hơi xa)** | |
| `PENDING` + `NO_GPS` / `LOW_ACCURACY` | **Chờ xác nhận vị trí** | |
| `UNEXCUSED` + `OUT_OF_RANGE` | Nghỉ không phép *(ngoài phạm vi)* | |
| cờ `NEW_DEVICE` | Thiết bị mới *(chưa duyệt / đã duyệt)* — khi `cross-session-enforce=false` (D7) luôn tự ghi nhận nên chỉ in "Thiết bị mới" | cột Cờ |
| cờ `DEVICE_DUP`, `DEVICE_CONFLICT`, `NOT_IN_ROSTER` | Trùng thiết bị · Xung đột thiết bị · Không còn trong danh sách | cột Cờ |
- Khi GV đã đặt trạng thái thủ công cho ô `PENDING`: cột **Trạng thái** hiển thị trạng thái GV chọn; cột **Ghi chú** ghi lý do (từ `audit_log`/`note`), vẫn giữ nhãn gốc ở cột Khuôn mặt/Cờ để truy vết.

### 4.2 R1 — điểm danh 1 buổi
Thêm cột **Khuôn mặt** (nhãn §4.1) và **Cờ** (chuỗi nhãn tiếng Việt, không in mã thô). Hàng `PENDING` (do mặt hoặc GPS) tô **vàng nhạt**; hàng `UNEXCUSED` do ngoài phạm vi tô cam nhạt. Buổi `REVIEW` vẫn xuất được, đóng dấu **TẠM TÍNH**; ô `PENDING` còn lại hiện đúng nhãn §4.1 (không để trống).

### 4.3 R2 — tổng hợp chuyên cần
Không đổi cấu trúc: chỉ tính buổi `FINALIZED` (không còn `PENDING`). Chú thích cuối bảng thêm một dòng: "Buổi chỉ được tính sau khi giảng viên xử lý mọi ô *Thiếu quét khuôn mặt* / *Khuôn mặt không khớp* / *Chờ xác nhận vị trí*."

### 4.4 R3/R4 — kết quả thi & bài làm SV
R3 thêm cột **Khuôn mặt** (kèm số lần quét lại giữa giờ thất bại nếu `face_recheck_count > 0`) và cột **Cờ** (thiết bị mới / mở khoá thiết bị). Sheet/trang 2 *nhật ký vi phạm* thêm loại `NETWORK` (INFO, không tính vi phạm) để GV phân biệt mất mạng với gian lận. R4 không đổi (không có dữ liệu khuôn mặt).

### 4.5 Kiểm thử xuất file (bổ sung)
- T15: SV từ chối camera → file ghi **Thiếu quét khuôn mặt**, vẫn xuất được khi `REVIEW`, nhưng **không** chốt được buổi.
- 3 định dạng: tiếng Việt có dấu đúng ở các nhãn mới; nhãn giống hệt giữa Excel/PDF/Word; màu `PENDING` khớp UI.
- `NoFaceLeakTest`: file xuất **không** chứa ảnh, vector, hay `face_score`.

## Đợt R — lưu ý bổ sung cho xuất báo cáo
- **Không còn SV vãng lai** (D22): bỏ ghi chú "Sinh viên vãng lai" ở bảng điểm danh buổi và dấu "(*)" cạnh họ tên ở bảng tổng hợp (R1.8); `AttendanceExportTest` cập nhật theo.
- **Lịch sử thiết bị & khuôn mặt (B7) KHÔNG đưa vào file xuất** (Excel/PDF/Word): chỉ xem ở màn Rà soát của GV. File xuất chỉ giữ nhãn trạng thái đã có (vd "Thiếu quét khuôn mặt" khi chưa xử lý).
