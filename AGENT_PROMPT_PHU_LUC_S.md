# AGENT_PROMPT_PHU_LUC_S — Đợt S: sửa lỗi thi/điểm danh qua điện thoại + chấm điểm + danh mục (Khóa K)

> Nguồn chuẩn cho Đợt S. Đọc theo thứ tự: `ARCHITECTURE.md` → `AGENT_PROMPT_PHU_LUC_R.md` → `docs/02` (§ thi, chấm điểm), `docs/04` (API), `docs/05` (bảo mật thi) → file này. Mâu thuẫn: **file này + ARCHITECTURE thắng** (cùng quy tắc A40); logic cũ sai thì ghi đè và xoá, không giữ tương thích ngược.
> Ngày lập: 2026-10-29. Nguồn: rà trực tiếp code trong `qr-attend-exam.zip` + danh sách lỗi của chủ dự án.

## 0. Quy tắc làm việc (bắt buộc)
1. **Code là sự thật.** Mỗi task: đọc code thật → tái hiện lỗi (S0) → sửa → viết test → mới ghi "xong". Mục "ĐÃ XÁC MINH" bên dưới là điều tôi đã đọc ra từ code; mục "GIẢ THUYẾT" phải được bạn xác minh/bác bỏ bằng log hoặc test trước khi sửa theo hướng đó.
2. Giữ nguyên các quyết định đã chốt: **R9 vẫn khoá** (không đụng JWT secret/CORS/WS authz), MULTIPLE chấm **tất cả-hoặc-không** (A6), mỗi bài thi **một loại** MCQ hoặc ESSAY (A5), không SV vãng lai, không duyệt thiết bị (D20).
3. SQL: sửa **tại chỗ** `database/schema.sql` + `sample-data.sql` (không đánh số file mới); DB cũ thì thêm vào `SchemaPatch` — **mỗi patch một `try/catch` riêng**. Chủ dự án tự chạy SQL tay; ghi rõ lệnh cần chạy vào `SQL-NOTES.md`.
4. Sau **mỗi** task: cập nhật `ARCHITECTURE.md` (tại chỗ, ngắn) + `CHANGELOG.md` (1–2 dòng). Tính năng tự thêm: gắn `[AGENT-ADDED]` + dòng `NEW-023…` ở §6.
5. Cuối đợt: build FE vào `backend/src/main/resources/static`, chạy `run-local.bat check` + `mvn test`, và báo lại kết quả thật (không báo "pass" nếu chưa chạy).
6. Thông báo lỗi cho người dùng phải **cụ thể: lỗi gì – vì sao – làm gì tiếp** (xem S6). Cấm thêm thông báo kiểu "Đã xảy ra lỗi, vui lòng liên hệ quản trị viên" không kèm mã lỗi.

## 1. Kết quả rà soát code (đọc trước khi làm)

| # | Triệu chứng chủ dự án | Phát hiện | Mức chắc chắn |
|---|---|---|---|
| 1 | Sao chép mã biên nhận không được | `ExamPublicFlow.vue:943` gọi `navigator.clipboard.writeText` không `await`/`try`; API này **chỉ chạy ở secure context** (HTTPS/localhost) → trên link `http://IP:8088` ném lỗi. Cùng lỗi ở `QrCard.vue:103`, `ExamRoom.vue:963`, `ExamList.vue:809` | ĐÃ XÁC MINH |
| 2 | Mở bài thi ra số/IP, không phải https | `ExamRoom.vue:610`: `joinUrl = window.location.origin + '/e/' + joinToken` → lấy **origin trình duyệt GV**, bỏ qua base URL do server tính. Server (`AppProperties.resolvePublicBaseUrl`) khi GV mở bằng `localhost` sẽ rơi xuống `http://<IP LAN>:8088`. `run-tunnel.bat/.sh` chỉ chạy `cloudflared` (không dùng profile `tunnel`, không bắt URL, **không ghi `runtime/public-url.txt`** như docs/§14 mô tả) và lời nhắc ghi `APP_PUBLIC_BASE_URL` trong khi `application.properties` đọc `PUBLIC_BASE_URL` → **sai tên biến** | ĐÃ XÁC MINH |
| 3 | Phòng thi không báo realtime khi SV lỗi | `ExamMonitoringService.logEvents`: WS `VIOLATION` chỉ phát trong nhánh sự kiện tính vi phạm; sự kiện mềm/INFO/lỗi client không phát, và phát ngay trong `@Transactional` (chưa AFTER_COMMIT). Lỗi phía SV (nộp thất bại, camera, GPS) **không được gửi lên server** nên GV không thể thấy | ĐÃ XÁC MINH (phần phát) · GIẢ THUYẾT (WS qua tunnel có rớt — cần log) |
| 4 | Reload bị tính vi phạm | `ExamMonitoringService.HARD_VIOLATIONS` chứa `PAGE_RELOAD`; `useExamGuard.ts:~338` phát `PAGE_RELOAD` (severity WARN) khi `sessionStorage.qr_exam_in_progress==='1'`; `ExamRoom.vue:923` cũng liệt kê nó là vi phạm cứng | ĐÃ XÁC MINH |
| 5 | SV lỗi nộp bài | `ExamPublicFlow.vue:924 doSubmit` **`clearInterval` đồng hồ + heartbeat TRƯỚC khi nộp**, lỗi chỉ hiện toast `err.message` rồi thôi → SV kẹt ở màn thi, không timer, không nút thử lại. Ngoài ra `ExamAttemptService.submitExam/saveAnswer` gọi `doSubmitExamTransactional`/`doSaveAnswerTransactional` (`protected @Transactional`) bằng `this` trong lambda `TxRetry` → **self-invocation, proxy không áp** ⇒ khoá `FOR UPDATE` (R4) và tính nguyên tử khi chấm **không có hiệu lực thật**. Axios timeout 15 s cho request nộp | **ĐÃ XÁC NHẬN** — S0 xác nhận: lỗi 500 `TransactionRequiredException` ở L460 (autosave) và L550 (nộp thủ công) |
| 6 | Thông báo lỗi mơ hồ | `GlobalExceptionHandler.handleGenericException` trả cố định "Đã xảy ra lỗi trên máy chủ, vui lòng liên hệ quản trị viên"; không có `errorId`; FE nhiều chỗ chỉ `ElMessage.error(err.message \|\| '…')` | ĐÃ XÁC MINH |
| 7 | Ép nộp không có thông báo/chuyển trang | `ExamPublicFlow.vue:567`: nhận `FORCE_SUBMIT` chỉ `ElMessage.error` rồi gọi `doSubmit` ngay, không modal, không bắt xác nhận. Nếu WS không tới (tunnel/SockJS) thì SV không biết gì cho tới khi reload. Dự phòng polling (A31) chỉ là công tắc, chưa mặc định | ĐÃ XÁC MINH |
| 8a | Chấm MCQ "đúng hết", GV không sửa được | Logic chấm trong `submitExamInternal` (SINGLE so khớp 1 id, MULTIPLE so tập) **đọc ra là đúng** ⇒ nguyên nhân thật chưa xác định. Màn `ExamGrading.vue` chỉ có ô chấm cho **ESSAY**; câu MCQ chỉ hiển thị, **không có điều khiển sửa** | ĐÃ XÁC MINH (UI GV không sửa được — nằm trong S8) · **CHƯA XÁC NHẬN** (phần chấm sai — chỉ kiểm lại sau khi S5 sửa xong và DB có đáp án thật) |
| 8b | Bên quản lý thấy 0 điểm | `ManagerService.getExamResults`: `score = totalScore != null ? totalScore : 0` cho **mọi** lượt (`findByExamId`, không lọc `status`), nên bài chưa nộp/chưa chấm/chưa có `totalScore` đều hiện **0** và xếp loại theo 0. GV thì xem `mcqScore` ở màn khác ⇒ hai nơi **hai nguồn điểm khác nhau** | ĐÃ XÁC MINH |
| 9 | Lớp dạy bố cục xa nhau | `Classes.vue`: cột "Tên lớp" (min 220), "Khoa" (min 200), "Học kỳ" (min 200) + cột Hành động `width=380 fixed=right` ⇒ tràn ngang ở màn nhỏ | ĐÃ XÁC MINH |
| 10 | Môn học thiếu lọc | `Subjects.vue` chỉ có `filter-bar` cũ, chưa dùng `useFacetFilters`; changelog P11.1 từng **bỏ** lọc khoa — nay cần lập lại (Khoa – Tín chỉ) | ĐÃ XÁC MINH |
| 11 | Thêm Khóa (K) | Bảng `student` **chưa có** cột khóa; `Students.vue` lọc theo lớp ↔ học kỳ ↔ môn | ĐÃ XÁC MINH |
| 12 | Lịch sử: cây → bảng thì trống | `HistoryView.vue`: `viewMode` đổi nhưng **không có `@change`/`watch`** ⇒ `loadData()` không chạy, `examFlatData`/`attendanceFlatData` còn rỗng cho tới khi bấm "Làm mới". Mẫu lỗi này có thể lặp ở màn khác (xem S13) | ĐÃ XÁC MINH |

## 2. Danh sách task

### S0 — Chẩn đoán trước khi sửa ✅ ĐÃ HOÀN THÀNH (2026-10-29)

> **S0 đã chốt.** Agent không cần chẩn đoán lại. Bằng chứng thật từ DB và log đã được ghi đầy đủ.

#### Bằng chứng

- Bảng `attempt_answer` **rỗng**. Bảng `attempt_question` có 3 dòng — đề đã được xáo cho SV nhưng đáp án chưa bao giờ được lưu.
- Bảng `exam_attempt` có 2 lượt của SV 20231243, đều `SUBMITTED`, `submit_reason = FORCED_BY_TEACHER`, `answered_count = 0`, `mcq_score = total_score = 0.00`.
- Log backend: mọi request lưu đáp án (PUT) và nộp thủ công (POST) đều lỗi **HTTP 500** với `TransactionRequiredException: Query requires transaction be in progress`. Lỗi nằm ở `findByIdForUpdate`, tại `ExamAttemptService.java:460` (autosave) và `:550` (nộp thủ công), được gọi qua `TxRetry.execute`.

#### Nguyên nhân gốc (đã xác nhận)

`saveAnswer` và `submitExam` gọi các hàm `protected @Transactional` bằng `this` trong lambda `TxRetry`. Spring không áp transaction vào lệnh gọi nội bộ (self-invocation), nên `findByIdForUpdate` (khoá `PESSIMISTIC_WRITE`) ném lỗi. Hệ quả:

- Mọi lần lưu đáp án đều lỗi → không có đáp án nào vào DB.
- Nộp thủ công cũng lỗi 500 → SV bị kẹt ở màn thi.
- Chỉ ép nộp (`forceSubmitStudent` có `@Transactional`) và hết giờ (`TransactionTemplate`) chạy được, nhưng thu về bài trống.
- Điểm 0 ở màn quản lý là đúng với dữ liệu hiện có, không phải lỗi hiển thị riêng.

Lỗi tương tự còn ở `doJoinExamTransactional` (dòng 116/120) và `AttendanceCheckInService.doCheckInTransactional` (dòng 90/94).

#### Cập nhật mục 1

- Mục #5 (SV lỗi nộp bài): đổi từ "GIẢ THUYẾT" thành **ĐÃ XÁC NHẬN**. Nguyên nhân gồm hai phần: thiếu transaction ở backend VÀ `doSubmit` dừng timer trước khi nộp ở frontend.
- Mục #8a (chấm MCQ sai): **chưa xác nhận**. Chỉ kiểm lại sau khi S5 sửa xong và DB có đáp án thật. Phần "GV không sửa được trắc nghiệm" vẫn đúng và vẫn nằm trong S8.

#### Dữ liệu cũ

Hai lượt thi cũ (id 1 và 2) không còn đáp án nên không cứu được. Ghi vào `SQL-NOTES.md` rằng cần xoá hoặc cho SV thi lại. **Agent không tự chạy lệnh xoá.**

### S1 — Link/QR luôn là HTTPS thật (camera + GPS trên điện thoại)
- **Một nguồn sự thật**: mọi `joinUrl` (điểm danh, thi, QR, nút sao chép, trình chiếu) lấy từ API server (`/attendance/sessions/{id}/qr`, `/exams/{id}/qr`) — **cấm** tự ghép bằng `window.location.origin` (`ExamRoom.vue:610`; rà toàn FE bằng grep `location.origin`).
- `resolvePublicBaseUrl` ưu tiên: `PUBLIC_BASE_URL` (env) → **`runtime/public-url.txt`** (đọc mỗi lần, cache ngắn) → `X-Forwarded-*` → LAN. Nếu kết quả là `http://` **không phải localhost** ⇒ thêm `warnings:["INSECURE_HTTP"]`; nếu là localhost ⇒ `QR_BASE_URL_LOCALHOST` (đã có).
- FE: khi có warning, **chặn nút "Hiện QR cho sinh viên"** + banner đỏ nói rõ: "Đường dẫn đang là `http://…` nên điện thoại không mở được camera/GPS. Hãy chạy `run-tunnel` và dùng địa chỉ `https://…trycloudflare.com`." (có công tắc cho dev). Hiển thị **link đầy đủ** cạnh mã 6 số (hiện mã số đang được hiển thị nổi bật hơn link).
- Sửa `run-tunnel.bat/.sh/.ps1`: khởi động backend profile `tunnel`, chạy `cloudflared`, **bắt URL `https://*.trycloudflare.com` từ output**, ghi `runtime/public-url.txt`, in URL thật to; đổi lời nhắc về đúng tên biến `PUBLIC_BASE_URL`. Không bịa lệnh cài `cloudflared` (đã có `docs/10`).
- Nghiệm thu: mở trang GV bằng `localhost` và bằng LAN IP, **cả hai** đều cho link `https://…trycloudflare.com/e/…`; điện thoại 4G quét QR → camera + GPS xin quyền bình thường (giống trang `/diag`); `/diag` hiển thị `secure=true`.

### S2 — Sao chép hoạt động ở mọi ngữ cảnh
- Tạo `utils/clipboard.ts`: `copyText(text): Promise<{ok:boolean; method}>` — thứ tự `navigator.clipboard` (chỉ khi `window.isSecureContext`) → fallback `textarea` + `document.execCommand('copy')` → nếu vẫn lỗi trả `ok:false`.
- Thay cả 4 chỗ (§1 #1). Chỉ báo "Đã sao chép" khi `ok===true`; ngược lại mở hộp văn bản **đã bôi đen sẵn** (`user-select: all`) kèm hướng dẫn "Nhấn giữ để sao chép". Mã biên nhận hiển thị trong ô chọn-được.
- Nghiệm thu: sao chép được trên Chrome Android qua `https`, và qua `http://IP` (fallback) — hoặc hiện hộp bôi đen.

### S3 — Phòng thi báo realtime mọi sự kiện + lỗi phía SV
- Server: mọi `exam_event` (kể cả mềm/INFO/`NETWORK`) phát `EVENT` lên `/topic/exam/{id}/monitor` (payload gồm `type, severity, counted, meta, serverTs`); vi phạm tính điểm phát thêm `VIOLATION`. Phát bằng `@TransactionalEventListener(AFTER_COMMIT)` (đúng R4.8), không phát trong transaction.
- Mới: `POST /public/attempts/me/client-error` (attempt token, rate-limit) để SV báo lỗi (`SUBMIT_FAILED`, `AUTOSAVE_FAILED`, `CAMERA_DENIED`, `GPS_FAILED`, `WS_DISCONNECTED`…) → lưu `exam_event` (`counted=0`, severity WARN/ERROR, meta = mã lỗi + thông điệp kỹ thuật ngắn) → hiển thị cho GV. Không gửi nội dung bài làm.
- FE `ExamRoom.vue`: nhật ký hoạt động nhận `EVENT` và cập nhật **ngay** (không reload), có toast cho mức ERROR; sau mỗi lần WS reconnect gọi lại REST snapshot (resync). Bật **polling dự phòng 3 s mặc định** khi WS không kết nối được sau 5 s (A31 nâng từ "công tắc" thành tự động dự phòng; ghi vào ARCHITECTURE A41).
- Nghiệm thu: SV tắt mạng/nộp lỗi/từ chối camera ⇒ GV thấy dòng mới + toast ≤ 2 s, không cần reload; test tích hợp: `EVENT` được publish sau commit.

### S4 — Reload không phải vi phạm; chỉ tính rời trang / chuyển tab
- Backend: bỏ `PAGE_RELOAD` khỏi `HARD_VIOLATIONS`; vẫn ghi sự kiện nhưng `counted=false`, severity `INFO`, nhãn "Tải lại trang" (không cộng `violation_count`, không cảnh báo SV, không tự nộp vì ngưỡng).
- Frontend (`useExamGuard.ts`): không phát `PAGE_RELOAD` dạng cảnh báo. **Cẩn thận**: khi reload, trình duyệt có thể bắn `visibilitychange→hidden`/`blur` ngay trước khi huỷ trang ⇒ đặt cờ `sessionStorage.qr_exam_unloading=1` ở `pagehide`, bỏ qua `TAB_HIDDEN/WINDOW_BLUR` phát sinh trong lúc trang đang đóng, và xoá cờ khi trang nạp lại. Phân biệt bằng `performance.getEntriesByType('navigation')[0].type === 'reload'`. **Tuyệt đối không dùng `unload` hay `beforeunload` trong code mới** (tránh cảnh báo F12 `Permissions policy violation: unload is not allowed`).
- Cập nhật `ExamRoom.vue:923` (bỏ khỏi danh sách vi phạm), `docs/02` + `ARCHITECTURE` A8 (`PAGE_RELOAD` không còn tính).
- Nghiệm thu (test): F5 ×3 ⇒ `violation_count=0`; chuyển tab/thoát trang (visibility hidden không do pagehide) ⇒ +1.

### S5 — Nộp bài không bao giờ "kẹt" + sửa transaction thật (S5-backend làm đầu tiên, bắt buộc)
- **S5-backend (làm đầu tiên)**:
  - Tách bean `ExamAttemptTxService` có method `public @Transactional`, hoặc dùng `TransactionTemplate`, cho `doJoinExam`, `doSaveAnswer`, `doSubmitExam` và `AttendanceCheckInService.doCheckIn`.
  - **Giữ `TxRetry` làm vòng bọc bên ngoài transaction**: Retry phải chạy lại **cả transaction** khi gặp deadlock, không retry bên trong transaction.
  - Rà toàn backend mọi chỗ `@Transactional` gọi qua `this`, kể cả `getAttemptInfo`, `endExam` và `ExamAttemptScheduler` (chỗ gọi trực tiếp `submitExamInternal` ở `ExamAttemptScheduler:48` và `ExamAttemptService:~818` phải chạy trong transaction).
  - Xác nhận khoá `exam → attempt → answer` thực sự có tác dụng bằng 4 test bắt buộc + 1 lần chạy tay (xem §3).
- **S5-frontend (làm ngay sau S5-backend)**:
  - FE `doSubmit`: **không** dừng timer/heartbeat/outbox trước khi nộp thành công. Lỗi ⇒ modal không đóng được bằng ESC/click ngoài, có **Thử lại** (tự thử lại theo backoff 2-4-8 s, tối đa N lần, nộp **idempotent** kèm toàn bộ đáp án như hiện tại), hiện đúng nguyên nhân (S6) + mã lỗi + nút sao chép mã lỗi; khi hết thời gian server tự nộp thì chuyển sang màn "đã nộp". Timeout riêng cho submit (≥ 60 s). Báo lỗi lên GV bằng S3.
- Nghiệm thu: chạy đủ 4 test bắt buộc (dán output thật) + chạy tay kiểm tra `attempt_answer` có dữ liệu trước khi nộp; ngắt mạng khi nộp rồi bật lại ⇒ nộp được không cần reload; lỗi DB giữa chừng ⇒ rollback sạch, không để trạng thái nửa vời (`SUBMITTED` nhưng chưa có điểm).

### S6 — Thông báo lỗi chi tiết và đúng
- `ApiError` thêm `errorId` (UUID ngắn, cũng ghi vào log cùng stack trace), `hint` (việc nên làm) và `path`. Bổ sung ánh xạ trong `GlobalExceptionHandler`: `TransactionRequired/Persistence/DataAccess` ⇒ 500 kèm `errorId` và thông điệp theo **hành động** ("Không lưu được bài làm vào cơ sở dữ liệu. Mã lỗi E-7F3A. Bài của bạn vẫn còn trên máy, hãy bấm Thử lại."), `HttpMessageNotReadable` ⇒ 400, `MaxUploadSizeExceeded` ⇒ 413, v.v. Rà `ErrorCode` + `AppException` message: không câu nào chung chung.
- FE: một hàm `describeError(err, ctx)` (`utils/error.ts`) phân biệt: mất mạng / timeout / 401-403 / 404 / 409 / 422 / 429 (kèm `Retry-After`) / 5xx (kèm `errorId`); `api/client.ts` giữ nguyên `status, code, errorId, hint`. Thay mọi `err.message || '…'`.
- Danh mục thông điệp theo `ErrorCode` đặt ở `docs/04` (bảng "mã → câu thông báo SV / GV").
- Nghiệm thu: không còn chuỗi "vui lòng liên hệ quản trị viên" mà thiếu `errorId`; mỗi lỗi nêu **nguyên nhân + cách xử lý**.

### S7 — Ép nộp: thông báo trực tiếp, bấm đồng ý tự sang "đã nộp"
- Mọi nguyên nhân kết thúc cưỡng bức (`FORCED_BY_TEACHER`, `VIOLATION_LIMIT`, `EXAM_ENDED`, `TIME_UP`) ⇒ **modal chặn** (không đóng bằng ESC/nền): nêu lý do cụ thể, giờ, ai thao tác ("Giảng viên đã thu bài của bạn lúc 09:41"). Nút **Đồng ý** ⇒ gọi nộp idempotent (hoặc đọc kết quả nếu server đã nộp) rồi `currentStep='done'` **tự động**, không cần reload.
- **Không phụ thuộc WS**: heartbeat trả `status`; nếu `status !== 'IN_PROGRESS'` thì hiện đúng modal đó (kể cả khi SV vừa mất mạng rồi có lại, hoặc reload ⇒ `fetchAttempt` thấy `SUBMITTED` ⇒ modal rồi màn done).
- Server: `sendForceSubmit` phát sau commit; ép nộp hàng loạt không để một bài lỗi làm hỏng bài khác (đã có `REQUIRES_NEW` — kiểm chứng).
- Nghiệm thu: GV bấm Ép nộp khi SV (a) online, (b) WS rớt, (c) đang offline rồi online lại ⇒ cả 3 trường hợp SV thấy modal và vào màn "đã nộp" sau khi bấm Đồng ý.

### S8 — Chấm điểm: MCQ tự chốt kết quả, GV chỉ Chốt; tự luận mới cần chấm
- **Quy tắc**: bài MCQ — điểm tính ngay khi nộp (`grading_status=GRADED`, có `mcq_score = total_score`), SV thấy điểm nếu `show_score_immediately`. GV **không phải chấm**, chỉ bấm **Chốt điểm** (nút bật ngay khi hết `RUNNING`, không cần mở từng bài). Bài ESSAY — `PENDING` đến khi chấm xong, rồi mới Chốt. Giữ nguyên MULTIPLE tất cả-hoặc-không.
- **Sửa nguyên nhân gốc** sau S0 (đừng vá triệu chứng): đảm bảo `attempt_answer.is_correct/score` + `exam_attempt.mcq_score/total_score` được ghi **trong cùng transaction** với việc đổi sang `SUBMITTED` (S5), cho cả 3 đường nộp.
- **Nguồn điểm duy nhất**: tạo `ScoreResolver` (hoặc view/JPQL dùng chung) — điểm hiển thị = `total_score` **chỉ khi** `status='SUBMITTED'`; ngược lại `null`. Dùng chung cho `ExamGradingService`, `HistoryService`, `DashboardService`, `ReportService`, `ManagerService`, export R3/R4. **Cấm** `null → 0`: hiển thị "—" / "Chưa nộp" / "Chờ chấm tự luận"; thống kê/xếp loại chỉ tính bài `SUBMITTED` + có điểm. Màn quản lý thêm cột trạng thái chấm (`GRADED`/`FINAL`/`PENDING`) và mặc định chỉ liệt kê bài đã nộp.
- **GV sửa được MCQ** khi đề chưa `FINALIZED`: trong `ExamGrading.vue` thêm điều khiển từng câu MCQ (đổi Đúng/Sai hoặc nhập điểm câu, **bắt buộc lý do**, ghi `audit_log`, tự cộng lại `mcq_score/total_score`); nút **"Chấm lại tự động"** (recompute từ đáp án SV) cho 1 bài / cả đề, idempotent, có audit. Kiểm tra lại `overrideTotalScore` đang bị ẩn/vô hiệu với MCQ hay không.
- **Sửa dữ liệu cũ**: endpoint/lệnh một lần `regradeMcq(examId)` chạy cho các đề MCQ đã nộp (kể cả của "Lê Anh Tuấn") — in báo cáo trước/sau, ghi audit.
- Nghiệm thu (test tích hợp bắt buộc): đề 2 câu thang 10, SV đúng 1 sai 1 ⇒ `mcq_score = total_score = 5.00`; màn GV, lịch sử, dashboard, màn quản lý, file xuất **đều ra 5.00**; bài chưa nộp ra "—", không phải 0; GV sửa 1 câu kèm lý do ⇒ điểm cập nhật ở mọi nơi + có dòng audit; ESSAY: Chốt bị chặn tới khi chấm xong.

### S9 — Quản lý lớp dạy: thêm Môn học, bỏ cột Tên lớp, bố cục gọn
- List: bỏ cột "Tên lớp" (giữ trường tên trong form/DB — `[ASSUMPTION]`: chỉ ẩn khỏi bảng, không xoá cột DB), **thêm cột "Môn học"** (DTO thêm `subjects:[{id,code,name}]` lấy từ `course_section` của GV trong lớp đó; nhiều môn ⇒ hiện tag, quá 2 ⇒ "+n"). Gộp **Mã lớp + Khoa** hoặc co `min-width`; cột Hành động đổi `width=380` → nút icon có tooltip + menu "⋯" (≤ 160 px), bỏ `fixed` nếu không cần.
- Nghiệm thu: ở viewport 1280 px và 1024 px **không có thanh cuộn ngang**; đủ các cột Mã lớp, Môn học, Khoa, Học kỳ, Sĩ số, Trạng thái, Hành động.

### S10 — Quản lý môn học: bộ lọc Khoa – Tín chỉ
- Dùng lại `useFacetFilters` như Lớp dạy: ô **Khoa** (chỉ các khoa GV đang dạy) và ô **Tín chỉ** (các giá trị có thật), mỗi ô thu hẹp theo ô còn lại; nút "Xóa bộ lọc". API: `GET /subjects/filter-options` + `GET /subjects?facultyId&credits`. Cập nhật `docs/04`, ARCHITECTURE mục "Lọc đa chiều".

### S11 — Thêm Khóa (K) cho sinh viên
- DB: `student.cohort SMALLINT NULL` (K18 ⇒ 18) — `schema.sql` tại chỗ + `SchemaPatch` (try/catch riêng) + `sample-data.sql`. Entity/DTO/Create/Update/**import Excel** (cột "Khóa", chấp nhận `18` hoặc `K18`) + validate 1–99. Hiển thị `K18`.
- Dữ liệu cũ: **không suy đoán âm thầm** — `[ASSUMPTION]` thêm công cụ "gợi ý khóa từ mã lớp" (regex hai chữ số trong mã lớp như `CNTT18`) dạng *xem trước → GV xác nhận*; chưa có khóa ⇒ nhóm "Chưa có khóa".

### S12 — Lọc sinh viên: Khóa đứng đầu, mới nhất → cũ nhất
- `Students.vue`/`StudentRepository`/`CatalogFilterService`: bộ lọc thứ tự **Khóa → Lớp → Học kỳ → Môn học**, vẫn faceted (mỗi ô tính theo các ô còn lại). Danh sách Khóa sắp **giảm dần** (K19, K18, K17 …, "Chưa có khóa" cuối). Danh sách Lớp trong ô lọc cũng sắp theo khóa giảm dần rồi mã lớp. Sắp xếp mặc định bảng: `cohort DESC NULLS LAST, class code, student_code`. Chọn Khóa ⇒ ô Lớp chỉ còn lớp thuộc khóa đó.

### S13 — Lịch sử: chuyển cây ↔ bảng không được trống
- Sửa gốc: thêm `watch(viewMode, loadData)` (hoặc `@change`) ở `HistoryView.vue`; chống chạy chéo bằng "latest wins" (AbortController/`requestId`); hiển thị skeleton khi `loading` thay vì "trống dữ liệu"; chỉ hiện empty-state khi đã tải xong và thật sự rỗng. Giữ nguyên bộ lọc/tìm kiếm khi đổi chế độ.
- **Rà lỗ hổng cùng loại**: grep mọi `v-model` đổi chế độ/tab/lọc mà dữ liệu nạp phụ thuộc (`viewMode`, `activeTab`, `filterTab`, radio/segment ở `ExamList`, `AttendanceList`, `Reports`, `ManagerAttendance/Bans/Grades/Classes`) và xác nhận mỗi cái có watch/handler nạp lại. Liệt kê kết quả vào CHANGELOG.
- Nghiệm thu: Exams/Attendance × cây/bảng, đổi qua lại ≥ 5 lần liên tiếp ⇒ luôn có dữ liệu, không cần "Làm mới".

## 3. Thứ tự thực hiện
`S5-backend → S5-frontend → S6 → S7 → S4 → S2 → S1 → S3 → S8 → S13 → S11 → S12 → S10 → S9`
(S5-backend **đầu tiên** vì là nguyên nhân gốc; S5 phải xong trước S7/S8 vì cả hai dựa vào transaction nộp bài đúng; S11 trước S12.)

**Agent phải dừng và báo cáo sau mỗi task.** Không được tự chuyển sang task tiếp mà chưa được duyệt.

### Quy tắc thêm (bắt buộc)

1. **Cấm tự xoá dữ liệu cũ.** Agent chỉ ghi chú vào `SQL-NOTES.md`, không chạy `DELETE`.
2. **Không đóng zip khi test chưa pass.** Phải chạy `mvn test` và `run-local.bat check` trước.
3. **Không dùng `unload` hay `beforeunload` trong code mới.** Ở S4 dùng `pagehide`, `visibilitychange` và `performance.getEntriesByType('navigation')`.
4. **Không đụng R9.**

### Test bắt buộc sau S5 (phải dán output thật)

| # | Nội dung | Loại |
|---|---|---|
| T1 | `saveAnswer` rồi `submitExam` thành công; `attempt_answer` có dòng và `answered_count > 0` | Integration |
| T2 | Đề MCQ 2 câu thang 10, SV đúng 1 sai 1: `mcq_score = total_score = 5.00` | Integration |
| T3 | Nộp và autosave chạy song song (`CountDownLatch`): không có đáp án nào được ghi sau chấm | Concurrency |
| T4 | Lỗi DB giữa chừng khi chấm: rollback sạch, không để `SUBMITTED` mà chưa có điểm | Rollback |
| T5 | Chạy lại luồng thật bằng tay: kiểm `attempt_answer` có dữ liệu trước khi nộp, nộp thủ công và dán kết quả `exam_attempt` | Manual |

### Ghi chú thêm

- Cảnh báo F12 `Permissions policy violation: unload is not allowed` chỉ là cảnh báo, không gây lỗi nộp bài.
- Cảnh báo Hibernate về MySQL "5.5.5" (có thể là MariaDB của XAMPP) chưa gây lỗi. Không xử lý trong Đợt S, chỉ ghi vào CHANGELOG.
- Giữ nguyên R9, cùng quy tắc: sửa `schema.sql` tại chỗ, cập nhật `ARCHITECTURE.md` và `CHANGELOG.md` sau mỗi task, và không đóng zip khi chưa chạy `mvn test` cùng `run-local.bat check`.

## 4. Ma trận kiểm thử tối thiểu
| Test | Nội dung |
|---|---|
| T-S1 | `resolvePublicBaseUrl`: env / file `public-url.txt` / header / LAN; cảnh báo `INSECURE_HTTP`; FE chặn QR khi cảnh báo |
| T-S2 | `copyText` fallback (mô phỏng `isSecureContext=false`) |
| T-S3 | `EVENT` publish sau commit; client-error endpoint; polling dự phòng bật khi WS rớt |
| T-S4 | F5 ×3 ⇒ 0 vi phạm; hidden thật ⇒ +1; unload không sinh `TAB_HIDDEN` |
| T-S5 | nộp + autosave song song; lỗi DB giữa chừng; SV thử lại sau mất mạng; scheduler/endExam chạy trong tx |
| T-S6 | mỗi ErrorCode có thông điệp + `errorId`; FE `describeError` đủ nhánh |
| T-S7 | ép nộp: online / WS rớt / offline→online ⇒ modal + sang màn done |
| T-S8 | 1 đúng 1 sai = 5.00 ở mọi màn; "—" thay vì 0; GV sửa MCQ có audit; regrade; ESSAY chặn Chốt |
| T-S9–12 | không tràn ngang ≤ 1280 px; facet Khóa↓; import Excel có cột Khóa; filter môn Khoa–Tín chỉ |
| T-S13 | đổi chế độ lịch sử liên tục luôn có dữ liệu |

## 5. Câu hỏi mở (mặc định đã chọn — chủ dự án sửa nếu sai)
1. S9: "bỏ tên lớp" = chỉ ẩn ở bảng, **giữ** trường trong form/DB. 
2. S11: Khóa lưu dạng số (18), hiển thị "K18"; dữ liệu cũ để trống cho tới khi GV xác nhận gợi ý.
3. S8: nút **Chốt** của đề MCQ bật ngay khi đề hết `RUNNING`, không bắt GV mở từng bài.
4. S3: polling dự phòng 3 s trở thành **mặc định tự bật khi WS rớt** (khác A31 cũ là công tắc tắt).
5. R9 vẫn khoá; Đợt S không thay đổi bất kỳ cấu hình bảo mật nào.

## 6. Đợt S Phase 2 (P1–P5: Khắc phục triệt để các lỗi vận hành thực tế)
- **P1 (GPS)**: Bổ sung nút lấy tọa độ rõ ràng, hiển thị trạng thái và độ chính xác sai số ±Xm; cảnh báo xác nhận khi vào phòng mà chưa có tọa độ.
- **P2 (Tunnel HTTPS)**: Thêm nút dán URL Cloudflare Tunnel trên Card QR; tự động lưu vào `runtime/public-url.txt` và trả về link HTTPS đầy đủ thay vì địa chỉ LAN HTTP.
- **P3 (Cảnh báo Giảng viên)**: Khắc phục lỗi `examId` tĩnh của socket thí sinh; bổ sung cơ chế nhận tin nhắn cảnh báo ngầm qua chu kỳ Heartbeat 5s (kênh đôi song song).
- **P4 (Fetch phản ứng 3s)**: Tự động cập nhật ngầm danh sách thí sinh, vi phạm và điểm danh mỗi 3 giây mà không cần reload trang (F5).
- **P5 (Ép nộp & Biên nhận)**: Heartbeat trả về mã biên nhận thực tế (`lookupCode`), điểm số trắc nghiệm, lý do ép nộp; giao diện thí sinh chuyển thẳng về biên nhận; khắc phục triệt để sao chép mã biên nhận trên di động.
- **Dữ liệu mẫu**: Tài khoản giảng viên `gv01` / mật khẩu `123456`, sinh viên `Lê Anh Tuấn` (MSSV `20231243`, email `20231243@eaut.edu.vn`) đã được gán vào lớp và môn học kỳ hiện tại trong cơ sở dữ liệu `sample-data.sql`.

