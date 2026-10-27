# 02 — Luật nghiệp vụ

> **Đợt R (2026-10-27, `PLANNED`)**: luật bất biến mới **B1–B6** và các luật liên quan nằm ở **§7**. Các mục §1.6 / §2.1 / §2.2 / §2.4 bên dưới đã được sửa tại chỗ, phần đổi đánh dấu **[R…]**. Phụ lục nguồn: `AGENT_PROMPT_PHU_LUC_R.md`.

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

**[Đợt R]** Ngoài `status`, bản ghi có thêm `face_status` (nhãn "Thiếu quét khuôn mặt" / "Khuôn mặt không khớp" / "Miễn quét") và cờ mới `OUT_OF_RANGE_NEAR`, `NEW_DEVICE` — xem §7.2, §7.4, §7.6, §7.9.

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
1. **[R2.5]** Token QR hợp lệ (**xoay vòng** theo `qr_rotate_seconds`, hoặc tĩnh nếu `=0`; hoặc vào bằng mã phòng 6 số — §7.3) + session `OPEN`, nếu không → "Buổi điểm danh đã đóng".
2. **[R1 — B1]** Chuẩn hoá MSSV (trim, upper). SV **phải nhập MSSV + họ tên**, cả hai phải khớp danh sách lớp (so khớp họ tên sau chuẩn hoá, §7.1). Sai → một thông báo chung "Thông tin không khớp danh sách lớp" (`IDENTITY_MISMATCH`), **không tạo bản ghi**, không lộ trường nào sai hay MSSV có tồn tại không. **Không có SV vãng lai ở bất kỳ luồng nào** (§7.11).
3. **Vị trí (geofence)** — nếu `geo_required=1`:
   - Client lấy vị trí bằng `watchPosition({enableHighAccuracy:true, maximumAge:0})` tối đa 15 s, giữ mẫu có `accuracy` nhỏ nhất, dừng sớm khi `accuracy ≤ geo_max_accuracy_m`; gửi `{lat,lng,accuracyM}` (thiếu nếu GPS tắt/từ chối).
   - Server xác định `locationStatus` (mặc định bán kính **20 m**, sai số tối đa **30 m**):

| `locationStatus` | Điều kiện | Bản ghi |
|---|---|---|
| `OK` | `accuracy ≤ A` và `distance ≤ r` *(r = bán kính GV đặt; A = `geo_max_accuracy_m`, mặc định **2×r** từ R7.11, trước đây 30 m)* | `PRESENT`/`LATE` (bước 5) |
| `OUT_OF_RANGE_NEAR` *(R1.6)* | `accuracy ≤ A` và `r < distance ≤ 2r` | **`PENDING`** + cờ `OUT_OF_RANGE_NEAR` (GV quyết), lưu `distance_m`. SV thấy: "Bạn hơi xa vị trí lớp ({d} m, cho phép {r} m); điểm danh đang chờ giảng viên xác nhận." |
| `OUT_OF_RANGE` | `accuracy ≤ A` và `distance > 2r` *(trước R1.6: `> r`)* | `UNEXCUSED` + cờ `OUT_OF_RANGE`, lưu `distance_m`. SV nhận cảnh báo: "Bạn cách lớp {d} m (cho phép {r} m) nên bị ghi vắng. Nếu đang ở trong lớp, hãy bật GPS chính xác cao và điểm danh lại." GV thấy dòng cam. |
| `MISSING` | không có toạ độ (GPS tắt / từ chối / timeout) | **`PENDING` — ô trạng thái để trống**, cờ `NO_GPS`, `lat/lng/distance` trống |
| `INACCURATE` | `accuracy > A` | **`PENDING` (ô trống)**, cờ `LOW_ACCURACY`, lưu toạ độ + sai số nhưng không tính khoảng cách |

   - Với `PENDING`, SV thấy: "Chưa xác minh được vị trí nên điểm danh của bạn đang chờ giảng viên xác nhận. Bật GPS và thử lại để được ghi nhận ngay."
   - **Điểm danh lại** khi buổi còn `OPEN`: lần sau `OK` → nâng lên `PRESENT/LATE` (bỏ cờ); `PENDING` → `OUT_OF_RANGE` → `UNEXCUSED`; không hạ cấp bản ghi đã `OK`; không ghi đè bản ghi GV đã sửa tay (`source=MANUAL`).
   - Chỉ lưu vị trí tại thời điểm điểm danh (không theo dõi liên tục); UI nêu rõ lý do xin quyền vị trí.
4. Trùng `(session_id, student_code)` → trả bản ghi cũ ("Bạn đã điểm danh lúc hh:mm"), không tạo mới (ngoại trừ nâng trạng thái ở bước 3).
5. Trạng thái: `now > late_after ? LATE : PRESENT` (nếu `late_after` null → luôn PRESENT).
6. `device_id` (UUID lưu `localStorage`) đã dùng cho MSSV khác trong cùng buổi → vẫn ghi nhưng gắn cờ `DEVICE_DUP` để GV xem khi rà soát `[AGENT-ADDED]`. **[R1.4 — B3]** Cờ **cộng dồn** (nâng cấp `PENDING→đạt` không được ghi đè cờ), thiết bị lạ của MSSV đã có thiết bị → `NEW_DEVICE`; ràng buộc xuyên buổi qua `student_device` — §7.4.
7. Rate limit: 10 request/phút/IP cho endpoint công khai. **[R2.4]** Trước đây chỉ có trong cấu hình; nay thực thi thật theo IP và theo mã phòng, khoá luỹ tiến 1/3/5/10 phút — §7.7.
8. **[R11 — B6]** Quét mặt (camera) cùng lúc gửi check-in; không quét được → `FACE_MISSING`, không khớp → `FACE_FAILED` (xử lý như `PENDING`) — §7.6.

> **Giới hạn trung thực**: ứng dụng giả lập GPS (mock location) hoặc công cụ dev có thể đánh lừa Geolocation của trình duyệt. Geofence là lớp chặn chính cho điểm danh hộ từ xa; hỗ trợ bởi cờ `DEVICE_DUP`, việc phải cùng mạng LAN với máy giảng viên và bước rà soát của GV.

### 1.7 Thiết lập vị trí lớp học (GV)
- Nút **Lấy vị trí của tôi**: dùng `watchPosition` ~10 s, chọn mẫu có sai số nhỏ nhất, hiển thị sai số; cảnh báo nếu sai số > bán kính — nên dùng **điện thoại đứng trong phòng** vì laptop định vị theo Wi-Fi thường sai số hàng chục–hàng trăm mét. Hoặc nhập tay lat/lng.
- **Bán kính do GV chọn khi mở QR**: hộp thoại *Mở điểm danh* có ô bán kính (preset 20 / 30 / 50 / 100 m hoặc nhập tự do 5–500 m), mặc định lấy từ lớp học phần (20 m). Sửa được khi buổi còn `OPEN` (áp dụng cho các lần quét sau; bản ghi cũ không tự tính lại — GV sửa tay ở REVIEW). Bài thi: chọn bán kính trong hộp thoại *Xuất bản* tương tự.
- ~~Lưu làm mặc định của lớp học phần~~ **(đã bỏ từ rev3, 2026-10-25: vị trí chỉ đặt theo từng buổi điểm danh — code là sự thật)**. Bán kính mặc định **20 m** (5–500 m); **[R7.11]** sai số tối đa mặc định = **2 × bán kính** (r = 20 m → 40 m; trước đây cố định 30 m), GV chỉnh tay được; đổi bán kính thì gợi ý tự đổi theo.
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
- RUNNING: đồng hồ chạy; SV đã vào lobby bắt đầu làm; SV vào muộn được vào đến `started_at + late_join_minutes` (mặc định 5 phút) và trước `close_at`; sau đó `EXAM_NOT_OPEN`. **[B5]** Giới hạn này chỉ áp cho lượt **mới**; SV đã có lượt thi của đề thì vào lại làm tiếp không bị chặn (§7.5).
- ENDED: tự động khi hết giờ tất cả hoặc GV bấm *Kết thúc*; mọi lượt chưa nộp bị `FORCED/TIME_UP` nộp; lượt còn `HOLD` → **`NOT_ADMITTED`** ("Chưa được vào thi"; không điểm; GV có nút *Từ chối chính thức* → `DENIED`) — §7.2, D21.
- Bài thi **MCQ** sau ENDED chuyển thẳng GRADING (điểm đã tự tính, GV chỉ sửa nếu cần); **ESSAY** cần chấm.
- FINALIZED: khoá điểm; sửa cần unlock + lý do (audit).

### 2.2 Vào thi (`join`)
1. Token bài thi hợp lệ, trạng thái `PUBLISHED` hoặc `RUNNING`.
2. **[R1.3 — B1]** Kiểm tra MSSV + họ tên khớp danh sách (§7.1; nguồn danh sách = roster hiện có của đề) và **cấm thi** (1.4).
3. **Vị trí** (nếu `exam.geo_required=1`, mặc định bật; cùng thuật toán và ngưỡng §1.6 bước 3: bán kính 20 m, sai số ≤ 30 m): `OK` → lượt thi `JOINED`; `MISSING` / `INACCURATE` / `OUT_OF_RANGE_NEAR` / `OUT_OF_RANGE` → lượt thi **`HOLD`** (cờ `NO_GPS` / `LOW_ACCURACY` / `OUT_OF_RANGE_NEAR` / `OUT_OF_RANGE`; **[Đợt R] không tự từ chối — GV quyết**, §7.2): SV nhận token nhưng **không nhận đề**, thấy "Đang chờ xác minh vị trí / giảng viên cho phép". GV thấy dòng cam trong lobby với *Cho phép vào* (`geo_override=1`, audit → `JOINED`) hoặc *Từ chối* (`DENIED`). SV bật GPS / vào phòng rồi bấm *Thử lại* (`POST /public/attempts/me/location`) → nếu `OK` tự chuyển `JOINED`. Chỉ kiểm tra **lúc vào thi** (không theo dõi liên tục — Q4).
4. Đã có lượt `(exam_id, student_code)`: chưa nộp → cho tiếp tục **trên cùng `device_id`** (ghi sự kiện `PAGE_RELOAD`/`RESUME`); khác thiết bị → từ chối, GV phải *cho vào lại* `[AGENT-ADDED]`; đã nộp → từ chối. **[R5.1/R5.2]** Thứ tự kiểm tra và bảng quyết định mới ở §7.5; khác thiết bị → `DEVICE_MISMATCH` kèm nút SV "Yêu cầu giáo viên mở khoá thiết bị" `[AGENT-ADDED NEW-018]`.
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
MULTIPLE     : đúng nếu tập chọn = tập đúng (all-or-nothing) — **đã chốt (R5.5)**: giữ nguyên, không chấm từng phần, không thêm `scoring_mode`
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

## 7. Đợt R — luật bất biến mới (B1–B6) và luật liên quan
> Nguồn: `AGENT_PROMPT_PHU_LUC_R.md` §2. Các luật này **ghi đè** những chỗ mâu thuẫn ở §1–§2. Dòng đánh dấu `[ASSUMPTION]` là phần agent suy ra, chờ chủ dự án xác nhận (số hiệu A13–A25 ở `ARCHITECTURE.md` §7).

### 7.0 Quyết định chủ dự án ảnh hưởng tới luật
| Quyết định | Luật cũ bị ghi đè | Luật mới |
|---|---|---|
| D2 | §3.12 AGENT_PROMPT: "Không dùng QR xoay vòng"; §1.6 "QR **tĩnh**" | **Điểm danh: QR xoay** (`qr_rotate_seconds`, mặc định 30 s, `0` = tắt). **Thi: link/QR cố định** |
| D3 | Mã 6 số chỉ hiển thị (`join-by-code-enabled=false`) | Mã 6 số **dùng để nhập tay** (mã phòng), bật mặc định |
| D1 | "Ngoài phạm vi: triển khai ra internet" | Chạy thật qua Cloudflare Quick Tunnel (`docs/09` §6) |
| D5 | "Ngoài phạm vi: camera giám sát" | Xác minh khuôn mặt khi điểm danh/vào thi (§7.6); **không** giám sát video liên tục, **không** lưu video |
| D4 | — | Cấu hình bảo mật hoãn tới R9 (`docs/05` §8) |

### 7.1 B1 — Định danh bắt buộc
Áp cho **điểm danh** (check-in) và **vào thi** (join, kể cả vào lại). SV nhập **MSSV + họ tên**; cả hai phải khớp danh sách (điểm danh: roster lớp của lớp học phần; thi: roster hiện có của đề). Họ tên so với `student.full_name` hiện tại.

**`NameNormalizer.normalize(s)`**: (1) Unicode **NFC** → (2) `trim` → (3) gộp mọi chuỗi khoảng trắng thành 1 dấu cách → (4) lower (`Locale.ROOT`) → (5) **bỏ dấu** tiếng Việt (NFD rồi xoá `\p{M}`) → (6) `đ→d` (`đ` không phân rã bằng NFD nên xử lý riêng). `matches(a,b) = normalize(a).equals(normalize(b))`. MSSV: `UPPER + trim` như hiện tại.

| Ví dụ | Kết quả |
|---|---|
| `Nguyễn Văn An` ↔ `nguyen van an` ↔ `  NGUYỄN   VĂN  AN ` | khớp |
| `Đặng Thị Hoa` ↔ `dang thi hoa` (`Đ`, `đ`) | khớp |
| `Nguyễn Văn An` ↔ `Nguyễn Văn Anh` | **không** khớp |
| `Trần Văn  Bình` (hai dấu cách) ↔ `Trần Văn Bình` | khớp |

> Hệ quả chấp nhận: bỏ dấu làm hai tên chỉ khác dấu (vd `Ân`/`An`) coi là một; danh tính vẫn gắn với MSSV nên không gây nhầm bản ghi.

**Khi sai**: **một** thông báo chung "Thông tin không khớp danh sách lớp" (`IDENTITY_MISMATCH`) — cùng mã HTTP và cùng hình dạng phản hồi dù sai họ tên, sai MSSV hay MSSV không tồn tại; **không tạo bản ghi nào**; không tiết lộ trường nào sai. Có tính vào rate limit (§7.7).

**Đã chốt (A19, D22, 2026-10-27)**: **không tồn tại khái niệm SV vãng lai** — bỏ hẳn `exam.allow_unlisted` và `is_guest` (cả hai bảng) cùng mọi mã/DTO/xuất/báo cáo liên quan; khớp họ tên + MSSV với danh sách là bắt buộc. R1.8 xử lý DB cũ bằng `SchemaPatch` (thứ tự và dữ liệu cũ: A39).

**Test**: unit `NameNormalizer` (có dấu/không dấu, hoa/thường, khoảng trắng thừa, `Đ/đ`, tên nhiều từ); integration: họ tên sai / MSSV sai / MSSV không tồn tại → cùng phản hồi, không tạo bản ghi (T7).

### 7.2 Vùng đệm GPS (R1.6 — chủ dự án đã chốt "không quá gấp đôi bán kính")
Ký hiệu: `r` = bán kính GV đặt (5–500 m), `d` = khoảng cách haversine, `A` = `geo_max_accuracy_m` (**mặc định 2×r**, R7.11).

| Điều kiện (xét theo thứ tự) | Điểm danh | Thi (A13, đã chốt) |
|---|---|---|
| thiếu toạ độ | `PENDING` + `NO_GPS` | `HOLD` + `NO_GPS` |
| `accuracy > A` | `PENDING` + `LOW_ACCURACY` | `HOLD` + `LOW_ACCURACY` |
| `d ≤ r` | `PRESENT`/`LATE` (đạt) | `JOINED` |
| `r < d ≤ 2r` | **`PENDING`** + `OUT_OF_RANGE_NEAR` | `HOLD` + `OUT_OF_RANGE_NEAR` |
| `d > 2r` | **`UNEXCUSED`** + `OUT_OF_RANGE` + cảnh báo SV | `HOLD` + `OUT_OF_RANGE` |

Ví dụ `r = 20 m` (A = 40 m): 15 m → đạt; 35 m → PENDING; 60 m → UNEXCUSED. `[ASSUMPTION]` chủ dự án sửa nếu hiểu sai "gấp đôi".
- **Thi không bao giờ tự `DENIED` vì GPS** (chủ dự án chốt 2026-10-27): `d ≤ r` → `JOINED`; `r < d ≤ 2r` và `d > 2r` → `HOLD` cho GV quyết (*Cho phép vào / Từ chối*). Lượt còn `HOLD` khi đề kết thúc → **`NOT_ADMITTED`** ("Chưa được vào thi", không điểm; GV vẫn có nút *Từ chối chính thức* → `DENIED`) — **không** tự `DENIED` (A37, D21).
- Điểm danh lại khi buổi còn `OPEN`: nâng cấp theo thứ tự `UNEXCUSED/PENDING → đạt`; **không hạ cấp** bản ghi đã đạt; **không ghi đè** `source=MANUAL`; cờ cộng dồn.
- **`desktop_policy`** (GV chọn theo buổi/đề; áp cho `device_class=desktop`): `PENDING` (chờ GV duyệt; thi → `HOLD`) · `RELAXED` (sai số tối đa 150 m thay cho A; **chỉ nới giới hạn sai số, các ngưỡng khoảng cách giữ nguyên** — A24) · `BLOCK` (bắt dùng điện thoại). Điện thoại/máy tính bảng: nghiêm ngặt như trên. `device_class` do **server** suy ra từ User-Agent.
- GV có màn thống kê phân bố `accuracy_m`/`distance_m` của buổi vừa rồi để tự chỉnh lần sau (R7.11); **không** tự đổi mặc định ngoài quy tắc 2×r.

### 7.3 B2 + B4 — Sức chứa, mã phòng, QR xoay, nhiều ca đồng thời
**Sức chứa (B2)**: mỗi SV tối đa **1 bản ghi/buổi** và **1 lượt/đề**; tổng bản ghi ≤ sĩ số. Ba lớp bảo đảm: (1) service, (2) `UNIQUE` ở DB (`uq_ar`, `uq_attempt`), (3) gửi lặp = **idempotent** (trả bản ghi hiện có, không 500; bắt `DataIntegrityViolationException` rồi đọc lại). SV bị xoá khỏi danh sách giữa chừng → bản ghi được đánh dấu cho GV rà soát (R1.5).

**Mã phòng (B4)**: mỗi buổi/đề có mã 6 số **duy nhất toàn hệ thống** (điểm danh đang mở + đề `PUBLISHED/RUNNING`), quản lý bằng bảng `active_join_code`.
| Đối tượng | Cấp mã | Giải phóng |
|---|---|---|
| Buổi điểm danh | `DRAFT→OPEN` | `OPEN→REVIEW`, xoá mềm; mở lại `REVIEW→OPEN` xin lại (cố giữ mã cũ — A17) |
| Đề thi | `publish` | `unpublish`, `end`, xoá |

**`resolve`** (`POST /public/join/resolve {code}`): mã đúng và còn hoạt động (và `allow_manual_code=1`) → `{kind, token, title, subject, className, roomLabel, status}`; mã sai / đã đóng / bị tắt nhập tay → **một** thông báo chung. SV phải thấy **Môn – Lớp – Ca/Phòng** và xác nhận **trước** khi nhập MSSV (B4). GV đặt `room_label` (≤ 80 ký tự), hiển thị lớn cạnh QR/mã.

**QR xoay (điểm danh)**: `slice = epochSec / qr_rotate_seconds`; server chấp nhận slice hiện tại + slice liền trước (+ grace vài giây); `qr_rotate_seconds = 0` → QR cố định. Giá trị hợp lệ đề xuất: `0` hoặc 10–300 giây `[ASSUMPTION]`. Sau khi mở link hợp lệ, server cấp `checkInTicket` (ký, ~3 phút) để SV nhập form chậm không bị hết hạn. Màn GV: QR tự đổi + đếm ngược. **Thi: `join_token` cố định** (không xoay), chỉ vào được khi `PUBLISHED/RUNNING`.

**Đường vòng có chủ ý (ghi rõ)**: mã 6 số **không xoay**, nên ai nhận mã từ bạn bè vẫn vào được dù QR đã đổi. Chống chia sẻ dựa vào B1 + B3 + GPS + rate limit + khuôn mặt; GV có thể tắt `allow_manual_code` để chỉ cho vào bằng QR.

### 7.4 B3 — Một SV một thiết bị (xuyên buổi)
- `deviceId` web (UUID ở `localStorage`) đổi/giả được → chỉ là **tín hiệu**; lớp chống gian lận chính là khuôn mặt (§7.6).
- **Trong buổi/đề (R1.4)**: thiết bị khác cho cùng MSSV → 409 + sự kiện realtime cho GV. Một thiết bị nhiều MSSV → `DEVICE_DUP`. **Cờ cộng dồn** (sửa lỗi hiện tại: nâng cấp `PENDING→đạt` ghi đè mất `flags`).
- **Xuyên buổi (R11.7)** bằng `student_device(student_code, teacher_id, device_id, first_session_id, approved, created_at)`, unique `(student_code, teacher_id, device_id)` (A18): buổi đầu thiết bị nào điểm danh cho MSSV → **gắn tự động** (`approved=1`). Hành vi khi gặp thiết bị lạ **phụ thuộc công tắc `app.device.cross-session-enforce`** (quyết định D7 của chủ dự án, 2026-10-27):

| | `false` — **dùng khi chạy Quick Tunnel** (mặc định) | `true` — **chỉ bật khi có hostname cố định** |
|---|---|---|
| Điểm danh: thiết bị lạ cho MSSV đã có thiết bị | cờ `NEW_DEVICE` **chỉ để thông tin** + WS `DEVICE_ALERT` tới GV **đang xem buổi** với nội dung "Thiết bị đã thay đổi so với lần đầu" (kèm họ tên + MSSV; vẫn ghi lịch sử nếu không ai đang xem — B7); **không** hạ `PENDING`, **không** bắt GV duyệt; `student_device` ghi nhận tự động (`approved=1`) | B3 gốc: `NEW_DEVICE` + **bắt buộc quét mặt** + bản ghi `PENDING` tới khi GV **Duyệt thiết bị mới** (A23) |
| Thi: vào lại từ thiết bị/URL mới | **được phép** sau khi khớp B1 (MSSV + họ tên) và **quét mặt lại**; cấp token mới (vô hiệu token cũ); gắn cờ `NEW_DEVICE` + báo GV; **không** chặn | `DEVICE_MISMATCH` + "Yêu cầu giáo viên mở khoá thiết bị" `[NEW-018]` |
| SV **đang được miễn quét** mà đổi thiết bị | **cần GV mở khoá** (thi: `DEVICE_MISMATCH` + yêu cầu mở khoá; điểm danh: `PENDING` + `NEW_DEVICE` chờ GV) — vì không còn lớp khuôn mặt bù lại `[ASSUMPTION A35]` cho nhánh điểm danh | như cột bên |
| Giao diện duyệt thiết bị (`DeviceApprovalList`) | ẩn (trừ trường hợp miễn quét ở trên) | hiện |

  **Lý do** (`ARCHITECTURE` §15 rủi ro 5): Quick Tunnel đổi origin mỗi lần chạy nên `localStorage` (gồm `deviceId`) bị xoá → nếu giữ `enforce=true` thì mỗi buổi **cả lớp** thành `NEW_DEVICE`. Khuôn mặt (lớp chính) lưu theo MSSV ở server nên **không** bị ảnh hưởng. Quét mặt lại khi vào lại từ thiết bị mới thất bại (`FACE_FAILED/FACE_MISSING`) → xử lý như §7.6 (thi → `HOLD`, GV *Cho phép vào / Từ chối*).
- Trước R11 chỉ có phần "trong buổi/đề"; `NEW_DEVICE` xuyên buổi chờ R11.7 (và chỉ có hiệu lực chặn khi `cross-session-enforce=true`).
- Lượt thi chưa có cột `flags`: cờ thiết bị của thi ghi bằng `exam_event` (`counted=0`) — A20.

### 7.5 B5 — Vào lại bài thi không bị chặn
Thứ tự trong `joinExam` (R5.1): (1) tìm lượt `(đề, MSSV)`; (2) nếu **chưa có** → lượt mới mới bị `late_join_minutes`, cấm thi, GPS, mặt chặn.
| Đã có lượt? | Trạng thái | B1 | `deviceId` | Kết quả |
|---|---|---|---|---|
| không | — | khớp | — | lượt mới: kiểm tra `late_join_minutes`, cấm thi, GPS, mặt → `JOINED`/`HOLD` |
| có | `SUBMITTED` (kể cả hết giờ/ép nộp) | khớp | bất kỳ | báo "đã nộp", không cấp token |
| có | `JOINED`/`IN_PROGRESS` | khớp | cùng | cấp **token mới** (vô hiệu token cũ), **bỏ qua** `late_join_minutes`, ghi `RESUME`/`PAGE_RELOAD` |
| có | `JOINED`/`IN_PROGRESS` | khớp | khác, `cross-session-enforce=false` (Quick Tunnel) | **vào lại được** sau khi khớp B1 + **quét mặt lại**; token mới; cờ `NEW_DEVICE` + WS `DEVICE_ALERT` (không chặn). **Trừ** SV đang miễn quét → như dòng dưới |
| có | `JOINED`/`IN_PROGRESS` | khớp | khác, `enforce=true` hoặc SV đang miễn quét | `DEVICE_MISMATCH`: SV bấm "Yêu cầu giáo viên mở khoá thiết bị" → GV chấp nhận → đặt lại thiết bị (`audit_log`) `[NEW-018]` |
| có | `HOLD` | khớp | cùng | tiếp tục chờ / `Thử lại` vị trí |
| có | `DENIED` | — | — | từ chối |
| có | `NOT_ADMITTED` | — | — | đề đã kết thúc: "Bạn chưa được vào thi vì chưa được giảng viên xác nhận. Hãy liên hệ giảng viên." (không cấp token) |
| có | — | **không khớp** | — | `IDENTITY_MISMATCH` |
> Phụ lục nhắc trạng thái `EXPIRED`; schema hiện không có giá trị này — hết giờ được nộp với `submit_reason=TIME_UP` (`SUBMITTED`). Lưu IP/UA của lần join đầu (`first_join_ip/ua`); join thứ hai khác thiết bị → cảnh báo GV (R5.3).

### 7.6 B6 — Xác minh khuôn mặt (biện pháp răn đe)
> **Ghi vào luật (R11.12)**: khuôn mặt là biện pháp **răn đe**, không phải bảo đảm tuyệt đối; **chủ dự án chấp nhận giới hạn** (không liveness/anti-spoof, có thể nhận nhầm/không nhận ra). Sai sót được xử lý bằng cách **GV sửa tay** sau khi SV báo trực tiếp (có `audit_log`).

**Nguyên tắc riêng tư**: hệ thống tự động so khớp; **không ai (SV, GV, ADMIN) xem được ảnh hay vector** qua UI/API; ảnh không vào file xuất/log. Không giám sát video, không lưu video; chỉ giữ ảnh **lần đăng ký đầu** (mã hoá). Dòng thông báo cố định cho SV: "Việc quét mặt do hệ thống tự động xác nhận; giảng viên không xem được ảnh của bạn."

| Tình huống | `face_status` | Hệ quả |
|---|---|---|
| Lần đầu của cặp (MSSV, giảng viên), chất lượng đạt | `ENROLLED` | đăng ký tự động (`face_profile.status=ACTIVE`), điểm danh/vào thi bình thường |
| Quét đạt, khớp mẫu | `OK` | luồng bình thường |
| Không quét được (từ chối quyền camera, không có camera, trình duyệt không hỗ trợ, chất lượng kém quá `max-attempts`, `face-service` không chạy) | `FACE_MISSING` = "Thiếu quét khuôn mặt" | xử lý như `PENDING`; GV bắt buộc chọn thủ công mới *Chốt* được; thi → `HOLD` + lý do |
| Quét nhưng không khớp | `FACE_FAILED` = "Khuôn mặt không khớp" | như trên; GV thấy **điểm số**, không thấy ảnh |
| Được miễn | `FACE_EXEMPT` = "Miễn quét" | vẫn qua B1 + GPS + thiết bị, chỉ bỏ bước mặt |

- Tối đa `app.face.max-attempts` lần thử/buổi (có giãn cách); vượt → `FACE_MISSING`.
- `FACE_MISSING/FACE_FAILED`: file xuất ghi "Thiếu quét khuôn mặt" (hoặc nhãn tương ứng) **cho tới khi GV xử lý**; sửa → `audit_log` (ai, khi nào, SV nào, lý do).
- **Thi**: bắt buộc khi vào thi; `face_recheck_count` 0–5 lần quét lại ngẫu nhiên trong giờ thi (mặc định 0); thất bại chỉ gắn cờ + báo GV, **không** đá khỏi bài.
- **GV (chỉ chủ lớp; ADMIN không có quyền)**: (a) xem danh sách SV *Chưa đăng ký / Đã đăng ký / Đang được miễn*; (b) danh sách `FACE_MISSING/FACE_FAILED` của buổi/đề kèm điểm số + nút **đặt trạng thái thủ công** (lý do bắt buộc); (c) **Reset ảnh** — xoá ảnh + vector (`DELETED`), lần sau SV đăng ký lại như buổi đầu; (d) **Miễn quét** — phạm vi `UNTIL_REMOVED | SESSION | EXAM` (**mặc định `SESSION`/`EXAM` theo ngữ cảnh GV đang mở; `UNTIL_REMOVED` do GV chọn khi cần** — chốt 2026-10-27, A36), lý do bắt buộc, hạn tuỳ chọn, có nút **Bỏ miễn**; (e) duyệt thiết bị mới (§7.4; chỉ khi `cross-session-enforce=true` hoặc SV đang miễn quét). Mọi thao tác phá huỷ có hộp thoại xác nhận (§3.10) và ghi `audit_log` (§3.11), có tác dụng realtime.
- Mẫu theo **giảng viên** (`face_profile` unique `(student_code, teacher_id)`); không dùng chung giữa giảng viên.
- Ngưỡng `app.face.match-threshold`: agent **không tự bịa số**, đặt khởi đầu theo tài liệu mô hình + `[ASSUMPTION]`, hiệu chỉnh ở R11.10 và ghi kết quả thật vào `docs/09`.
- **Đã chốt (2026-10-27)**: không làm thêm màn đồng ý/quy trình pháp lý riêng cho dữ liệu khuôn mặt vì ảnh không ai xem được; cơ chế xoá duy nhất là **Reset ảnh** của GV.

### 7.7 Rate limit & khoá luỹ tiến (R2.4)
- Bộ đếm in-memory (`ConcurrentHashMap`, dọn định kỳ, không thêm thư viện) theo **`clientIp`** (từ `ClientIpResolver`) và theo **`code`/token**.
- Áp cho `public/join/resolve`, `check-in`, `join`, `public/results`; ngưỡng: `app.rate-limit.public-per-minute` (mặc định 10) và `app.rate-limit.join-fail-per-minute` (nhập sai mã/định danh; T6: 11 lần sai/phút → 429).
- Vượt ngưỡng → **429** + `Retry-After`; khoá luỹ tiến **1 → 3 → 5 → 10 phút** (cùng kiểu khoá đăng nhập §4.2, nhưng giữ ở 10 phút). Đăng nhập đúng/hết khoá thì reset đếm.
- Qua tunnel phải lấy IP thật từ `CF-Connecting-IP` (chỉ tin khi nguồn là loopback) — nếu không mọi SV đều là `127.0.0.1` và cả lớp bị khoá cùng lúc (`docs/09` §6).
- `public/results`: nếu `lookupCode` ít hơn ~40 bit entropy thì tăng độ dài (R5.4).

### 7.8 Lưu nháp & đồng bộ đáp án (R6)
- Mọi thay đổi đáp án: ghi **local ngay** (essay throttle ~300 ms) rồi gửi server; lỗi mạng/5xx/503/408/429 → thử lại backoff 1→2→4… ≤ 15 s; 4xx khác không thử lại.
- Mỗi PUT mang `clientSeq` (đơn điệu **theo từng câu**); server chỉ ghi khi `seq` mới lớn hơn `client_seq` hiện có; bản cũ đến muộn → 200 `stale:true`.
- Vào lại: gộp draft local chưa `synced` với dữ liệu server theo `seq` (bản local mới hơn → gửi lại).
- Nộp bài: flush ≤ 10 s; vẫn còn draft chưa đồng bộ → cho nộp kèm **toàn bộ đáp án trong body** (`answers[]` + `seq`), server upsert rồi chấm trong **cùng transaction** (có khoá attempt).
- `attemptToken`, `deviceId`, MSSV, họ tên lưu `localStorage` khoá `qae:attempt:{examId}`; hết hạn `expiresAt + 10 phút`; xoá khi đã nộp.

### 7.9 Thứ tự ưu tiên khi nhiều tín hiệu cùng xuất hiện `[ASSUMPTION A23]`
Phụ lục nói `FACE_MISSING/FACE_FAILED/NEW_DEVICE` "xử lý như `PENDING`" nhưng chưa nêu khi gộp với kết quả GPS. Đề xuất để agent dùng thống nhất:
1. Tính `status` từ **GPS + giờ** (§7.2) như thường lệ.
2. Nếu kết quả là `PRESENT/LATE` **và** (`face_status ∈ {FACE_MISSING, FACE_FAILED}` hoặc (thiết bị `NEW_DEVICE` chưa duyệt khi `cross-session-enforce=true`, hoặc SV đang miễn quét mà đổi thiết bị)) → hạ thành **`PENDING`** (cờ/nhãn giữ nguyên để GV thấy lý do).
3. Nếu kết quả đã là `PENDING` hoặc `UNEXCUSED` (do GPS) → giữ nguyên `status`, **vẫn ghi** `face_status` / cờ để hiển thị.
4. `FACE_EXEMPT` và `ENROLLED/OK` không đổi `status`. Cờ luôn **cộng dồn**; không bao giờ bị ghi đè khi nâng cấp.
5. Nhãn hiển thị/xuất: nếu `PENDING` do mặt → "Thiếu quét khuôn mặt" / "Khuôn mặt không khớp"; do GPS → "Chờ xác nhận vị trí".

### 7.10 B7 — Lịch sử thiết bị & khuôn mặt để rà soát trước khi chốt (chủ dự án yêu cầu 2026-10-27; diễn giải A38)
Mục đích: GV xem xét trước *Chốt buổi* và theo dõi suốt học phần. **Chỉ để xem — không tự đổi trạng thái điểm danh** (đổi thủ công vẫn qua `audit_log`).
- **Nội dung mỗi (SV, buổi)**: giờ điểm danh · trạng thái · **thông tin máy** (`device_label` kiểu "iPhone · Safari", loại phone/tablet/desktop, cờ `NEW_DEVICE` = "Thiết bị đã thay đổi so với lần đầu", `DEVICE_DUP`, `DEVICE_CONFLICT`) · **kết quả khuôn mặt**: **Khớp** (`OK`) · **Không khớp** (`FACE_FAILED`) · Thiếu quét (`FACE_MISSING`) · Miễn quét (`FACE_EXEMPT`) · Đăng ký lần đầu (`ENROLLED`), kèm **điểm số** và số lần thử trong buổi (từ `face_check`). **Không bao giờ có ảnh/vector.**
- **Tăng dần theo buổi**: ma trận SV × buổi; thêm cột khi GV tạo buổi mới; dừng khi đủ `course_section.total_sessions` (A1) hoặc lớp học phần chuyển *Đã hoàn thành*. Buổi chưa diễn ra hiển thị "—".
- **Chỉ xuất hiện ở màn Rà soát**: (1) tab "Lịch sử" trong màn buổi khi `OPEN/REVIEW` (trước *Chốt*); (2) màn "Rà soát học phần". **Không** có trong file xuất (Excel/PDF/Word), **không** cho SV, **không** cho ADMIN/MANAGER (403).
- **Tóm tắt mỗi SV** (chỉ là số đếm để GV chú ý): số lần đổi thiết bị, số lần Không khớp, số buổi Thiếu quét.
- **Sau khi lớp hoàn thành**: dữ liệu giữ nguyên, màn chỉ đọc `[ASSUMPTION A38]`. Reset ảnh / Miễn quét **không xoá** lịch sử kết quả; mốc của chúng hiện từ `audit_log`.
- **Phạm vi**: điểm danh. Thi chưa có ma trận lịch sử (bảng giám sát phòng thi vẫn hiện cờ thiết bị/mặt như cũ).

### 7.11 Không có SV vãng lai (D22)
Không tồn tại khái niệm SV vãng lai ở điểm danh, thi, báo cáo, xuất, UI hay DB. **Cổng kiểm (R1.8)**: `backend/src`, `frontend/src`, `tools` không còn `isGuest|is_guest|allowUnlisted|allow_unlisted|vãng lai|guest` (ngoại lệ: `SchemaPatch`; `SQL-NOTES.md`/`CHANGELOG.md` giữ làm lịch sử). Cờ `NOT_IN_ROSTER` **không** phải vãng lai: nó đánh dấu bản ghi của SV bị xoá khỏi danh sách *sau khi* đã điểm danh (R1.5, banner `ROSTER_CHANGED`).
