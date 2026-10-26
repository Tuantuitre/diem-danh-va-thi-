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
