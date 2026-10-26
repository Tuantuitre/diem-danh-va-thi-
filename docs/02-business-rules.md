# 02 — Luật nghiệp vụ

## 1. Điểm danh

### 1.1 Trạng thái bản ghi & điểm trừ
| Status | Ý nghĩa | Điểm trừ |
|---|---|---|
| `PRESENT` | Có mặt đúng giờ | 0 |
| `LATE` | Đến muộn (quét sau `late_after`) | **0.5** |
| `EXCUSED` | Nghỉ có phép | **0.5** (bằng đi muộn) |
| `UNEXCUSED` | Nghỉ không phép (kể cả không quét) | **1.0** |
| `PENDING` | **Ô trống** — SV có quét nhưng chưa xác minh được vị trí (không GPS / sai số lớn); GV phải chọn thủ công | chưa tính — phải xử lý trước khi chốt |

Giá trị điểm trừ đặt ở `app.attendance.penalty.*` (mặc định như trên).

### 1.2 Công thức (theo 1 SV trong 1 lớp học phần, chỉ tính buổi đã **FINALIZED**; buổi đang REVIEW hiển thị "tạm tính")
```
penaltyTotal       = Σ điểm trừ các buổi
attendanceScore    = max(0, base − penaltyTotal)            // base = course_section.attendance_base_score (mặc định 10)  [ASSUMPTION A3]
countedAbsences    = #UNEXCUSED + (count_excused_in_ban ? #EXCUSED : 0)   // mặc định chỉ tính không phép  [A4]
totalSessions      = course_section.total_sessions           // mặc định tín chỉ × 5  [A1]
maxAllowedAbsences = floor(totalSessions × max_absent_percent / 100)   // mặc định 20%  [A2], cấu hình 20–30
warnAt             = max(1, maxAllowedAbsences)
level = GREEN   nếu countedAbsences <  warnAt
        YELLOW  nếu warnAt ≤ countedAbsences ≤ maxAllowedAbsences
        RED     nếu countedAbsences >  maxAllowedAbsences   → examBanned = true
```

> Chỉ buổi **FINALIZED** mới được cộng vào điểm danh toàn phần của môn: bấm *Chốt* chính là bước chuyển dữ liệu buổi đó sang bảng tổng hợp môn (xem §1.8).

### 1.3 Ví dụ (môn 3 tín chỉ → 15 buổi)
| max_absent_percent | maxAllowed | Nghỉ KP = 0–2 | = 3 | = 4 | = 5 |
|---|---|---|---|---|---|
| 20% | 3 | GREEN | **YELLOW** | **RED (cấm thi)** | RED |
| 30% | 4 | GREEN | GREEN | **YELLOW** | **RED (cấm thi)** |

Đúng ví dụ yêu cầu: 3 tín chỉ, nghỉ buổi thứ 3 → vàng, buổi thứ 4 → đỏ cấm thi.

**Ví dụ tính điểm** (3 tín, 15 buổi, 20%): 2 muộn, 1 nghỉ có phép, 2 nghỉ không phép → `10 − 2×0.5 − 1×0.5 − 2×1 = 6.5`. `countedAbsences` = 2 (mặc định, chỉ không phép) → xanh; nếu `count_excused_in_ban=1` → 3 → **vàng**. *(Q1 ở `ARCHITECTURE.md` §7.1)*

### 1.4 Hiệu lực cấm thi
- Khi SV vào thi (`join`), server tính `examBanned` cho `course_section` của bài thi. Bị cấm → từ chối vào, thông báo "Bạn bị cấm thi do nghỉ quá số buổi quy định" (không lộ số liệu chi tiết).
- GV có thể cấp **ngoại lệ** (`ban_override`) kèm lý do `[AGENT-ADDED]`; ghi `audit_log`.
- Bảng tổng hợp hiển thị: xanh / vàng / đỏ + số buổi nghỉ + điểm chuyên cần.

### 1.5 Vòng đời buổi điểm danh
```
DRAFT ──open──► OPEN ──complete──► REVIEW ──finalize──► FINALIZED
                 ▲                    │  ▲                  │
                 └────── reopen ──────┘  └──── unlock(lý do, audit) ──┘
```
| Từ → Đến | Điều kiện | Tác dụng phụ |
|---|---|---|
| DRAFT→OPEN | có roster; nếu `geo_required=1` phải đã đặt toạ độ lớp | sinh `qr_token`, `join_code`, `opened_at`; QR hoạt động |
| OPEN→REVIEW | GV bấm *Hoàn thành* | vô hiệu QR; roster chưa quét → `UNEXCUSED` (`source=AUTO_ABSENT`); bản ghi `PENDING` giữ nguyên |
| REVIEW→FINALIZED | GV bấm *Chốt*; **không còn bản ghi `PENDING`** (nếu còn → 409 `STATE_INVALID` + danh sách) | khoá CRUD; **cộng buổi vào điểm danh toàn phần của môn** (tính lại chuyên cần/cảnh báo) |
| REVIEW→OPEN | GV mở lại (nếu cần) | bản ghi `AUTO_ABSENT` chưa sửa tay bị xoá để SV quét tiếp |
| FINALIZED→REVIEW | unlock + lý do | ghi `audit_log` |

### 1.6 Check-in của SV
1. `qr_token` (QR **tĩnh** theo buổi) hợp lệ + session `OPEN`, nếu không → "Buổi điểm danh đã đóng".
2. Chuẩn hoá MSSV (trim, upper). Nếu có trong roster lớp → hiện tên roster để xác nhận (không cho đổi); nếu không có → từ chối (không có SV vãng lai; sinh viên không cần nhập họ tên).
3. **Vị trí (geofence)** — nếu `geo_required=1`:
   - Client lấy vị trí bằng `watchPosition({enableHighAccuracy:true, maximumAge:0})` tối đa 15 s, giữ mẫu có `accuracy` nhỏ nhất, dừng sớm khi `accuracy ≤ geo_max_accuracy_m`; gửi `{lat,lng,accuracyM}` (thiếu nếu GPS tắt/từ chối).
   - Server xác định `locationStatus` (mặc định bán kính **20 m**, sai số tối đa **30 m**):

| `locationStatus` | Điều kiện | Bản ghi |
|---|---|---|
| `OK` | `accuracy ≤ 30` và `distance ≤ 20` | `PRESENT`/`LATE` (bước 5) |
| `OUT_OF_RANGE` | `accuracy ≤ 30` và `distance > 20` | `UNEXCUSED` + cờ `OUT_OF_RANGE`, lưu `distance_m`. SV nhận cảnh báo: "Bạn cách lớp {d} m (cho phép {r} m) nên bị ghi vắng. Nếu đang ở trong lớp, hãy bật GPS chính xác cao và điểm danh lại." GV thấy dòng cam. |
| `MISSING` | không có toạ độ (GPS tắt / từ chối / timeout) | **`PENDING` — ô trạng thái để trống**, cờ `NO_GPS`, `lat/lng/distance` trống |
| `INACCURATE` | `accuracy > 30` | **`PENDING` (ô trống)**, cờ `LOW_ACCURACY`, lưu toạ độ + sai số nhưng không tính khoảng cách |

   - Với `PENDING`, SV thấy: "Chưa xác minh được vị trí nên điểm danh của bạn đang chờ giảng viên xác nhận. Bật GPS và thử lại để được ghi nhận ngay."
   - **Điểm danh lại** khi buổi còn `OPEN`: lần sau `OK` → nâng lên `PRESENT/LATE` (bỏ cờ); `PENDING` → `OUT_OF_RANGE` → `UNEXCUSED`; không hạ cấp bản ghi đã `OK`; không ghi đè bản ghi GV đã sửa tay (`source=MANUAL`).
   - Chỉ lưu vị trí tại thời điểm điểm danh (không theo dõi liên tục); UI nêu rõ lý do xin quyền vị trí.
4. Trùng `(session_id, student_code)` → trả bản ghi cũ ("Bạn đã điểm danh lúc hh:mm"), không tạo mới (ngoại trừ nâng trạng thái ở bước 3).
5. Trạng thái: `now > late_after ? LATE : PRESENT` (nếu `late_after` null → luôn PRESENT).
6. `device_id` (UUID lưu `localStorage`) đã dùng cho MSSV khác trong cùng buổi → vẫn ghi nhưng gắn cờ `DEVICE_DUP` để GV xem khi rà soát `[AGENT-ADDED]`.
7. Rate limit: 10 request/phút/IP cho endpoint công khai.

> **Giới hạn trung thực**: ứng dụng giả lập GPS (mock location) hoặc công cụ dev có thể đánh lừa Geolocation của trình duyệt. Geofence là lớp chặn chính cho điểm danh hộ từ xa; hỗ trợ bởi cờ `DEVICE_DUP`, việc phải cùng mạng LAN với máy giảng viên và bước rà soát của GV.

### 1.7 Thiết lập vị trí lớp học (GV)
- Nút **Lấy vị trí của tôi**: dùng `watchPosition` ~10 s, chọn mẫu có sai số nhỏ nhất, hiển thị sai số; cảnh báo nếu sai số > bán kính — nên dùng **điện thoại đứng trong phòng** vì laptop định vị theo Wi-Fi thường sai số hàng chục–hàng trăm mét. Hoặc nhập tay lat/lng.
- **Bán kính do GV chọn khi mở QR**: hộp thoại *Mở điểm danh* có ô bán kính (preset 20 / 30 / 50 / 100 m hoặc nhập tự do 5–500 m), mặc định lấy từ lớp học phần (20 m). Sửa được khi buổi còn `OPEN` (áp dụng cho các lần quét sau; bản ghi cũ không tự tính lại — GV sửa tay ở REVIEW). Bài thi: chọn bán kính trong hộp thoại *Xuất bản* tương tự.
- **Lưu làm mặc định của lớp học phần** (`course_section.geo_*`); buổi/bài thi mới sao chép snapshot từ đó, sửa riêng được. Bán kính mặc định **20 m**, sai số tối đa chấp nhận **30 m**.
- Tắt `geo_required` cho một buổi (học online/ngoài trường) phải xác nhận; khi tắt, check-in như bình thường không cần vị trí.
- Lưu ý: 20 m gần ngưỡng nhiễu GPS trong nhà → dự kiến có ca `PENDING`/`OUT_OF_RANGE` giả; GV có thể tăng bán kính riêng từng buổi (vd 30–50 m) hoặc sửa tay khi rà soát.

### 1.8 Chốt buổi → điểm danh toàn phần của môn
1. Ở `REVIEW`, mọi ô trạng thái trống (`PENDING`) tô vàng, banner "Còn n ô chưa quyết định". GV **chọn thủ công** PRESENT / LATE / EXCUSED / UNEXCUSED cho từng ô (có thể ghi chú lý do; ghi `updated_by`).
2. Nút *Chốt* khoá cho tới khi `PENDING = 0`; API trả 409 `STATE_INVALID` + `pendingRecordIds[]` nếu gọi sớm.
3. Hộp thoại xác nhận: "Chốt sẽ cộng buổi này vào điểm danh toàn phần của môn".
4. Sau chốt, buổi được tính vào `attendance-summary` của lớp học phần (điểm chuyên cần, vàng/đỏ, cấm thi); buổi chưa chốt không được tính. *Unlock* → buổi bị loại khỏi tổng hợp cho tới khi chốt lại.

## 2. Thi

### 2.1 Vòng đời bài thi
```
DRAFT ──publish──► PUBLISHED ──start──► RUNNING ──end──► ENDED ──(chấm)──► GRADING ──finalize──► FINALIZED
```
- DRAFT: sửa tự do. PUBLISHED: có QR/lobby, **không sửa câu hỏi** (muốn sửa → *unpublish* nếu chưa có SV vào).
- RUNNING: đồng hồ chạy; SV đã vào lobby bắt đầu làm; SV vào muộn được vào đến `started_at + late_join_minutes` (mặc định 5 phút) và trước `close_at`; sau đó `EXAM_NOT_OPEN`.
- ENDED: tự động khi hết giờ tất cả hoặc GV bấm *Kết thúc*; mọi lượt chưa nộp bị `FORCED/TIME_UP` nộp; lượt còn `HOLD` → `DENIED`.
- Bài thi **MCQ** sau ENDED chuyển thẳng GRADING (điểm đã tự tính, GV chỉ sửa nếu cần); **ESSAY** cần chấm.
- FINALIZED: khoá điểm; sửa cần unlock + lý do (audit).

### 2.2 Vào thi (`join`)
1. Token bài thi hợp lệ, trạng thái `PUBLISHED` hoặc `RUNNING`.
2. Kiểm tra roster (như điểm danh) và **cấm thi** (1.4).
3. **Vị trí** (nếu `exam.geo_required=1`, mặc định bật; cùng thuật toán và ngưỡng §1.6 bước 3: bán kính 20 m, sai số ≤ 30 m): `OK` → lượt thi `JOINED`; `MISSING` / `INACCURATE` / `OUT_OF_RANGE` → lượt thi **`HOLD`** (cờ `NO_GPS` / `LOW_ACCURACY` / `OUT_OF_RANGE`): SV nhận token nhưng **không nhận đề**, thấy "Đang chờ xác minh vị trí / giảng viên cho phép". GV thấy dòng cam trong lobby với *Cho phép vào* (`geo_override=1`, audit → `JOINED`) hoặc *Từ chối* (`DENIED`). SV bật GPS / vào phòng rồi bấm *Thử lại* (`POST /public/attempts/me/location`) → nếu `OK` tự chuyển `JOINED`. Chỉ kiểm tra **lúc vào thi** (không theo dõi liên tục — Q4).
4. Đã có lượt `(exam_id, student_code)`: chưa nộp → cho tiếp tục **trên cùng `device_id`** (ghi sự kiện `PAGE_RELOAD`/`RESUME`); khác thiết bị → từ chối, GV phải *cho vào lại* `[AGENT-ADDED]`; đã nộp → từ chối.
5. Tạo `exam_attempt` + token (chỉ lưu hash SHA-256).

### 2.3 Xáo câu, xáo đáp án & ẩn đáp án

**Thuật toán — mỗi sinh viên một thứ tự ngẫu nhiên riêng** (`ShuffleService`):
1. **Thời điểm**: khi lượt thi chuyển `JOINED → IN_PROGRESS` (lần đầu lấy đề khi exam `RUNNING`), trong 1 transaction. **Idempotent**: nếu đã có `attempt_question` thì trả lại, không xáo lại (reload an toàn).
2. **Seed**: `seed = SecureRandom.nextLong()` (không suy từ MSSV/attemptId nên không đoán được), lưu `exam_attempt.shuffle_seed`. Snapshot ở `attempt_question` mới là nguồn sự thật; seed phục vụ tái hiện/kiểm tra.
3. **Fisher–Yates** (đồng đều, O(n)) trên `SplittableRandom(seed)`:
```
permute(ids, rng):
  a = copy(ids)
  for i = len(a) - 1 down to 1:
      j = rng.nextInt(i + 1)       // 0..i; KHÔNG dùng sort(random()) và KHÔNG dùng Collections.shuffle không seed
      swap(a[i], a[j])
  return a
```
4. **Thứ tự câu**: nếu `exam.shuffle_questions` → `permute(questionIds theo order_no, SplittableRandom(seed))`; ngược lại giữ `order_no`.
5. **Thứ tự đáp án** từng câu SINGLE/MULTIPLE: nếu `exam.shuffle_options` → `rngO = SplittableRandom(seed XOR (questionId × 0x9E3779B97F4A7C15L))` (độc lập với thứ tự câu, tái hiện được); xáo các đáp án `pin_last=0`, các đáp án `pin_last=1` (vd "Tất cả đáp án trên") giữ thứ tự gốc **ở cuối** `[AGENT-ADDED NEW-014]`.
6. **Lưu**: `attempt_question(attempt_id, question_id, order_no = vị trí hiển thị, option_order = "id,id,id")`; câu tự luận `option_order = NULL`.
7. **Phục vụ & chấm**: DTO cho SV dựng theo `attempt_question`; SV trả lời bằng **option id** (không phải vị trí) nên chấm điểm không phụ thuộc thứ tự.
8. **Giới hạn**: đề ≤ 3 câu có thể trùng thứ tự giữa 2 SV (xác suất 1/n!); không ép duy nhất.
9. **Test**: hoán vị hợp lệ (đủ, không trùng, không thiếu) · cùng seed → cùng kết quả · khác seed → khác (n ≥ 8) · kiểm định đồng đều (20 000 lần xáo n=5, tần suất mỗi cặp (id, vị trí) ≈ 1/n, lệch ≤ 5%) · `pin_last` luôn ở cuối · reload không đổi · chấm đúng với các thứ tự khác nhau.

**Ẩn đáp án**
- DTO gửi SV **không** có `is_correct`, `reference_answer`.
- Giao diện GV: đáp án đúng bị che sau khi lưu (`exam.answers_hidden=true`); *Hiện đáp án* → ghi `audit_log`, tự che lại sau 15 giây.

### 2.4 Chấm trắc nghiệm (server, ngay khi nộp)
```
scale        = exam.max_score / Σ question.points        // mặc định max_score = 10
SINGLE       : đúng nếu đáp án chọn = đáp án đúng
MULTIPLE     : đúng nếu tập chọn = tập đúng (all-or-nothing)
mcq_score    = Σ (points câu đúng) × scale               // không trừ điểm câu sai, bỏ trống = 0; làm tròn 2 chữ số
```
- Nộp xong: nếu `show_score_immediately` → trả `{score, maxScore, correctCount, total}` **không** trả câu nào sai/đáp án đúng.

### 2.5 Tự luận
- Nộp: SV chỉ nhận "Đã nộp bài — điểm sẽ được thông báo sau"; `grading_status=PENDING`.
- GV chấm từng câu (`score ≤ points`, nhận xét tuỳ chọn); `total = Σ score` (đã quy về thang `max_score`).
- Sửa điểm: GV có thể nhập đè `total_score` (lý do bắt buộc, ghi audit).
- Chốt điểm: tất cả lượt `SUBMITTED` phải có `grading_status=GRADED` (hoặc GV xác nhận bỏ qua) → `FINAL`.
- Công bố kết quả cho SV tra cứu: `results_released` `[AGENT-ADDED]`.

### 2.6 Nộp bài — lý do (`submit_reason`)
`MANUAL` · `TIME_UP` · `FORCED_BY_TEACHER` · `VIOLATION_LIMIT` · `EXAM_ENDED`. Nộp là **idempotent** (gọi lại trả kết quả cũ). Sau nộp, mọi PUT đáp án bị từ chối.

### 2.7 Thời gian
`expires_at = min(started_at + duration + extra_minutes, exam.close_at ?: ∞)`. Server tự nộp khi quá `expires_at` (scheduler 1 s + kiểm tra lazy khi có request). Client nhận `serverNow` + `expiresAt` để đếm ngược, tự hiệu chỉnh lệch đồng hồ.

## 3. Lịch sử & quyền sở hữu
- Mọi bản ghi gắn `created_by`/`teacher_id`; truy vấn luôn lọc theo GV hiện tại.
- Xoá mềm bài thi/buổi điểm danh (`deleted_at`) — lịch sử vẫn xem được trong báo cáo; không xoá cứng khi đã có lượt thi/bản ghi.

## 4. Tài khoản & đăng nhập

### 4.1 Đổi mật khẩu bắt buộc
`must_change_password=1` khi tài khoản mới tạo (mặc định) hoặc sau `reset-password`. Đăng nhập đúng vẫn cấp JWT nhưng có claim `pwdChange=true`; mọi endpoint ngoại trừ `/auth/me`, `/auth/change-password`, `/auth/logout` trả 403 `MUST_CHANGE_PASSWORD`. FE chuyển thẳng tới màn đổi mật khẩu. Mật khẩu mới: ≥ 8 ký tự, khác mật khẩu cũ.

### 4.2 Khoá tạm luỹ tiến
Cấu hình: `app.auth.max-failed-attempts=5`, `app.auth.lock-minutes=1,3,5,10,20`.
- Mỗi lần sai mật khẩu: `failed_login_count = failed_login_count + 1` (UPDATE nguyên tử).
- Đạt 5: `locked_until = now + lock-minutes[lock_level]` (vượt mảng thì giữ 20), `lock_level++`, `failed_login_count = 0`.
- Đang khoá (`locked_until > now`): từ chối **kể cả nhập đúng** → `ACCOUNT_TEMP_LOCKED` kèm `retryAfterSeconds`; không tăng bộ đếm.
- Hết khoá: được thêm 5 lần thử; sai hết → khoá cấp kế tiếp.
- Đăng nhập đúng: `failed_login_count=0`, `lock_level=0`, `locked_until=NULL`.
- Username không tồn tại: thông báo chung "Sai tên đăng nhập hoặc mật khẩu" (không lộ tài khoản có tồn tại), không đếm.

| Đợt 5 lần sai thứ | Khoá |
|---|---|
| 1 | 1 phút |
| 2 | 3 phút |
| 3 | 5 phút |
| 4 | 10 phút |
| 5 trở đi | 20 phút |

### 4.3 Khoá/mở khoá bởi admin
- `status=LOCKED`: không đăng nhập được (`ACCOUNT_LOCKED`: "Tài khoản bị khoá, liên hệ quản trị viên") cho tới khi admin mở.
- **Mở khoá** (một nút): `status=ACTIVE` + xoá khoá tạm (`failed_login_count=0, lock_level=0, locked_until=NULL`) — dùng được cả khi đang khoá tạm.
- Khoá tài khoản đang đăng nhập: `JwtFilter` kiểm tra `status` (cache ≤ 10 s) → request kế tiếp bị từ chối.
- Admin không tự khoá / hạ quyền chính mình. Khoá, mở khoá, reset mật khẩu ghi `audit_log`.
- Cột trạng thái trên UI admin: *Hoạt động · Khoá tạm đến hh:mm (cấp n) · Bị khoá*.
- Không giới hạn số lượt đăng nhập đúng / số phiên (app nội bộ).

### 4.4 Phân quyền & Phạm vi Quản lý khoa (MANAGER)
- Tài khoản `MANAGER` bắt buộc phải gắn với một `faculty_id`.
- `MANAGER` chỉ có quyền truy xuất dữ liệu thuộc phạm vi khoa được gán (lớp dạy, sinh viên, lớp học phần, điểm danh, bài thi, điểm thi).
- Mọi API truy vấn của MANAGER tự động lọc theo `faculty_id` của tài khoản hiện tại. Cố tình truy vấn ID khoa khác trả về 403 `FORBIDDEN` hoặc rỗng.
- Tính chất **Chỉ Đọc (Read-only)**: Mọi thao tác ghi (POST/PUT/DELETE) vào danh mục, phiên điểm danh, bài thi bị chặn 403.
- Giao diện MANAGER độc lập tại `/manager/**` với bố cục `ManagerLayout`.

## 5. Theo dõi hành vi hệ thống (Activity Log)
- Hệ thống duy trì bảng `activity_log` ghi nhận mọi hành vi đăng nhập và thao tác quản trị / giảng dạy quan trọng:
  - `LOGIN`: Đăng nhập thành công (kèm IP, user agent).
  - `LOGIN_FAILED`: Đăng nhập thất bại (kèm lý do, username thử đăng nhập, IP).
  - `LOGOUT`: Đăng xuất khỏi hệ thống.
  - `USER_MGMT`: Tạo user, đổi role, gán khoa, khoá/mở khoá tài khoản, reset mật khẩu.
  - `CATALOG`: Tạo/sửa môn học, sửa thông tin sinh viên, thêm/xoá SV vào lớp.
  - `ATTENDANCE`: Tạo buổi, mở QR, hoàn thành, cập nhật trạng thái bản ghi, chốt buổi (finalize), mở lại/mở khoá (unlock).
  - `EXAM`: Tạo đề, cập nhật câu hỏi, xuất bản, bắt đầu/kết thúc bài thi, cảnh báo/ép nộp, chấm tự luận, sửa điểm tổng, chốt điểm, công bố kết quả.
  - `EXPORT`: Xuất các file báo cáo R1–R6.
- Log được ghi nhận phi đồng bộ hoặc qua try-catch độc lập, không làm ngắt quãng hoặc ảnh hưởng đến hiệu năng luồng xử lý chính.
- Chỉ tài khoản `ADMIN` mới có quyền tra cứu nhật ký hoạt động qua `/api/v1/admin/activity-log`.

## 6. Danh mục & Giao diện tối ưu
- **Khoa**: Giao diện Giảng viên chỉ cho phép xem chi tiết môn học thuộc khoa; không có nút Thêm/Sửa/Xóa Khoa. Admin quản lý phân khoa cho người dùng.
- **Môn học**: Cho phép tạo mới môn học (mã môn, tên, số tín chỉ, khoa). Cung cấp 2 nút điều hướng nhanh: "Lớp học phần" (lọc theo môn) và "Lớp dạy" (lọc theo môn). Click tên môn mở Drawer chi tiết môn học kèm danh sách sinh viên các lớp học phần.
- **Lớp dạy** (trước đây là "Lớp sinh hoạt"): Drawer danh sách sinh viên có nút Sửa thông tin SV (MSSV, họ tên, email, sđt) trước nút Xóa.
- **Sinh viên**: Đầy đủ thêm, sửa, xóa. Bảng danh sách sinh viên hiển thị cột Lớp mà sinh viên thuộc về.
- **Lớp học phần**: Cột "Điểm gốc" chuyên cần được cấu hình độ rộng `min-width` tối thiểu 110px đảm bảo không bị co rúm hay che khuất văn bản.

