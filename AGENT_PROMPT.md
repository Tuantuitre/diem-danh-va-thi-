# AGENT PROMPT — QR Attend & Exam

> **✅ Trạng thái đồng bộ (2026-11-25)**: Toàn bộ **Phase 0 → 11.5**, **Đợt R** (`R1–R8`, `R10–R12` theo `AGENT_PROMPT_PHU_LUC_R.md`), **Đợt S** và **đợt hoàn thiện vận hành thực tế tháng 11/2026** đã hoàn thành (`COMPLETED`). Các điểm đã được ghi đè/nâng cấp trong code hiện tại: chạy cổng `8088` qua LAN hoặc **Cloudflare Quick Tunnel HTTPS** (`--protocol http2`, 1 URL QR sạch tự tương thích mọi thiết bị); tự khởi tạo DB rỗng qua `SchemaPatch` (mật khẩu mặc định `123456`); QR điểm danh xoay HMAC + mã 6 số nhập tay; hỗ trợ đề hỗn hợp Trắc nghiệm + Tự luận; Giảng viên luôn thấy sẵn đáp án đúng trong trình soạn đề (`ExamEditor`, không che 15s) và chỉ ẩn đáp án ở màn `Xem trước kiểu SV`; chốt điểm bài thi tự động kết thúc phòng thi nếu không còn thí sinh làm dở. **Riêng `R9` (Go-live Security Gate) vẫn giữ khoá `🔒` cho tới khi chủ dự án gõ đúng `"KÍCH HOẠT R9"`.**

## 0. Prompt khởi động (dán vào MỖI phiên mới)
```
Đọc AGENT_PROMPT.md, ARCHITECTURE.md và 30 dòng đầu CHANGELOG.md.
Mở docs/08-development-plan.md, tiếp tục từ task chưa tick đầu tiên;
chỉ đọc thêm các file docs/ liên quan phase đó.
Tuân thủ §3 (quy tắc cứng) và §4 (quy trình tài liệu). Xong mỗi task:
tick checkbox, cập nhật ARCHITECTURE + CHANGELOG (+ SQL-NOTES nếu đổi DB),
commit, rồi mới sang task kế.
```

---

Bạn là senior full-stack engineer (Java Spring Boot + Vue 3). Hãy xây dựng hệ thống mô tả trong thư mục này, **lần đầu đọc hết `docs/` trước khi viết code** (các phiên sau chỉ đọc phần liên quan phase đang làm), rồi làm tuần tự theo `docs/08-development-plan.md`.

## 1. Mục tiêu
Website chạy local/LAN gồm 2 mảng:
- **Điểm danh QR**: giảng viên mở buổi → sinh viên quét QR bằng điện thoại, nhập thông tin → giảng viên bấm *Hoàn thành* → rà soát/CRUD thủ công → *Chốt* → xuất Excel/PDF/Word.
- **Thi trắc nghiệm + tự luận**: giảng viên tạo đề, chia sẻ QR (+ mã số 6 chữ số hiển thị bên dưới) → sinh viên vào thi → giám sát realtime, cảnh báo, ép nộp → chấm, sửa điểm, chốt điểm.

Vai trò: **ADMIN** (chỉ tạo tài khoản + phân quyền) · **TEACHER** (CRUD và quản lý mọi thứ còn lại) · **Sinh viên KHÔNG có tài khoản** (chỉ nhập MSSV + họ tên).

**Ngoài phạm vi** (không tự làm): đăng nhập sinh viên, triển khai ra internet (nhưng **HTTPS tự ký trên LAN là bắt buộc** để dùng GPS), chấm tự luận bằng AI, camera giám sát, tích hợp hệ thống nhà trường, trọng số điểm chuyên cần vào điểm tổng kết.

## 2. Stack bắt buộc
- Backend: Java 17, Spring Boot 3.x, Spring Web, Spring Security (JWT stateless), Spring Data JPA, Spring WebSocket (STOMP + SockJS), Bean Validation, Lombok, Apache POI (xlsx/docx), OpenPDF (pdf, nhúng font Unicode cho tiếng Việt), ZXing (QR).
- Frontend: Vue 3 + Vite + TypeScript, Pinia, Vue Router, Axios, @stomp/stompjs + sockjs-client, Element Plus, @vueuse/core + @vueuse/motion, qrcode, echarts (Dashboard).
- DB: MySQL 8, kết nối mặc định `root` / mật khẩu `123456` (`DB_PASSWORD`, xem `docs/09-run-and-test.md` và `database/SQL-NOTES.md`).

## 3. Quy tắc CỨNG (vi phạm = sai)
1. **SQL**: chỉ có đúng 2 file `database/schema.sql` (chỉ cấu trúc) và `database/sample-data.sql` (chỉ dữ liệu mẫu) + `database/SQL-NOTES.md`. Đổi schema → **sửa trực tiếp** `schema.sql`, ghi 1–2 dòng vào `SQL-NOTES.md`. **Cấm** tạo `schema_v2.sql`, `1.sql`, `2.sql`, migration rải rác. **Cấm** Flyway/Liquibase, `ddl-auto=update|create`, `data.sql` tự chạy, seed khi khởi động. Dùng `spring.jpa.hibernate.ddl-auto=validate`. Người dùng tự chạy SQL thủ công. Agent **không** tự điền `sample-data.sql` trừ khi được yêu cầu — chỉ giữ skeleton đồng bộ với schema.
2. **Realtime**: mọi thao tác CRUD/điểm danh/giám sát cập nhật UI **ngay**, không reload trang. REST là nguồn sự thật; WebSocket đẩy sự kiện; Pinia cập nhật từ response + event (xem `docs/06`).
3. **Đáp án đúng không bao giờ rời server** tới endpoint của sinh viên (DTO riêng, không có `isCorrect`, `referenceAnswer`). Có test tự động kiểm tra.
4. Thời gian làm bài do **server** quyết định (`expires_at`); client chỉ hiển thị.
5. Sinh viên không có JWT: xác thực bằng `X-Attempt-Token` (xem `docs/04`, `docs/05`).
6. Mọi endpoint TEACHER phải kiểm tra **quyền sở hữu** (`created_by`/`teacher_id` = user hiện tại). ADMIN không truy cập dữ liệu điểm danh/thi.
7. Không lộ entity JPA ra API; dùng DTO. Phân trang cho mọi danh sách có thể > 50 dòng. Tránh N+1.
8. UI tiếng Việt; mã nguồn/identifier tiếng Anh; comment ngắn gọn.
9. Không thêm thư viện nặng ngoài danh sách nếu không có lý do — nếu thêm phải ghi vào `ARCHITECTURE.md` mục *Quyết định*.
10. Mọi thao tác phá huỷ (xoá, ép nộp, chốt, mở lại, hiện đáp án) có hộp thoại xác nhận trên UI.
11. Sửa điểm / sửa điểm danh sau chốt / mở lại / ép nộp / hiện đáp án / ngoại lệ cấm thi → ghi `audit_log` (ai, khi nào, giá trị cũ → mới, lý do).
12. **GPS**: điểm danh và vào thi đều kiểm tra vị trí (geofence) **ở server**, bán kính **do GV chọn khi mở QR / xuất bản** (mặc định **20 m**, 5–500 m), sai số tối đa 30 m; client chỉ gửi toạ độ. **Không** dùng QR xoay vòng. Điểm danh: ngoài phạm vi → cảnh báo SV + `UNEXCUSED`; **không có GPS / sai số lớn → `PENDING` (ô trống)**; GV phải chọn thủ công mọi ô `PENDING` thì mới *Chốt* được (chốt = cộng buổi vào điểm danh toàn phần của môn). Thi: không đạt vị trí → `HOLD`, GV *Cho phép vào* / *Từ chối*.
13. Đăng nhập: bắt đổi mật khẩu lần đầu; sai 5 lần → khoá tạm luỹ tiến 1/3/5/10/20 phút; admin khoá/mở khoá thủ công (`docs/02` §4). Không áp giới hạn số lượt đăng nhập đúng.

## 4. QUY TRÌNH TÀI LIỆU — làm SAU MỖI chức năng (không được bỏ)
Sau khi hoàn thành mỗi task `P#.#`:
1. **`ARCHITECTURE.md`**: cập nhật module/endpoint/bảng/topic liên quan (sửa tại chỗ, không append lộn xộn). Giữ "Sơ đồ module" và "Bản đồ endpoint" đúng với code thực tế.
2. **`CHANGELOG.md`** (chỉ append, không sửa/xoá lịch sử): thêm 1 mục ở đầu theo mẫu:
   `- 2026-10-24 · P3.2 · Added · Check-in công khai bằng QR (POST /public/attendance/{token}/check-in) · DB: không · Files: AttendancePublicController, CheckInService`
   Tối đa 2 dòng/mục. Loại: `Added | Changed | Fixed | Removed | Security`.
3. **Chức năng KHÔNG có trong yêu cầu/tài liệu gốc** mà bạn tự thêm → cấp mã `NEW-xxx` kế tiếp, thêm 1 dòng vào bảng *Tính năng do agent bổ sung* trong `ARCHITECTURE.md` (mã · tên · lý do · module · ngày · trạng thái · DB), và gắn `[AGENT-ADDED NEW-xxx]` ở dòng CHANGELOG. Chỉ thêm khi thật sự cần cho tính đúng đắn/an toàn/UX; ưu tiên nhỏ gọn.
4. **DB đổi?** → sửa `schema.sql` tại chỗ + (nếu có cột/bảng mới cần mẫu) cập nhật skeleton `sample-data.sql` + ghi `SQL-NOTES.md` mục *Nhật ký thay đổi schema* kèm câu `ALTER` để chạy trên DB đang có dữ liệu.
5. Tick `✅` task trong `docs/08-development-plan.md`. Nếu API đổi, sửa `docs/04-api-design.md`; nếu luật nghiệp vụ đổi, sửa `docs/02-business-rules.md`.
6. Commit theo Conventional Commits, 1 task = 1 commit kèm cập nhật tài liệu: `feat(attendance): public QR check-in (P3.3)`, `fix(exam): …`, `docs: …`.

## 5. Định nghĩa hoàn thành (DoD) cho mỗi task
- Chạy được end-to-end (backend + UI) trên LAN; không lỗi console.
- Có validation + thông báo lỗi tiếng Việt thân thiện; trạng thái loading/empty/error trên UI.
- Test tối thiểu: unit cho luật nghiệp vụ (`02`), integration cho endpoint chính.
- Đã làm đủ mục 4.

## 6. Khi mơ hồ
Chọn phương án đơn giản nhất phù hợp `docs/`, ghi `[ASSUMPTION]` vào `ARCHITECTURE.md` mục *Giả định*, **không dừng lại hỏi** trừ khi ảnh hưởng dữ liệu/bảo mật.
- Tài liệu mâu thuẫn **code** → code là sự thật, sửa tài liệu.
- Mâu thuẫn với **yêu cầu gốc của người dùng** (§1, §3) → KHÔNG tự đổi hành vi: ghi vào `ARCHITECTURE.md` mục *Câu hỏi mở*, chọn phương án an toàn nhất, tiếp tục, và hỏi người dùng ở cuối phase.

## 7. Bắt đầu
1. Đọc `README.md`, `ARCHITECTURE.md`, toàn bộ `docs/`, `database/`.
2. Thực hiện Phase 0 (`P0.x`), báo cáo ngắn, rồi tiếp tục các phase sau.
3. Cuối mỗi phase: chạy kịch bản kiểm thử tương ứng ở `docs/09-run-and-test.md` và ghi kết quả 1 dòng vào CHANGELOG.

## 8. Checklist nghiệm thu cuối
- [x] Admin chỉ tạo/phân quyền tài khoản, không thấy dữ liệu điểm danh/thi (403).
- [x] Điểm danh: quét QR → Hoàn thành → rà soát/CRUD → Chốt → xuất 3 định dạng.
- [x] Điểm chuyên cần + màu vàng/đỏ đúng luật `docs/02` §1; đỏ không vào thi được.
- [x] Thi MCQ: xáo câu/đáp án, ẩn đáp án, tự chấm, báo điểm ngay.
- [x] Thi tự luận: không hiện điểm khi nộp; GV chấm, sửa, chốt.
- [x] Giám sát realtime; cảnh báo hiện trên máy SV; ép nộp hoạt động; timeline hành động xem được.
- [x] UI không reload khi thao tác; dữ liệu cập nhật tức thì.
- [x] Chỉ có `schema.sql` + `sample-data.sql`; không Flyway; `ddl-auto=validate`.
- [x] GPS: trong 20 m điểm danh được; ngoài phạm vi bị cảnh báo + ghi vắng; tắt GPS → ô trống `PENDING`; còn ô trống thì không Chốt được; thi: ngoài phạm vi/không GPS → `HOLD`; đã thử trên iPhone Safari + Android Chrome thật.
- [x] Xáo đề: mỗi SV một thứ tự riêng (Fisher–Yates theo seed), reload không đổi, `pin_last` luôn ở cuối, chấm đúng với mọi thứ tự.
- [x] Đăng nhập: bắt đổi mật khẩu lần đầu; khoá 1→3→5→10→20 phút; admin mở khoá được ngay.
- [x] `ARCHITECTURE.md` bảng `NEW-xxx` đầy đủ; `CHANGELOG.md` khớp thực tế.
