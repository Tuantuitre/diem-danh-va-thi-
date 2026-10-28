# 01 — Yêu cầu

## 1. Vai trò & quyền
| Vai trò | Xác thực | Được làm | Không được |
|---|---|---|---|
| ADMIN | JWT | Tạo/sửa/khoá tài khoản, đặt lại mật khẩu, phân quyền (ADMIN/TEACHER/MANAGER), gán khoa cho GV/Manager, theo dõi lịch sử hành vi (Activity Log) | Xem/sửa điểm danh, đề thi, điểm |
| TEACHER | JWT | Xem khoa (chi tiết môn); CRUD môn/lớp dạy/SV/lớp học phần, điểm danh, đề thi, giám sát, ép nộp, chấm, chốt, xuất file (R1-R6), xem lịch sử & báo cáo thống kê | Xem dữ liệu của GV khác, quản lý tài khoản |
| MANAGER | JWT | Xem thống kê, báo cáo, danh sách lớp dạy, sinh viên, điểm danh, cấm thi, điểm thi thuộc Khoa mình được gán. Xem biểu đồ tròn/cột, drill-down chi tiết, xuất file báo cáo khoa | Sửa/xóa bất kỳ dữ liệu nào (chỉ đọc), xem dữ liệu của Khoa khác, quản lý tài khoản |
| STUDENT | **Không có tài khoản** — nhập MSSV + họ tên; token tạm (`X-Attempt-Token`) | Điểm danh, làm bài, nhận cảnh báo, xem điểm trắc nghiệm ngay sau nộp, tra cứu kết quả nếu GV công bố | Mọi API khác |

## 2. Yêu cầu chức năng

### 2.1 Tài khoản & Nhật ký hoạt động (ADMIN)
- FR-01 Đăng nhập/đăng xuất; đổi mật khẩu; **bắt đổi mật khẩu lần đầu** (và sau khi admin reset).
- FR-02 CRUD tài khoản (ADMIN, TEACHER, MANAGER), gán vai trò, **gán khoa cho GV và Manager**, **khoá/mở khoá thủ công**, đặt lại mật khẩu (danh sách cập nhật live; hiển thị trạng thái khoá tạm; admin tuyệt đối không tự khoá chính mình).
- FR-03 **Khoá đăng nhập luỹ tiến**: sai 5 lần → khoá 1 phút; mỗi chu kỳ 5 lần sai kế tiếp khoá 3 → 5 → 10 → 20 phút (giữ 20); đăng nhập đúng thì reset. Admin mở khoá được ngay. Không giới hạn lượt đăng nhập đúng.
- FR-04 **Theo dõi hành vi hệ thống (Activity Log)**: Admin xem lịch sử đăng nhập mọi tài khoản, hành vi của admin (tạo/sửa/khoá/reset user), hành vi của giảng viên (điểm danh, tạo đề, chấm thi, xuất file). Hỗ trợ bộ lọc tài khoản, hành vi, đối tượng, thời gian, tab phân loại.

### 2.2 Danh mục (TEACHER)
- FR-10 Quản lý danh mục:
  - **Khoa**: Chỉ xem chi tiết các môn học thuộc khoa (không cho phép thêm/sửa/xoá khoa từ giao diện GV).
  - **Môn học**: Thêm mới môn học (mã, tên, số tín chỉ, khoa); xem danh sách lớp học phần và lớp dạy thuộc môn học; xem drawer chi tiết môn học kèm danh sách sinh viên.
  - **Lớp dạy** (đổi tên từ "Lớp sinh hoạt"): Xem danh sách lớp; drawer danh sách SV cho phép **sửa trực tiếp** thông tin sinh viên trước nút xóa; nhập danh sách SV từ Excel (MSSV, họ tên) `[AGENT-ADDED]`.
  - **Sinh viên**: Đầy đủ thêm, sửa, xóa sinh viên; hiển thị cột thông tin lớp mà sinh viên trực tiếp thuộc về.
- FR-11 CRUD Lớp học phần (`course_section`): chọn môn + lớp + học kỳ; cấu hình tổng số buổi, % nghỉ tối đa, điểm gốc chuyên cần; responsive chuẩn không che khuất cột điểm gốc.

### 2.3 Điểm danh
- FR-20 Tạo buổi điểm danh theo lớp học phần (số buổi, tiêu đề, giờ muộn).
- FR-21 *Mở điểm danh* → sinh QR (+ mã 6 số hiển thị bên dưới). **[Đợt R]** QR **xoay vòng** (FR-93) và mã 6 số **dùng để nhập tay** (FR-92). Chế độ chiếu màn hình (QR lớn toàn màn hình).
- FR-22 SV quét QR bằng camera điện thoại (hoặc nhập mã phòng) → trang nhập MSSV + họ tên, cho phép truy cập vị trí → gửi. Hệ thống tự gán **PRESENT** hoặc **LATE** theo giờ. **[Đợt R]** Họ tên + MSSV bắt buộc khớp danh sách (FR-90), quét khuôn mặt (FR-100).
- FR-23 Danh sách điểm danh GV thấy **cập nhật tức thì** (hiệu ứng dòng mới), đếm có mặt/muộn/chưa quét.
- FR-24 GV bấm *Hoàn thành* → đóng QR → chuyển sang **Rà soát**: SV trong roster chưa quét tự thành `UNEXCUSED`; GV **CRUD thủ công** (thêm, sửa trạng thái PRESENT/LATE/EXCUSED/UNEXCUSED, ghi chú, xoá) và đối chiếu lại thông tin.
- FR-25 GV bấm *Chốt* → khoá sửa (mở khoá cần lý do, ghi audit).
- FR-26 Xuất Excel / PDF / Word cho 1 buổi và **bảng tổng hợp** theo lớp học phần (điểm chuyên cần, số buổi nghỉ, màu vàng/đỏ).
- FR-27 Tổng hợp chuyên cần theo SV: điểm trừ, điểm chuyên cần, màu cảnh báo, trạng thái cấm thi (luật ở `02`).
- FR-28 **GPS geofence điểm danh** (bán kính **GV tự chọn khi mở QR**, mặc định **20 m**, trong khoảng 5–500 m): GV đặt vị trí lớp học (lấy từ thiết bị hoặc nhập toạ độ; lưu mặc định theo lớp học phần). Trong phạm vi → ghi nhận bình thường; **ngoài phạm vi → cảnh báo trên máy SV, tự ghi `UNEXCUSED` (cờ `OUT_OF_RANGE`)**; **không bật GPS / sai số lớn → ô trạng thái để trống (`PENDING`)**. GV thấy cảnh báo realtime.
- FR-29 **Chốt buổi**: GV phải **chọn thủ công trạng thái cho mọi ô trống** (`PENDING`) rồi mới *Chốt* được; chốt = cộng buổi đó vào **điểm danh toàn phần của môn** (bảng tổng hợp, điểm chuyên cần, vàng/đỏ, cấm thi).

### 2.4 Đề thi & thi
- FR-30 CRUD bài thi (thuộc lớp học phần): loại **MCQ** hoặc **ESSAY**, thời lượng, giờ mở/đóng, tuỳ chọn bảo mật.
- FR-31 CRUD câu hỏi + đáp án. Sau khi lưu/xuất bản: **tự xáo câu & đáp án (mỗi SV một thứ tự ngẫu nhiên riêng — Fisher–Yates theo seed, `02` §2.3)**, **ẩn đáp án đúng** trên giao diện GV (nút *Hiện đáp án* có ghi log).
- FR-32 *Xuất bản* → sinh QR + mã 6 số; phòng chờ (lobby) hiển thị SV vào live.
- FR-33 GV *Bắt đầu* → SV nhận đề; đồng hồ đếm ngược theo server; tự lưu đáp án.
- FR-34 SV nộp bài / hết giờ tự nộp / GV ép nộp. **MCQ: tự chấm và hiện điểm cho SV ngay.** **ESSAY: SV chỉ thấy "Đã nộp", không có điểm.**
- FR-35 Tra cứu kết quả bằng MSSV + mã tra cứu khi GV công bố `[AGENT-ADDED]`.
- FR-36 Hết thi → GV vào màn **Chấm điểm**: chấm từng câu tự luận (điểm + nhận xét), **sửa điểm** cả trắc nghiệm nếu cần, **Chốt điểm** (khoá, có audit).
- FR-37 Xuất kết quả Excel/PDF/Word (điểm, vi phạm, thời gian nộp).
- FR-38 `[AGENT-ADDED]` Xem trước đề dưới góc nhìn SV; nhập hàng loạt câu hỏi từ Excel.
- FR-39 **GPS khi vào thi** (cùng cơ chế, bán kính 20 m): không đạt (ngoài phạm vi / không bật GPS) → SV chờ ở trạng thái `HOLD`, không nhận đề; GV chọn *Cho phép vào* hoặc *Từ chối*. Chỉ kiểm tra lúc vào thi.

### 2.5 Giám sát & bảo mật khi thi
- FR-40 Phát hiện: chuyển tab, mất focus, thoát toàn màn hình, tải lại trang, copy/paste/chuột phải, phím tắt DevTools/PrintScreen, mở nhiều tab, mất kết nối, đổi thiết bị.
- FR-41 Mỗi sự kiện **báo realtime lên màn hình GV** (bảng giám sát + feed) và **hiện cảnh báo trên máy SV** (modal, đếm vi phạm n/N).
- FR-42 GV: gửi cảnh báo tuỳ ý, **ép nộp** 1 SV hoặc tất cả, gia hạn thời gian `[AGENT-ADDED]`, cho vào lại `[AGENT-ADDED]`.
- FR-43 Quá `max_violations` → đánh dấu đỏ; tuỳ chọn tự ép nộp.
- FR-44 Lưu toàn bộ sự kiện để xem lại trong lịch sử.
- FR-45 **Theo dõi hành động khi làm bài** (xem câu, đổi đáp án, nhàn rỗi > 60 s) thành timeline từng SV để GV xem realtime và xem lại.

### 2.6 Lịch sử
- FR-50 Lịch sử thi theo GV, chia **Khoa → Lớp → Môn → Bài thi → từng SV** (điểm, vi phạm, thời gian); lọc/tìm kiếm; tương tự cho lịch sử điểm danh.
- FR-51 `[AGENT-ADDED]` Dashboard: số buổi điểm danh, tỷ lệ có mặt, phân bố điểm, cảnh báo chuyên cần.

### 2.7 Realtime & UX
- FR-60 SPA: mọi CRUD hiển thị ngay (cập nhật store từ response + event), không reload trang.
- FR-61 Animation mượt (chuyển trang, thêm/xoá dòng, đếm số) — tôn trọng `prefers-reduced-motion`.
- FR-62 Trang SV tối ưu điện thoại (mobile-first).

### 2.8 Thống kê & Báo cáo Giảng viên (TEACHER)
- FR-70 Thống kê chi tiết danh sách sinh viên bị cấm thi, đủ điều kiện thi theo lớp học phần; thống kê phân bố điểm số, điểm trung bình của một lớp.
- FR-71 Xuất báo cáo R5 (cấm thi / đủ điều kiện) và R6 (kết quả điểm & phân bố điểm lớp) theo 3 định dạng: Excel (.xlsx), PDF (.pdf), Word (.docx).

### 2.9 Quản lý Khoa (MANAGER)
- FR-80 Dashboard quản lý khoa với 4 thẻ thống kê tổng quan (GV, Lớp dạy, SV, Lớp học phần) thuộc khoa được phân công.
- FR-81 Biểu đồ trực quan ECharts:
  - Biểu đồ tròn: Tỷ lệ chuyên cần (có mặt, muộn, nghỉ có phép, nghỉ không phép), Tỷ lệ cấm thi / đủ điều kiện.
  - Biểu đồ cột: Phân bố phổ điểm thi (khoảng điểm), So sánh tỷ lệ điểm danh giữa các lớp trong khoa.
  - Drill-down: Click xem chi tiết danh sách sinh viên ứng với từng tiêu chí/phân khúc.
- FR-82 Xem chi tiết thông tin các lớp dạy, sinh viên, danh sách điểm danh, cấm thi và điểm thi của khoa. Xuất file báo cáo khoa (Excel/PDF/Word). Tài khoản có tính chất CHỈ ĐỌC (read-only), không chỉnh sửa hay xóa dữ liệu.

## 2.10 Đợt R — Review · Vào phòng · Đồng thời · Go-live qua Cloud Tunnel · Khuôn mặt (`PLANNED`)
> Nguồn: `AGENT_PROMPT_PHU_LUC_R.md` (quyết định D1–D6 của chủ dự án ghi đè một phần §5 "ngoài phạm vi" và `AGENT_PROMPT.md` §3.12). Luật chi tiết: `docs/02` §7.
- FR-90 **Định danh bắt buộc (B1)**: điểm danh và vào thi đều nhập **MSSV + họ tên khớp danh sách** (chuẩn hoá Unicode, bỏ dấu, không phân biệt hoa/thường). Sai → một thông báo chung, không tạo bản ghi, không lộ MSSV có tồn tại.
- FR-91 **Sức chứa (B2)**: ≤ 1 bản ghi/buổi, ≤ 1 lượt/đề, tổng ≤ sĩ số; gửi lặp là idempotent. **Không có SV vãng lai ở bất kỳ luồng nào** (FR-103).
- FR-92 **Mã phòng 6 số** duy nhất toàn hệ thống để nhập tay; trang `/join` và link ngắn `/j/{code}`; SV xác nhận **Môn – Lớp – Ca/Phòng** trước khi nhập MSSV (B4); GV đặt `room_label` và công tắc `allow_manual_code`; hỗ trợ nhiều ca cùng lúc.
- FR-93 **QR điểm danh xoay vòng** (mặc định 30 s, GV cấu hình, `0` = tắt); **thi dùng link/QR cố định**.
- FR-94 **Giới hạn tần suất thật** theo IP và theo mã, khoá luỹ tiến 1/3/5/10 phút (429 + `Retry-After`).
- FR-95 **Vùng đệm GPS**: `d ≤ r` đạt · `r < d ≤ 2r` chờ GV · `d > 2r` vắng không phép; sai số tối đa mặc định = 2×bán kính; GV xem thống kê `accuracy_m`/`distance_m` sau buổi.
- FR-96 **Thích nghi thiết bị** (laptop/Android/iPhone): màn chặn khi không HTTPS / trình duyệt nhúng (Zalo, Facebook…) / thiếu quyền vị trí-camera, hướng dẫn tiếng Việt theo hệ điều hành; chính sách GPS cho laptop (`desktop_policy`); giao diện responsive.
- FR-97 **Thiết bị xuyên buổi (B3)**: ghi nhận thiết bị đầu tiên của MSSV; thiết bị khác → `NEW_DEVICE` **chỉ là thông báo** "Thiết bị đã thay đổi so với lần đầu" cho GV đang xem + ghi lịch sử (B7), **không chặn, không bắt GV duyệt** (không có màn/endpoint duyệt thiết bị); SV đang miễn quét đổi thiết bị thì cần GV mở khoá; một thiết bị nhiều MSSV → `DEVICE_DUP` (cờ cộng dồn).
- FR-98 **Vào lại bài thi không bị chặn (B5)**; SV bị khoá thiết bị có thể **yêu cầu GV mở khoá** `[AGENT-ADDED NEW-018]`.
- FR-99 **Lưu nháp & khôi phục**: đáp án ghi `localStorage` + gửi lại có thứ tự (`clientSeq`); nộp kèm toàn bộ đáp án nếu không đồng bộ được; đóng/mở lại tab không mất bài.
- FR-100 **Xác minh khuôn mặt (B6) — biện pháp răn đe**: đăng ký tự động lần đầu, quét mỗi lần điểm danh/vào thi, tuỳ chọn quét lại giữa giờ thi; trạng thái *Thiếu quét khuôn mặt* / *Khuôn mặt không khớp* / *Miễn quét*; GV xem danh sách, đặt trạng thái thủ công, **Reset ảnh**, **Miễn quét**; **không ai xem được ảnh**.
- FR-101 **Chạy qua Cloudflare Quick Tunnel**: script `run-tunnel.*`, QR/mã trỏ đúng URL công khai (không bao giờ localhost), trang `/diag`, `/public/health`.
- FR-102 **Go-live gate (R9, khoá)**: các hạng mục bảo mật bắt buộc xong trước khi dùng với SV thật; chỉ mở khi chủ dự án gõ đúng "KÍCH HOẠT R9".
- FR-103 **Không có SV vãng lai** (điểm danh, thi, báo cáo, xuất, UI, DB): bỏ `exam.allow_unlisted` và `is_guest` ở cả hai bảng, kèm mọi DTO/xuất/báo cáo (R1.8, D22).
- FR-104 **Lượt `HOLD` còn lại khi đề kết thúc → `NOT_ADMITTED`** ("Chưa được vào thi"), không tự `DENIED`; GV có nút *Từ chối chính thức* (R5.7, D21).
- FR-105 **Thông báo đổi thiết bị**: SV điểm danh bằng thiết bị khác lần đầu → GV đang xem nhận "Thiết bị đã thay đổi so với lần đầu" (không chặn SV) (R12.4).
- FR-106 **Lịch sử rà soát (B7)**: lịch sử thông tin máy và quét mặt (Khớp / Không khớp / Thiếu quét / Miễn quét) cho **điểm danh và thi**, xem **chỉ** ở màn Rà soát: điểm danh — trước *Chốt* và "Rà soát học phần", tăng dần theo buổi tới đủ `total_sessions` hoặc lớp hoàn thành; thi — màn giám sát/chấm của từng đề; lớp hoàn thành → chỉ đọc, không ẩn; không xuất, không ảnh (R12, D23).

## 3. Yêu cầu phi chức năng
- NFR-01 Chạy local LAN, 1 lệnh khởi động; hỗ trợ ≥ 150 SV đồng thời trên 1 máy GV phổ thông.
- NFR-02 Độ trễ event realtime < 1 s trong LAN; tự kết nối lại + đồng bộ bù (resync) khi rớt mạng.
- NFR-03 Autosave đáp án không mất khi reload/rớt mạng (retry + outbox `localStorage`, `clientSeq`; **[Đợt R]** thay `sessionStorage`).
- NFR-04 Bảo mật: BCrypt, JWT, kiểm tra quyền sở hữu, rate-limit endpoint công khai, escape mọi nội dung SV nhập (không `v-html`).
- NFR-05 Múi giờ `Asia/Ho_Chi_Minh`; DB lưu `DATETIME(3)` theo giờ server.
- NFR-06 Khả năng truy vết: `audit_log` cho sửa sau chốt.
- NFR-07 Mã nguồn có test cho luật nghiệp vụ (chuyên cần, chấm điểm, xáo câu, trạng thái).
- NFR-08 Geolocation cần secure context → server chạy HTTPS tự ký trên LAN; bắt buộc thử thật trên iOS Safari + Android Chrome (task P0.5). **[Đợt R]** Qua Quick Tunnel dùng HTTPS thật (NFR-12).
- NFR-09 **Đồng thời (Đợt R)**: 200 SV điểm danh cùng lúc p95 < 1 s; **0 deadlock, 0 lỗi 500** trong T1–T5; quá tải trả 503 có `Retry-After`, client tự thử lại.
- NFR-10 **Mất mạng ≠ gian lận**: gián đoạn < 45 s không thành vi phạm; đáp án đã điền không mất (T8).
- NFR-11 **Riêng tư khuôn mặt**: ảnh/vector mã hoá, không endpoint nào trả ra, không lưu video, không ghi vào log/file xuất (T18).
- NFR-12 **Triển khai internet**: một origin, TLS ở Cloudflare, không mở port router, bind `127.0.0.1`; hoãn cấu hình bảo mật tới R9 nên **chưa dùng với SV thật** trước R9.
- NFR-13 **Khuôn mặt**: p95 < 500 ms/lần xác minh; `face-service` tắt không làm kẹt lớp (vẫn nhận, ghi *Thiếu quét khuôn mặt*).

## 4. Use case chính (tóm tắt luồng)
**UC-A Điểm danh**: GV tạo buổi → *Mở* → chiếu QR → SV quét/nhập → GV thấy live → *Hoàn thành* → rà soát/CRUD → *Chốt* → xuất file.
**UC-E Thi**: GV tạo đề → thêm câu (đáp án ẩn) → *Xuất bản* → QR/lobby → *Bắt đầu* → SV làm (bị giám sát) → nộp (MCQ có điểm ngay) → *Kết thúc* → chấm/sửa → *Chốt điểm* → xuất/lưu lịch sử.

## 5. Ngoài phạm vi (không tự làm)
Đăng nhập sinh viên · chấm tự luận bằng AI · tích hợp hệ thống nhà trường · trọng số điểm chuyên cần vào điểm tổng kết.

> **[Đợt R — chủ dự án ghi đè 2026-10-27]**: *triển khai ra internet* nay **được phép** (Cloudflare Quick Tunnel, D1/D6); *camera giám sát* vẫn **ngoài phạm vi** — chỉ cho phép **xác minh khuôn mặt** lúc điểm danh/vào thi như biện pháp răn đe, **không** giám sát video liên tục, **không** lưu video, không ai xem được ảnh (D5).
