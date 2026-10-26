# ARCHITECTURE (tài liệu sống)

> Agent cập nhật file này **tại chỗ** sau mỗi chức năng. Trạng thái hiện tại: `COMPLETED` (Hoàn thành nghiệm thu toàn diện). Cập nhật gần nhất: 2026-10-25.

## 1. Tổng quan
```
 Điện thoại SV ──quét QR──► https://<LAN-IP>:8088/a/{token} | /e/{token}
        │                                   │
        ▼                                   ▼
 ┌──────────────┐  REST /api/v1   ┌──────────────────────────────┐   JPA   ┌─────────┐
 │ Vue 3 SPA    │◄───────────────►│ Spring Boot 3.3.5 (Java 21)  │◄───────►│ MySQL 8 │
 │ (Pinia, EP)  │  STOMP /ws      │ security · domain · realtime │         └─────────┘
 └──────────────┘◄───────────────►│ export · audit · grading     │
   GV / Admin / SV                └──────────────────────────────┘
```
- 1 jar Spring Boot phục vụ cả API và SPA build (`static/`), cổng `8088` (cấu hình qua `${PORT:8088}`), bind `0.0.0.0`. Dev: Vite `5173` proxy `/api`, `/ws` đến `8088`.
- Xác thực: **JWT** cho ADMIN/TEACHER; **Attempt/Check-in token** (opaque, SHA-256 hash lưu DB) cho sinh viên.
- Realtime: STOMP over SockJS (`/ws`); REST là nguồn sự thật, event chỉ để đẩy UI.
- Scheduler (`@Scheduled`): tự nộp bài quá `expires_at`, đánh dấu SV offline (mất heartbeat > 20 s).

### 1.1 Luồng chính
```mermaid
sequenceDiagram
  participant GV as Giảng viên
  participant BE as Server
  participant SV as Sinh viên (điện thoại)
  GV->>BE: Tạo buổi → Mở điểm danh
  BE-->>GV: QR + mã số hiển thị + vị trí của buổi (geofence, GV tự đặt trong "Vào phòng")
  SV->>BE: Quét QR → /a/{token} → nhập MSSV + tên + cho phép GPS → check-in
  BE-->>SV: Trong phạm vi: PRESENT/LATE · Ngoài phạm vi: cảnh báo + ghi vắng
  BE-->>GV: WS RECORD_CREATED (dòng mới trượt vào)
  GV->>BE: Hoàn thành → REVIEW (CRUD tay) → Chốt → xuất file
```
```mermaid
sequenceDiagram
  participant SV as Sinh viên
  participant BE as Server
  participant GV as Giảng viên
  SV->>BE: join (kiểm tra roster + cấm thi) → attemptToken
  GV->>BE: Bắt đầu
  BE-->>SV: WS EXAM_STARTED (đề đã xáo, expiresAt)
  SV->>BE: autosave đáp án · heartbeat 5 s · events (ACTION/violation)
  BE-->>GV: WS ATTEMPT_UPDATED / VIOLATION
  BE-->>SV: WS WARNING (modal n/N)
  GV->>BE: Cảnh báo / Ép nộp
  BE-->>SV: WS FORCE_SUBMIT → nộp, MCQ: điểm / ESSAY: "đã nộp"
```

## 2. Cấu trúc thư mục dự kiến
```
backend/src/main/java/com/qrattend/
├─ config/        # Security, WebSocket, Cors, Jackson, AppProperties, SpaWebMvcConfig
├─ common/        # ApiError, exceptions, PageResponse, TimeUtil, TokenUtil, HashUtil
├─ security/      # JwtService, JwtFilter, CurrentUser
├─ user/          # users, auth, admin user mgmt
├─ activity/      # activity_log (hành vi hệ thống, lịch sử đăng nhập) [P10]
├─ catalog/       # faculty, classGroup, subject, student, courseSection
├─ attendance/    # session, record, scoring (AttendanceScoreService), public check-in, geo
├─ exam/          # exam, question, option, publish/start/end, Excel question import
├─ attempt/       # join, start, answer, submit, shuffle, autograde, grading, monitoring
├─ dashboard/     # KPIs, attendance trends, score distribution, risk students
├─ report/        # thống kê cấm thi, điểm số, xuất R5, R6 [P10]
├─ manager/       # API khoa dành cho vai trò MANAGER, biểu đồ & thống kê khoa [P10]
├─ history/       # hierarchical tree & flat history search for teacher
├─ realtime/      # StompPublisher, event DTOs, handshake/channel interceptors
├─ export/        # Excel/Pdf/Word exporters (R1, R2, R3, R4, R5, R6)
└─ audit/         # audit_log
frontend/src/{api,stores,composables,router,layouts,views,components,styles}
database/  docs/  tools/
```
Mỗi package theo mẫu: `controller · service · repository · entity · dto · mapper`.

## 3. Sơ đồ module
| Module | Trách nhiệm | Phụ thuộc |
|---|---|---|
| user | tài khoản, vai trò (ADMIN/TEACHER/MANAGER), login JWT, lockout, đổi MK | security |
| activity | nhật ký hoạt động hệ thống, lịch sử đăng nhập mọi tài khoản | user |
| catalog | khoa, lớp dạy, môn, SV (roster), lớp học phần, import SV Excel | user |
| attendance | buổi điểm danh, QR, check-in, rà soát, chốt, điểm chuyên cần/cấm thi | catalog, realtime, export |
| exam | đề, câu hỏi, đáp án (ẩn), publish, QR, vòng đời, import đề Excel, preview | catalog |
| attempt | SV vào thi, xáo câu, lưu bài, nộp, chấm trắc nghiệm, chấm tự luận, công bố điểm | exam, attendance (ban check), realtime |
| monitor | nhận sự kiện vi phạm, cảnh báo, ép nộp, gia hạn, đặt lại lượt thi | attempt, realtime |
| dashboard | thống kê KPI, biểu đồ ECharts xu hướng & phổ điểm, cảnh báo chuyên cần | attendance, exam |
| report | thống kê cấm thi, điểm thi, trung bình lớp, xuất file R5, R6 | attendance, attempt, export |
| manager | API & dashboard quản lý khoa, phân tích biểu đồ tròn/cột, danh sách khoa | catalog, attendance, attempt, export |
| history | tra cứu phân cấp và bảng phẳng lịch sử thi/điểm danh của GV | attendance, exam |
| export | Excel/PDF/Word (R1-R6) font Arial Unicode | attendance, attempt, report, manager |
| realtime | publish STOMP, auth kênh | all |

## 4. Bản đồ endpoint / topic (rút gọn — chi tiết ở `docs/04-api-design.md`)

| Nhóm | Prefix | Quyền | Trạng thái |
|---|---|---|---|
| Auth | `/api/v1/auth` | public/any | ✅ |
| Admin users | `/api/v1/admin/users` | ADMIN | ✅ |
| Admin Faculties (CRUD khoa) | `/api/v1/admin/faculties` | ADMIN | ✅ |
| Admin Activity Log | `/api/v1/admin/activity-log` | ADMIN | ⏳ P10 |
| Catalog | `/api/v1/{faculties,classes,subjects,students,course-sections}` | TEACHER | ✅ |
| Catalog filter options | `/api/v1/{classes,students}/filter-options` | TEACHER | ✅ |
| Attendance | `/api/v1/attendance` | TEACHER | ✅ |
| Attendance public | `/api/v1/public/attendance` | token | ✅ |
| Export Attendance | `/api/v1/attendance/sessions/{id}/export`, `/course-sections/{id}/export` | TEACHER | ✅ |
| Exams | `/api/v1/exams` | TEACHER | ✅ |
| Exam public/attempt | `/api/v1/public/exams`, `/public/attempts/me` | attempt token | ✅ |
| Exam grading | `/api/v1/exams/{id}/attempts`, `/grading` | TEACHER | ✅ |
| Exam Report Export | `/api/v1/exams/{id}/export`, `/attempts/{aid}/export` | TEACHER | ✅ |
| Dashboard | `/api/v1/dashboard` | TEACHER | ✅ |
| Teacher Reports | `/api/v1/reports` | TEACHER | ⏳ P10 |
| Faculty Manager | `/api/v1/manager` | MANAGER | ⏳ P10 |
| History | `/api/v1/history` | TEACHER | ✅ |
| Public Result Lookup| `/api/v1/public/results` | public (MSSV + Mã biên nhận) | ✅ |
| WebSocket | `/ws` | JWT / attempt token | ✅ |

## 5. Quyết định thiết kế (ADR rút gọn)
| # | Quyết định | Lý do |
|---|---|---|
| D1 | Thêm bảng `course_section` (Lớp học phần = môn × lớp × GV × học kỳ) | Điểm danh/cấm thi/đề thi phụ thuộc đồng thời môn (số tín chỉ), lớp (roster) và GV |
| D2 | SV quét QR bằng camera điện thoại → mở URL SPA; **không** cần quét trong app | Dùng app Camera mặc định; **cần HTTPS** vì Geolocation API chỉ chạy ở secure context (xem D10) |
| D3 | Đáp án đúng chỉ ở bảng `question_option.is_correct`, DTO SV không có | Chống lộ đáp án |
| D4 | Xáo câu/đáp án **mỗi lượt thi** (`attempt_question`), lưu snapshot | Mỗi SV một thứ tự; reload vẫn giữ nguyên |
| D5 | `ddl-auto=validate`, không migration tool | Yêu cầu: 1 file `schema.sql` duy nhất, người dùng chạy tay |
| D6 | Thời gian do server (`expires_at`) | Chống sửa đồng hồ |
| D7 | Soft delete (`deleted_at`) cho `exam`, `attendance_session` | Giữ lịch sử thi/điểm danh |
| D8 | Mã số 6 chữ số dưới QR chỉ **hiển thị**; endpoint nhập mã tắt bằng `app.join-by-code-enabled=false` | Yêu cầu: "để cho có, chủ yếu quét QR" |
| D9 | QR điểm danh **tĩnh** theo buổi; chống điểm danh hộ bằng **GPS geofence** (server tính haversine) + `device_id` + rà soát của GV | Chủ dự án chọn GPS thay QR xoay: ảnh QR có bị chia sẻ cũng không điểm danh được nếu ở xa |
| D10 | Server HTTPS với chứng chỉ tự ký (SAN = IP LAN) hoặc HTTP qua LAN | Geolocation cần secure context; hỗ trợ cấu hình SSL tự ký qua `SERVER_SSL_ENABLED` |

## 6. Tính năng do agent bổ sung (`[AGENT-ADDED]`)
Agent **bắt buộc** thêm dòng vào bảng này khi tự bổ sung chức năng (mã `NEW-xxx` kế tiếp). Trạng thái: `Đã làm (CHANGELOG ngày ...)`.

| Mã | Chức năng | Lý do | Module / bảng | DB | Ngày | Trạng thái |
|---|---|---|---|---|---|---|
| NEW-001 | Ngoại lệ cấm thi (`ban_override`) kèm lý do | GV cho SV thi bù dù đã đỏ | attendance | bảng `ban_override` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-24) |
| NEW-002 | Mã biên nhận + tra cứu kết quả (MSSV + mã biên nhận) | SV không tài khoản vẫn nhận điểm tự luận sau khi GV công bố | attempt | `exam.results_released`, `exam_attempt.lookup_code` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-003 | ~~QR xoay vòng~~ | Chủ dự án từ chối (2026-10-24); thay bằng GPS geofence (FR-28) | — | — | 2026-10-24 | Đã bỏ |
| NEW-004 | `device_id` + cờ `DEVICE_DUP` (1 thiết bị – nhiều MSSV) | Giảm điểm danh hộ | attendance | `attendance_record.flags` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-24) |
| NEW-005 | Gia hạn thời gian cho 1 SV / cả bài | Sự cố mạng/phòng thi | monitor, exam | `exam_attempt.extra_minutes` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-006 | Cho vào lại / đặt lại lượt thi (kèm lý do) | SV đóng trình duyệt, mất token | monitor | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-007 | `audit_log` (sửa sau chốt, hiện đáp án, ngoại lệ, ép nộp) | Truy vết, tránh tranh cãi điểm | audit | bảng `audit_log` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-24) |
| NEW-008 | `BcryptHashTool` | Bạn tự tạo admin đầu tiên bằng SQL tay | tools | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-24) |
| NEW-009 | Import danh sách SV từ Excel | Tránh nhập tay cả lớp | catalog | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-24) |
| NEW-010 | Import hàng loạt câu hỏi từ Excel | Soạn đề nhanh | exam | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-011 | Xem trước đề dưới góc nhìn SV | Kiểm tra đề trước khi xuất bản | exam | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-012 | Dashboard (ECharts): số buổi, tỷ lệ có mặt, phân bố điểm, cảnh báo chuyên cần | Tổng quan cho GV | dashboard | — | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-013 | ~~Bắt đổi mật khẩu lần đầu~~ | Đã thành yêu cầu gốc FR-03 | auth | `users.must_change_password` | 2026-10-24 | Chuyển thành yêu cầu |
| NEW-014 | Đáp án ghim cuối (`question_option.pin_last`) khi xáo | Tránh vỡ câu "Tất cả đáp án trên" | exam | `question_option.pin_last` | 2026-10-24 | Đã làm (CHANGELOG ngày 2026-10-25) |
| NEW-015 | Báo cáo R5 (Cấm thi/Đủ ĐK) & R6 (Phổ điểm) kèm xuất 3 định dạng | GV báo cáo chuyên cần & điểm thi | report, export | — | 2026-10-25 | Đang triển khai P10 |
| NEW-016 | Vai trò & Dashboard Quản lý Khoa (MANAGER) kèm biểu đồ ECharts | Ban chủ nhiệm khoa theo dõi số liệu | manager | role `MANAGER` | 2026-10-25 | Đang triển khai P10 |
| NEW-017 | Hệ thống Activity Log toàn diện cho Admin | Giám sát lịch sử đăng nhập & hành vi hệ thống | activity | bảng `activity_log` | 2026-10-25 | Đang triển khai P10 |

## 7. Giả định (`[ASSUMPTION]`) — đã kiểm chứng
- A1: Số buổi học của môn = `số tín chỉ × 5` (3 tín = 15 buổi), mặc định lấy từ `subject.total_sessions` (nhập tay khi tạo môn), GV sửa được ở `course_section.total_sessions`. Vị trí điểm danh nằm ở `attendance_session.geo_*` (từng buổi), KHÔNG còn ở `course_section`. Học kỳ lưu dạng `{năm}-K1|K2-D1|D2` hoặc `{năm}-HE`.
- A2: Ngưỡng cấm thi mặc định 20% (cấu hình 20–30% theo lớp học phần).
- A3: Điểm chuyên cần = `10 − tổng điểm trừ` (min 0); điểm gốc `attendance_base_score` cấu hình được.
- A4: Số buổi nghỉ để tính màu vàng/đỏ mặc định chỉ tính **nghỉ không phép**; bật `count_excused_in_ban` để tính cả nghỉ có phép.
- A5: Mỗi bài thi là **một loại** (MCQ hoặc ESSAY); chưa hỗ trợ đề trộn.
- A6: Trắc nghiệm mặc định 1 đáp án đúng (`SINGLE`); `MULTIPLE` chấm all-or-nothing.
- A7: Thi đồng loạt: GV bấm Bắt đầu; cho vào muộn tối đa `late_join_minutes` (mặc định 5 phút).
- A8: Chỉ `TAB_HIDDEN`, `FULLSCREEN_EXIT`, `PAGE_RELOAD`, `MULTI_TAB`, `DEVICE_CHANGED` tính vào ngưỡng vi phạm; nhóm "mềm" (blur, copy/paste, chuột phải, phím tắt, DevTools) chỉ ghi + cảnh báo, bật `exam.count_soft_events` để tính.
- A9: Điểm danh: SV ngoài roster luôn bị từ chối (đã bỏ chức năng vãng lai, 2026-10-26); bài thi mặc định chỉ cho SV trong roster (`exam.allow_unlisted=0`), nếu bật `allow_unlisted=1` cho phép SV tự do vào thi.
- A10: Khoá đăng nhập: mỗi chu kỳ 5 lần sai → khoá 1 → 3 → 5 → 10 → 20 phút (sau đó giữ 20); hết khoá được thêm 5 lần; đăng nhập đúng reset. Admin mở khoá xoá cả khoá tạm.
- A11: Geofence điểm danh: bán kính **do GV chọn khi mở QR** (mặc định 20 m, giới hạn 5–500 m, sửa được khi buổi còn OPEN), sai số GPS tối đa **30 m**. Trong phạm vi → ghi nhận; ngoài phạm vi → `UNEXCUSED` + `OUT_OF_RANGE`.
- A12: Bài thi cũng kiểm tra vị trí **lúc vào thi** (cùng ngưỡng 20 m/30 m); không đạt → lượt thi `HOLD` (không nhận đề) chờ GV *Cho phép vào* / *Từ chối*; còn `HOLD` khi kết thúc → `DENIED`.

## 8. Lịch sử kiến trúc
Xem `CHANGELOG.md` cho thay đổi theo chức năng.
- 2026-10-25: Hoàn thành Phase 9 — Tối ưu hóa tải 150 sinh viên đồng thời (HikariCP pool 60, Tomcat 200 threads, latency < 1.0s), đóng gói toàn diện 1 JAR 81MB tích hợp Vue 3 SPA, cấu hình SPA fallback routing không xung đột API.
- 2026-10-25: Hoàn thành Phase 8 — Module `grading`, `history`, `dashboard`, xuất báo cáo R3/R4 (XLSX, DOCX, PDF) có watermark chính thức/tạm tính, tra cứu điểm thi công khai bằng MSSV + lookupCode.
- 2026-10-25: Hoàn thành Phase 7 — Module chống gian lận & giám sát phòng thi realtime (`ExamEvent`, `ExamMessage`, WebSocket STOMP, force submit, time extension, attempt reset).
- 2026-10-25: Hoàn thành Phase 6 — Module thi trực tuyến (`ExamAttempt`, `ShuffleService` Fisher-Yates + SplittableRandom, autograding MCQ, student taking flow).
- 2026-10-24: Hoàn thành Phase 5 — Module `com.qrattend.exam` quản lý đề thi, câu hỏi, đáp án, che giấu đáp án đúng bảo mật, 15s reveal countdown, Excel question import [NEW-010], student preview [NEW-011], pin_last [NEW-014].
- 2026-10-24: Hoàn thành Phase 4 — Module `com.qrattend.export` xuất R1/R2 (XLSX, DOCX, PDF) với embedded font Arial Identity-H đảm bảo hiển thị tiếng Việt Unicode 100%.
- 2026-10-24: Khởi tạo thiết kế.

## Lọc đa chiều (faceted filtering) — P11.3
- Trang **Lớp dạy**: khoa → học kỳ ↔ môn học. Trang **Sinh viên**: lớp ↔ học kỳ ↔ môn học.
- Mỗi ô lọc có danh sách lựa chọn **tính theo các ô còn lại** (bỏ chính nó), lấy từ `GET /classes|students/filter-options`; chọn ô nào thì các ô khác tự thu hẹp, ô đang chọn vẫn đổi được. Chỉ tính trên lớp học phần của GV đăng nhập (`course_section.teacher_id`).
- Danh sách lọc bằng một truy vấn JPQL với `EXISTS` (semi-join) trên index sẵn có (FK `class_id`, `uq_cs`), tham số null = bỏ qua điều kiện.
- FE: `composables/useFacetFilters.ts` — debounce 150ms, huỷ request cũ (AbortController, "latest wins"), tự bỏ lựa chọn không còn hợp lệ rồi tải lại.
- Không dùng A*/IDA*: đây là bài lọc dữ liệu, không phải tìm đường/tìm kiếm trạng thái.

## Quản lý khoa (ADMIN) — P11.3
- ADMIN quản lý khoa ở dashboard (`/admin/faculties`); không còn thêm khoa trong form tài khoản; `POST /faculties` chỉ còn TEACHER. ADMIN vẫn `GET /faculties/**` để chọn khoa khi tạo/sửa tài khoản.
- Xoá khoa bị chặn nếu còn lớp, môn học hoặc tài khoản thuộc khoa. Mọi thao tác ghi nhật ký (`CREATE_FACULTY`, `EDIT_FACULTY`, `DELETE_FACULTY`).
