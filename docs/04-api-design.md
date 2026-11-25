# 04 — Thiết kế API

Prefix `/api/v1`. JSON UTF-8. Thời gian ISO-8601 (`2026-10-24T08:30:00.000+07:00`). Phân trang `?page=0&size=20&sort=...` → `{items, page, size, total}`.

## 1. Quy ước chung
**Lỗi** (mọi endpoint): `{ "timestamp", "status", "code", "message", "fieldErrors":[{"field","message"}] }`
Mã: `VALIDATION_ERROR` · `UNAUTHORIZED` · `FORBIDDEN` · `NOT_FOUND` · `CONFLICT` · `STATE_INVALID` · `TOKEN_INVALID` · `SESSION_CLOSED` · `EXAM_NOT_OPEN` · `EXAM_BANNED` · `ALREADY_SUBMITTED` · `DEVICE_MISMATCH` · `MUST_CHANGE_PASSWORD` · `ACCOUNT_TEMP_LOCKED` · `ACCOUNT_LOCKED` · `RATE_LIMITED`.
> Mã đang có trong code (`ErrorCode`) nhưng chưa liệt kê ở trên: `EXAM_LATE_ENTRY` (403) · `ENTRY_DENIED` (403) · `TIME_UP` (400) · `INTERNAL_ERROR` (500). **Đợt R thêm**: `IDENTITY_MISMATCH` (422) · `JOIN_CODE_INVALID` (404) · `SERVER_BUSY` (503) · `FACE_BUSY` (503) · `FACE_UNAVAILABLE` (503) · `DEVICE_NOT_ALLOWED` (403) — xem §10.1.

**Xác thực**
- ADMIN/TEACHER: `Authorization: Bearer <jwt>` (hết hạn 8 h).
- SV: `X-Attempt-Token: <opaque>` (cấp khi `join`/`check-in`), chỉ dùng cho `/public/**` có `me`.
- Endpoint `/public/**` không cần JWT, có rate-limit.

## 2. Auth & Admin
| Method | Path | Quyền | Ghi chú |
|---|---|---|---|
| POST | `/auth/login` | — | `{username,password}` → `{token,user,mustChangePassword}`; lỗi: 401 chung · 423 `ACCOUNT_TEMP_LOCKED` `{retryAfterSeconds}` · 403 `ACCOUNT_LOCKED` |
| GET | `/auth/me` | any | |
| POST | `/auth/change-password` | any | `{oldPassword,newPassword}`; xoá cờ `must_change_password` |
| GET/POST | `/admin/users` | ADMIN | tìm kiếm `q`, lọc `role,status`; trả `status`, `lockedUntil`, `lockLevel` |
| PUT | `/admin/users/{id}` | ADMIN | họ tên, email, khoa |
| PATCH | `/admin/users/{id}/role` | ADMIN | `{role}`; không tự hạ quyền mình |
| PATCH | `/admin/users/{id}/status` | ADMIN | khoá thủ công `{status:"LOCKED"}` (hoặc `ACTIVE`) |
| POST | `/admin/users/{id}/unlock` | ADMIN | mở khoá: `ACTIVE` + xoá khoá tạm |
| POST | `/admin/users/{id}/reset-password` | ADMIN | trả mật khẩu tạm 1 lần; đặt `must_change_password=1` |
| PUT | `/admin/users/{id}/faculty` | ADMIN | `{facultyId}` gán khoa cho GV hoặc Manager |
| GET/POST | `/admin/faculties` | ADMIN | GET `?q&page&size` trả khoa + `classCount,subjectCount,userCount`; POST `{code,name}` |
| PUT/DELETE | `/admin/faculties/{id}` | ADMIN | sửa `{code,name}`; xoá bị chặn (409) nếu còn lớp/môn/tài khoản |
| GET | `/admin/activity-log` | ADMIN | `?userId&action&entityType&role&from&to&page&size` xem nhật ký hoạt động |
| GET | `/admin/activity-log/login-history` | ADMIN | `?userId&from&to&page&size` xem lịch sử đăng nhập |


## 3. Danh mục (TEACHER)
CRUD chuẩn `GET list(+q,page) · GET {id} · POST · PUT {id} · DELETE {id}` cho:
`/faculties` · `/classes` · `/subjects` · `/students` · `/course-sections`
Bổ sung:
| Method | Path | Ghi chú |
|---|---|---|
| GET | `/classes` | TEACHER | `?facultyId&q&term&subjectId&page&size`; `term`/`subjectId` chỉ giữ lớp mà GV có lớp học phần khớp |
| GET | `/classes/filter-options` | TEACHER | `?facultyId&term&subjectId` → `{terms[],subjects[]}` còn hợp lệ |
| GET | `/subjects/filter-options` | TEACHER | `?facultyId&credits` → `{faculties[],credits[]}` còn hợp lệ (S10) |
| GET | `/students` | TEACHER | `?q&classId&term&subjectId&cohort&page&size` |
| GET | `/students/filter-options` | TEACHER | `?classId&term&subjectId&cohort` → `{terms[],subjects[],classes[],cohorts[]}` còn hợp lệ (S12) |
| GET/POST/DELETE | `/teaching-faculties` | TEACHER | quản lý các khoa đang dạy bổ sung của GV (P11.4) |
| GET/POST/DELETE | `/classes/{id}/students` | thêm/xoá SV vào lớp |
| POST | `/classes/{id}/students/import` | multipart xlsx (cột: MSSV, Họ tên, Khóa) → `{created,updated,errors[]}` |
| GET | `/course-sections/{id}/attendance-summary` | bảng chuyên cần + màu + `examBanned` |
| PUT/DELETE | `/course-sections/{id}/ban-override/{studentId}` | `[AGENT-ADDED]` `{reason}` |

## 4. Điểm danh (TEACHER)
| Method | Path | Ghi chú |
|---|---|---|
| GET | `/attendance/sessions` | lọc `?courseSectionId&subjectId&term&cohort&classId&sessionNo&status` |
| GET | `/attendance/sessions/filter-options` | lọc đa chiều 5 tiêu chí **Môn học ↔ Học kỳ ↔ Khóa ↔ Lớp ↔ Buổi** (2026-11-15) |
| POST | `/attendance/sessions` | `{courseSectionId,sessionNo,title,lateAfter,geoRequired,geoLat,geoLng,geoRadiusM}` |
| GET/PUT/DELETE | `/attendance/sessions/{id}` | DELETE = xoá mềm |
| POST | `/attendance/sessions/{id}/open` | `{geoRadiusM?,geoLat?,geoLng?,roomLabel?,allowManualCode?,qrRotateSeconds?,desktopPolicy?}` → `{qrToken,joinCode,joinUrl}` |
| PUT | `/attendance/sessions/{id}/location` | `{geoRadiusM,geoLat?,geoLng?}` — đổi khi `DRAFT`/`OPEN`, áp dụng cho các lần quét sau |
| GET | `/attendance/sessions/{id}/qr` | `{joinUrl,joinCode,validUntil,warnings[]}` (1 URL HTTPS sạch duy nhất); PNG: `?format=png&size=600` |
| POST | `/attendance/sessions/{id}/complete` | OPEN→REVIEW |
| POST | `/attendance/sessions/{id}/reopen` | REVIEW→OPEN |
| POST | `/attendance/sessions/{id}/finalize` | REVIEW→FINALIZED; 409 `STATE_INVALID` + `pendingRecordIds[]` nếu còn ô trống (`PENDING`) |
| POST | `/attendance/sessions/{id}/unlock` | `{reason}` FINALIZED→REVIEW |
| GET | `/attendance/sessions/{id}/records` | + `status` filter |
| POST | `/attendance/sessions/{id}/records` | thêm tay `{studentCode,fullName,status,note}` (bắt buộc thuộc roster) |
| POST | `/attendance/sessions/{id}/records/batch-resolve` | `[NEW-019]` duyệt hàng loạt bản ghi `PENDING` 1-Click kèm lý do & `audit_log` |
| PUT | `/attendance/records/{id}` | sửa `status`, `note`, `fullName` |
| DELETE | `/attendance/records/{id}` | |
| GET | `/attendance/sessions/{id}/export?format=xlsx\|pdf\|docx` | stream file |
| GET | `/course-sections/{id}/attendance-summary/export?format=…` | bảng tổng hợp |

**Public (SV)**
| Method | Path | Ghi chú |
|---|---|---|
| GET | `/public/attendance/{qrToken}` | `{courseName,className,sessionNo,title,status,geoRequired,geoRadiusM,serverNow}` *(code hiện tại; không còn `allowUnlisted` vì đã bỏ SV vãng lai — Đợt R mở rộng ở §10.2)* |
| POST | `/public/attendance/{qrToken}/check-in` | `{studentCode,fullName?,deviceId,lat?,lng?,accuracyM?}` → `{status,checkedInAt,fullName,locationStatus,distanceM?,warning?}`; `status`∈`PRESENT\|LATE\|UNEXCUSED\|PENDING`, `locationStatus`∈`OK\|OUT_OF_RANGE\|MISSING\|INACCURATE` (luôn 200, không lỗi khi thiếu GPS) |
| GET | `/public/time` | `{serverNow}` |

> **Đợt R**: các hàng `check-in` (§4) và `join` (§6) được **ghi đè** bởi §10.2–§10.3 (bắt buộc `fullName`, thêm `checkInTicket`/`captureNonce`/`faceFrames`/`deviceProfile`, đổi lỗi `IDENTITY_MISMATCH`).

## 5. Bài thi (TEACHER)
| Method | Path | Ghi chú |
|---|---|---|
| GET/POST | `/exams` | lọc `courseSectionId,status,q` |
| GET/PUT/DELETE | `/exams/{id}` | DELETE = xoá mềm |
| PUT | `/exams/{id}/location` | `{geoRequired,geoLat,geoLng,geoRadiusM}` (mặc định lấy từ lớp học phần); publish bắt buộc có toạ độ nếu `geoRequired` |
| GET/POST | `/exams/{id}/questions` | GET luôn trả đầy đủ `isCorrect` và `referenceAnswer` (`forceIncludeAnswers=true`) cho GV chủ đề thi; POST lưu mảng câu hỏi, kiểm tra tuần tự Câu 1→N (câu `ESSAY` không bắt buộc đáp án) |
| PUT/DELETE | `/exams/{id}/questions/{qid}` | chỉ khi DRAFT |
| PUT | `/exams/{id}/questions/reorder` | `[qid,...]` |
| POST | `/exams/{id}/questions/import` | multipart xlsx `[AGENT-ADDED NEW-010]` — trả về danh sách câu hỏi kèm đầy đủ `isCorrect` |
| GET | `/exams/{id}/preview` | xem trước đề kiểu SV (ẩn đáp án nếu `answersHidden=true`), không tạo lượt thi `[AGENT-ADDED NEW-011]` |
| POST | `/exams/{id}/answers/reveal` | endpoint tương thích cũ có ghi `audit_log` *(UI `ExamEditor` hiện đã hiển thị trực tiếp đáp án cho GV)* |
| POST | `/exams/{id}/publish` · `/unpublish` | publish nhận `{geoRadiusM?}` (5–500); sinh/xoá token+code |
| GET | `/exams/{id}/qr` | PNG hoặc `{joinUrl,joinCode}` |
| POST | `/exams/{id}/start` · `/end` · `/extend` | `/extend` `{minutes}` gia hạn cả bài, đẩy `TIME_SYNC` `[AGENT-ADDED]` |
| GET | `/exams/{id}/lobby` | danh sách SV đã vào |
| GET | `/exams/{id}/monitor` | snapshot: attempts + đếm + sự kiện gần nhất |
| POST | `/exams/{id}/monitor/hold/approve-all` | `[NEW-021]` duyệt tất cả thí sinh đang `HOLD` vào thi 1-Click |
| GET | `/exams/{id}/attempts/{aid}/events` | timeline vi phạm |
| POST | `/exams/{id}/attempts/{aid}/warn` | `{message}` |
| POST | `/exams/{id}/attempts/{aid}/force-submit` | |
| POST | `/exams/{id}/force-submit-all` | |
| POST | `/exams/{id}/attempts/{aid}/extend` | `{minutes}` `[AGENT-ADDED]` |
| POST | `/exams/{id}/attempts/{aid}/reset` | cho vào lại & dọn sự kiện/tin nhắn cũ `[AGENT-ADDED]` |
| POST | `/exams/{id}/attempts/{aid}/allow-entry` | SV `HOLD` → `JOINED` (`geo_override=1`, audit) |
| POST | `/exams/{id}/attempts/{aid}/deny-entry` | SV `HOLD` → `DENIED` |
| GET | `/exams/{id}/grading` | danh sách lượt + trạng thái chấm |
| GET | `/exams/{id}/attempts/{aid}` | chi tiết bài làm (đáp án SV + đúng/sai) |
| PUT | `/exams/{id}/attempts/{aid}/answers/{qid}/grade` | `{score,comment}` (hỗ trợ cả tự luận và can thiệp điểm trắc nghiệm `OVERRIDE_MCQ_SCORE`) |
| POST | `/exams/{id}/regrade-mcq` | chấm lại hàng loạt câu trắc nghiệm tự động (S8) |
| PUT | `/exams/{id}/attempts/{aid}/score` | `{totalScore,reason}` sửa điểm tổng |
| POST | `/exams/{id}/finalize` · `/unlock` `{reason}` | `finalize`: nếu đề đang `RUNNING` và `IN_PROGRESS=0`, controller tự động gọi `endExam` trước rồi khoá điểm sang `FINALIZED` |
| POST | `/exams/{id}/release-results` | công bố kết quả (`resultsReleased=true` → trạng thái *Đã hoàn thành*) `[AGENT-ADDED]` |
| GET | `/exams/{id}/review-history` | lịch sử rà soát Thiết bị & Khuôn mặt của đề thi (B7/R12) |
| GET | `/exams/{id}/export?format=xlsx\|pdf\|docx` | |
| GET | `/exams/history` | `facultyId,classId,subjectId,from,to,q` → cây hoặc phẳng (`?view=tree\|flat`) |
| GET | `/attendance/history` | tương tự |
| GET | `/dashboard/summary` | số liệu Dashboard `[AGENT-ADDED]` |

## 6. Thi — phía SV (`/public`)
| Method | Path | Header | Ghi chú |
|---|---|---|---|
| GET | `/public/exams/{joinToken}` | — | `{title,type,durationMinutes,status,requireFullscreen,rules,serverNow}` |
| POST | `/public/exams/{joinToken}/join` | — | `{studentCode,fullName?,deviceId,lat?,lng?,accuracyM?}` → `{attemptToken,attempt{status:JOINED\|HOLD,geoFlag?}}` hoặc lỗi `EXAM_BANNED`… |
| GET | `/public/attempts/me` | token | trạng thái; `HOLD`/`DENIED` → chỉ trả trạng thái + lý do, **không có đề**; `IN_PROGRESS` → đề đã xáo, đáp án đã chọn, `expiresAt`, `serverNow` |
| POST | `/public/attempts/me/location` | token | `{lat,lng,accuracyM}` — SV `HOLD` thử lại; đạt → `JOINED` (push `ENTRY_APPROVED`) |
| PUT | `/public/attempts/me/answers/{questionId}` | token | `{selectedOptionIds[]}` hoặc `{essayText}`; idempotent; autosave |
| POST | `/public/attempts/me/submit` | token | → MCQ: `{score,maxScore,...}` hoặc `{submitted:true}` |
| POST | `/public/attempts/me/events` | token | `[{type,clientTs,meta}]` (batch ≤ 20) |
| POST | `/public/attempts/me/heartbeat` | token | mỗi 5 s |
| POST | `/public/attempts/me/ack-message/{messageId}` | token | SV bấm "Đã hiểu" |
| GET | `/public/results?studentCode&lookupCode` | — | `lookupCode` = mã biên nhận hiện lúc nộp; chỉ khi `results_released` (GV chốt + công bố) |

**DTO câu hỏi cho SV** (không bao giờ có `isCorrect`, `referenceAnswer`):
```json
{ "id": 12, "kind": "SINGLE", "content": "…", "points": 1.0,
  "options": [ {"id": 31, "content": "…"}, … ],   // đã xáo theo option_order
  "selectedOptionIds": [31], "essayText": null }
```

## 7. WebSocket (STOMP over SockJS, endpoint `/ws`)
- CONNECT header: `Authorization: Bearer …` (GV) hoặc `X-Attempt-Token` (SV). Interceptor gắn `Principal`: `teacher:{id}` / `attempt:{id}`.
- SUBSCRIBE được kiểm quyền (GV chỉ kênh tài nguyên của mình; SV chỉ `/user/queue/*` và `/topic/exam/{examId}/state`).
- Envelope: `{ "type": "…", "ts": "ISO", "data": {…} }`.

| Kênh | Hướng | Sự kiện (`type`) | Người nhận |
|---|---|---|---|
| `/topic/attendance/{sessionId}` | server→GV | `RECORD_CREATED` `RECORD_UPDATED` `RECORD_DELETED` `SESSION_STATE` `COUNTERS` (gồm số **ngoài phạm vi**) | GV chủ buổi |
| `/topic/exam/{examId}/lobby` | server→GV | `STUDENT_JOINED` `STUDENT_HOLD` `STUDENT_LEFT` | GV |
| `/topic/exam/{examId}/monitor` | server→GV | `ATTEMPT_UPDATED` (progress, online) `VIOLATION` `SUBMITTED` `COUNTERS` | GV |
| `/topic/exam/{examId}/state` | server→SV+GV | `EXAM_STARTED` `EXAM_ENDED` `TIME_SYNC` | tất cả |
| `/user/queue/exam` | server→1 SV | `WARNING` `FORCE_SUBMIT` `TIME_EXTENDED` `RESET` `ENTRY_APPROVED` `ENTRY_DENIED` | SV đó |
| `/topic/entities/{entity}` | server→GV/Admin | `CREATED` `UPDATED` `DELETED` (id + DTO) cho danh mục/tài khoản | đã đăng nhập |
| `/app/exam/heartbeat` | SV→server | (tuỳ chọn thay REST heartbeat) | |

**Đồng bộ bù**: khi reconnect, client gọi lại REST snapshot (`/monitor`, `/records`, `/attempts/me`) rồi tiếp tục nhận event; không dựa vào event bị lỡ.
**Giới hạn tần suất**: `ATTEMPT_UPDATED` gộp (throttle 500 ms/attempt) để tránh bão tin khi 150 SV gõ bài.

## 8. Thống kê & Báo cáo Giảng viên (TEACHER)
| Method | Path | Quyền | Ghi chú |
|---|---|---|---|
| GET | `/reports/attendance-summary` | TEACHER | `?courseSectionId` danh sách SV, cấm thi, đủ ĐK, điểm CC |
| GET | `/reports/exam-results` | TEACHER | `?courseSectionId&examId` điểm từng SV, phổ điểm, max/min |
| GET | `/reports/class-average` | TEACHER | `?courseSectionId` điểm trung bình lớp |
| GET | `/reports/export` | TEACHER | `?type=attendance-ban\|exam-results\|class-average&format=xlsx\|pdf\|docx&courseSectionId=&examId=` xuất báo cáo R5/R6 |

## 9. Quản lý Khoa (MANAGER)
| Method | Path | Quyền | Ghi chú |
|---|---|---|---|
| GET | `/manager/dashboard` | MANAGER | 4 thẻ thống kê khoa (GV, lớp, SV, học phần) |
| GET | `/manager/classes` | MANAGER | danh sách lớp dạy của khoa (+ số SV) |
| GET | `/manager/classes/{id}/students` | MANAGER | danh sách SV trong lớp của khoa |
| GET | `/manager/attendance-summary` | MANAGER | `?classId&courseSectionId` chuyên cần khoa |
| GET | `/manager/ban-list` | MANAGER | `?courseSectionId` SV cấm thi / được thi |
| GET | `/manager/exam-results` | MANAGER | `?courseSectionId&examId` điểm thi các lớp HP |
| GET | `/manager/charts/attendance-rate` | MANAGER | dữ liệu biểu đồ tròn tỷ lệ điểm danh |
| GET | `/manager/charts/ban-distribution` | MANAGER | dữ liệu biểu đồ tròn/cột cấm thi |
| GET | `/manager/charts/grade-distribution` | MANAGER | `?examId` dữ liệu biểu đồ cột phân bố điểm |
| GET | `/manager/export` | MANAGER | `?type=...&format=...` xuất báo cáo tổng hợp của khoa |

---

## 10. Đợt R — Hợp đồng API đang vận hành thực tế (`COMPLETED` — cập nhật 2026-11-25)
> Nguồn: `AGENT_PROMPT_PHU_LUC_R.md`; luật ở `02` §7; DB ở `03` §5; task ở `08` Phase R. Khi code thực tế khác tài liệu → **code là sự thật, sửa lại đây** (`AGENT_PROMPT` §6). Các mục `[A…]` là giả định của agent (`ARCHITECTURE.md` §7). Quy ước chung không đổi: lỗi dạng `ApiError` (`{timestamp,status,code,message,fieldErrors,extra}`); `X-Attempt-Token` cho SV; không bao giờ trả đáp án đúng / ảnh / vector khuôn mặt.

### 10.1 Mã lỗi & tiêu đề mới
| Mã | HTTP | Khi nào | Ghi chú |
|---|---|---|---|
| `IDENTITY_MISMATCH` | **422** `[A21]` | MSSV/họ tên không khớp danh sách (B1) | **Cùng** thông báo "Thông tin không khớp danh sách lớp", cùng hình dạng body cho mọi nguyên nhân; không `fieldErrors`; không tạo bản ghi |
| `JOIN_CODE_INVALID` | 404 | `resolve` mã sai / đã đóng / `allow_manual_code=0` | một thông báo chung, không phân biệt 3 nguyên nhân |
| `TOKEN_INVALID` (mở rộng) | 401 | QR xoay hết hạn / giả / ticket hết hạn | `extra.reason` ∈ `QR_ROTATED` \| `FORGED` \| `TICKET_EXPIRED` \| `NONCE_USED` — UI hiện "QR đã đổi, hãy quét lại" |
| `RATE_LIMITED` | 429 | vượt ngưỡng theo IP/mã | header `Retry-After: <giây>` + `extra.retryAfterSeconds`; khoá luỹ tiến 1/3/5/10 phút |
| `SERVER_BUSY` | **503** `[A21]` | hết lượt `TxRetry` (deadlock/khoá) | `Retry-After: 1`; client **tự thử lại** (outbox/điểm danh) |
| `FACE_BUSY` | 503 | vượt `app.face.max-concurrency` | `Retry-After`; UI "đang xử lý…" rồi tự thử lại. **Chưa ghi bản ghi nào** |
| `FACE_UNAVAILABLE` | 503 | chỉ dành cho API GV/`face-recheck` khi `face-service` tắt | **Điểm danh/join KHÔNG trả lỗi này**: vẫn nhận và ghi `FACE_MISSING` |
| `DEVICE_NOT_ALLOWED` | 403 | `desktop_policy=BLOCK` và `device_class=desktop` | "Vui lòng dùng điện thoại để điểm danh/vào thi" |
| `DEVICE_MISMATCH` (mở rộng) | 403 (thi) / 409 (điểm danh `[A32]`) | cùng MSSV, `deviceId` khác | thi: `extra.canRequestUnlock=true`. **[D20]** Ở thi chỉ trả khi SV đang được miễn quét mặt (`FACE_EXEMPT`) đổi thiết bị giữa giờ thi; còn SV thường vào lại được sau B1 + quét mặt lại (`resumed:true`, cờ `NEW_DEVICE`). Bản 409 của điểm danh là trường hợp **trong cùng buổi** (A32) |

**Idempotent** (B2): gửi lặp check-in/join cùng (buổi/đề, MSSV, `deviceId`) → **200** trả bản ghi hiện có (`idempotent:true`), **không 500**, không tạo bản ghi thứ hai, không ghi đè `flags`.

### 10.2 Public — vào phòng & điểm danh
| Method | Path | Ghi chú |
|---|---|---|
| POST | `/public/join/resolve` | `{code}` → `{kind: ATTENDANCE\|EXAM, token, title, subject, className, roomLabel, status}`; `token` = token của slice **hiện tại** (điểm danh xoay) hoặc `join_token` (thi). Rate limit theo IP **và** theo `code`. 404 `JOIN_CODE_INVALID` |
| (SPA) | `/join`, `/j/{code}`, `/diag` | route frontend, không phải API (`SpaWebMvcConfig` phải fallback) |
| GET | `/public/health` | `{status:"UP"}` — **không** lộ DB/phiên bản nội bộ; dùng cho `run-tunnel` chờ khởi động |
| GET | `/public/diagnostics` | `{serverTime, scheme, clientIp, secure, publicBaseUrl, version}` (`clientIp` từ `ClientIpResolver`) |
| GET | `/public/attendance/{token}` | mở rộng: `+ roomLabel, qrRotateSeconds, desktopPolicy, geoMaxAccuracyM, faceRequired, faceServiceState (AVAILABLE\|UNAVAILABLE\|DISABLED), checkInTicket, captureNonce`. Token xoay hết hạn → 401 `TOKEN_INVALID` |
| POST | `/public/attendance/{token}/check-in` | **ghi đè**. Body: `{studentCode, fullName (bắt buộc), deviceId, lat?, lng?, accuracyM?, deviceProfile{os,formFactor,browser,inAppBrowser,isSecureContext,hasGeolocation,hasCamera,fullscreenSupported}, checkInTicket, captureNonce, faceFrames[] (base64 JPEG, ~3 khung)}`. Trả 200: `{status, checkedInAt, studentCode, fullName, locationStatus, distanceM?, warning?, flags[], faceStatus?, faceMessage?, idempotent}`; `status` ∈ `PRESENT\|LATE\|UNEXCUSED\|PENDING`; `locationStatus` ∈ `OK\|OUT_OF_RANGE_NEAR\|OUT_OF_RANGE\|MISSING\|INACCURATE`. Lỗi: 422 `IDENTITY_MISMATCH`, 401 `TOKEN_INVALID`, 403 `DEVICE_NOT_ALLOWED`, 409 `DEVICE_MISMATCH`, 429, 503 `FACE_BUSY`/`SERVER_BUSY` |

**Thứ tự xử lý phía server** (A16): rate limit → token/ticket/nonce → **B1** → thiết bị/`desktop_policy` → GPS → **mặt** → ghi **một lần**. Thiếu GPS/mặt **không** là lỗi HTTP (ghi `PENDING` + cờ). Hạ cấp `PRESENT/LATE → PENDING` khi `FACE_MISSING/FACE_FAILED` hoặc khi SV đang miễn quét (`FACE_EXEMPT`) đổi thiết bị (`NEW_DEVICE`, D20/A35).

Phản hồi `faceStatus`: `OK` \| `ENROLLED` \| `FACE_MISSING` \| `FACE_FAILED` \| `FACE_EXEMPT` (`null` khi `app.face.enabled=false`); `faceMessage` là câu tiếng Việt cố định — **không bao giờ** kèm ảnh/điểm số cho SV.

### 10.3 Public — thi
| Method | Path | Ghi chú |
|---|---|---|
| GET | `/public/exams/{joinToken}` | mở rộng: `+ roomLabel, desktopPolicy, faceRequired, faceServiceState, captureNonce`; `requireFullscreen` **hiệu lực** do client bỏ qua trên thiết bị không hỗ trợ (R3.4) |
| POST | `/public/exams/{joinToken}/join` | **ghi đè**. Body như check-in (`fullName` bắt buộc, `deviceProfile`, `captureNonce`, `faceFrames[]`). Trả: `{attemptToken, attempt{status: JOINED\|HOLD\|IN_PROGRESS\|SUBMITTED, geoFlag?, faceStatus?, flags[]}, resumed}`. `resumed=true` = vào lại (B5): cấp **token mới**, vô hiệu token cũ, **bỏ qua** `late_join_minutes`. **[D20]** Khác thiết bị/URL: vẫn `resumed=true`, `flags` có `NEW_DEVICE`, yêu cầu `faceFrames[]` (thiếu/không khớp → `HOLD`); riêng SV đang `FACE_EXEMPT` đổi thiết bị → 403 `DEVICE_MISMATCH`. Lỗi: 422 `IDENTITY_MISMATCH`, 403 `EXAM_BANNED`/`DEVICE_MISMATCH` (`extra.canRequestUnlock`)/`DEVICE_NOT_ALLOWED`, 400 `EXAM_LATE_ENTRY` (chỉ lượt mới) |
| POST | `/public/attempts/me/device-unlock-request` | token cũ không còn → **không dùng `X-Attempt-Token`**: body `{joinToken, studentCode, fullName, deviceId}`; rate limit; trả **202** (không lộ lượt có tồn tại). WS `DEVICE_UNLOCK_REQUESTED` tới GV `[NEW-018]` |
| PUT | `/public/attempts/me/answers/{questionId}` | body thêm `clientSeq` (đơn điệu theo từng câu). Trả `{saved:true, stale:boolean, serverSeq}`; `seq ≤ client_seq` hiện có → 200 `stale:true` (không ghi). 400 nếu `questionId` không thuộc lượt / option không thuộc câu / `essayText` > `app.exam.essay-max-chars`; 409 `ALREADY_SUBMITTED`; 503 `SERVER_BUSY` |
| POST | `/public/attempts/me/submit` | body tùy chọn `{answers:[{questionId, selectedOptionIds?, essayText?, seq}]}` (R6.6): upsert + chấm trong **cùng tx**; idempotent |
| POST | `/public/attempts/me/face-recheck` | `{faceFrames[]}` (nonce = chính `attemptToken`); trả `{faceStatus}`; thất bại **chỉ** gắn cờ + báo GV, không đá khỏi bài. 503 `FACE_BUSY`/`FACE_UNAVAILABLE` |
| GET | `/public/attempts/me` | mở rộng: `+ serverNow` (đã có), `faceRecheck{pending:boolean}`, `answers[].seq` (để gộp draft, R6.5) |
| GET | `/public/results?studentCode&lookupCode` | **có rate limit** (R2.4); `lookupCode` đủ entropy (R5.4) |

### 10.4 Giảng viên — cấu hình phòng, QR, thống kê GPS
| Method | Path | Ghi chú |
|---|---|---|
| POST | `/attendance/sessions/{id}/open` | mở rộng body: `+ roomLabel?, allowManualCode?, qrRotateSeconds?, desktopPolicy?`; trả `{qrToken, joinCode, joinUrl, roomLabel, qrRotateSeconds, validUntil?, warnings[]}`. Cấp `active_join_code` (va chạm PK → sinh lại) |
| PUT | `/attendance/sessions/{id}/join-settings` | `{roomLabel, allowManualCode, qrRotateSeconds, desktopPolicy}` — đổi khi `DRAFT`/`OPEN`, áp cho lần quét sau |
| PUT | `/exams/{id}/join-settings` | `{roomLabel, allowManualCode, desktopPolicy, faceRecheckCount (0–5)}` |
| GET | `/attendance/sessions/{id}/qr` | mở rộng: `{token, joinUrl, joinCode, roomLabel, qrRotateSeconds, validUntil, serverNow, publicBaseUrl, warnings[]}`; GV poll tại `validUntil`. `warnings` có `QR_BASE_URL_LOCALHOST` → UI chặn nút hiện QR (trừ khi `app.public.allow-localhost-qr=true`). PNG: `?format=png&size=600` vẫn giữ |
| GET | `/exams/{id}/qr` | tương tự (không xoay: `qrRotateSeconds` không có) |
| GET | `/attendance/sessions/{id}/geo-stats`, `/exams/{id}/geo-stats` | `{radiusM, maxAccuracyM, counts{OK,OUT_OF_RANGE_NEAR,OUT_OF_RANGE,MISSING,INACCURATE}, accuracyHistogram[], distanceHistogram[], suggestedRadiusM?}` — `suggestedRadiusM` chỉ **gợi ý**, không tự đổi (R7.11) |
| POST | `/exams/{id}/attempts/{aid}/unlock-device` | GV chấp nhận yêu cầu đổi thiết bị: đặt lại `device_id`, ghi `audit_log` |

### 10.5 Giảng viên — thiết bị & khuôn mặt (không có endpoint ảnh/vector)
| Method | Path | Ghi chú |
|---|---|---|
| GET | `/face/status` | `{enabled, serviceState: AVAILABLE\|UNAVAILABLE\|DISABLED, modelVersion?}` — banner cảnh báo cho GV |
| GET | `/face/students?courseSectionId` | `[{studentCode, fullName, enrollment: NOT_ENROLLED\|ENROLLED\|EXEMPT, exemption?{scope,expiresAt}}]` |
| GET | `/face/issues?sessionId\|examId` | `[{kind, refId, studentCode, fullName, faceStatus, faceScore, flags[], handled}]` (`FACE_MISSING`/`FACE_FAILED`). `handled` = GV đã đặt thủ công (`source=MANUAL` hoặc `geo_override`) `[A30]` |
| POST | `/face/issues/{kind}/{refId}/resolve` | `{decision: PRESENT\|LATE\|EXCUSED\|UNEXCUSED (điểm danh) \| ALLOW\|DENY (thi), reason}` — lý do **bắt buộc**; `audit_log`; WS realtime |
| POST | `/face/students/{studentCode}/reset` | `{reason}` — **Reset ảnh** (xoá ảnh + vector, `DELETED`); lần sau SV đăng ký lại. Hiện hộp thoại xác nhận ở UI |
| GET/POST | `/face/exemptions` | tạo miễn quét theo `(studentCode, courseSectionId)` với `scope` (`TODAY \| SEMESTER`) và `reason` bắt buộc |
| DELETE | `/face/exemptions/{id}` | **Bỏ miễn** |
| GET | `/face/review/course-sections/{courseSectionId}` | ma trận lịch sử rà soát Thiết bị & Khuôn mặt theo các buổi điểm danh của lớp học phần (B7/R12; chỉ đọc nếu lớp `COMPLETED`) |
| GET | `/face/review/exams/{examId}` | lịch sử rà soát Thiết bị & Khuôn mặt của bài thi (gồm cả `EXAM_RECHECK`) |
| GET | `/face/review/students/{studentCode}` | lịch sử rà soát tổng hợp Điểm danh + Các bài thi của một sinh viên |

- Quyền: **chỉ TEACHER sở hữu lớp học phần** (`assertOwner`); **ADMIN và MANAGER bị 403** (MANAGER chỉ đọc thống kê khoa, không đụng dữ liệu khuôn mặt). Test T18 quét tự động mọi `@RestController`/DTO: không trường nào chứa ảnh/vector/embedding.
- Mọi thao tác phá huỷ (reset, miễn, bỏ miễn, resolve) có hộp thoại xác nhận ở UI (§3.10) và `audit_log` (ai, khi nào, SV nào, lý do — §3.11).

### 10.6 WebSocket — sự kiện mới
| Kênh | `type` mới | Người nhận |
|---|---|---|
| `/topic/attendance/{sessionId}` | `DEVICE_ALERT {studentCode, kind: DEVICE_DUP\|DEVICE_CONFLICT\|NEW_DEVICE}` · `FACE_ALERT {recordId, faceStatus, faceScore}` · `ROSTER_CHANGED {studentCode}` · `COUNTERS` (thêm `outOfRangeNear`, `faceIssues`) | GV chủ buổi |
| `/topic/exam/{examId}/monitor` | `DEVICE_UNLOCK_REQUESTED {attemptId, studentCode}` · `DEVICE_ALERT` · `FACE_ALERT` · `NETWORK {attemptId, offlineSeconds}` (INFO, không tính vi phạm) | GV |
| `/user/queue/exam` | `FACE_RECHECK_REQUEST {dueInSeconds}` · `DEVICE_UNLOCKED` | SV đó |
| `/topic/teacher/{teacherId}/face` | `PROFILE_ENROLLED` · `PROFILE_RESET` · `EXEMPTION_CREATED` · `EXEMPTION_REMOVED` · `ISSUE_RESOLVED` (§3.2: UI cập nhật ngay, không reload) | GV chủ lớp |

**Kết nối qua tunnel (R7.5)**: URL tương đối `/ws`; STOMP heartbeat ≤ 25 s mỗi chiều (cần `TaskScheduler` cho simple broker); reconnect có jitter; **sau reconnect gọi lại REST snapshot** (REST là nguồn sự thật, không dựa vào event bị lỡ). **Hiện trạng**: `CONNECT` thiếu/sai token vẫn được kết nối (principal `null`) và chưa kiểm quyền `SUBSCRIBE` — **hoãn tới R9.4**, xem `05` §8.

### 10.7 Header & mã trả về cần thống nhất
| Tình huống | Header | Client phải |
|---|---|---|
| 429 | `Retry-After` | hiện đếm ngược, không tự thử lại dồn |
| 503 `SERVER_BUSY`/`FACE_BUSY` | `Retry-After` | tự thử lại (outbox backoff 1→2→4… ≤ 15 s) |
| 409 `CONFLICT` do `@Version` | — | đọc lại dữ liệu rồi thử lại 1 lần |
| `/api/**` | `Cache-Control: no-store` | — |
| Mọi API | phản hồi < 30 s (proxy cắt ~100 s) | — |

## 11. Đợt S — Danh mục mã lỗi và thông điệp hiển thị (S6)

Cấu trúc `ApiError` chuẩn phản hồi khi có lỗi:
```json
{
  "timestamp": "2026-10-29T18:30:00.000",
  "status": 500,
  "code": "DATABASE_ERROR",
  "message": "Lỗi xử lý nộp bài thi trong cơ sở dữ liệu",
  "errorId": "a1b2c3d4",
  "hint": "Vui lòng bấm Thử lại hoặc sao chép mã lỗi kèm mã vết (a1b2c3d4) báo cho Giám thị / Quản trị viên để kiểm tra.",
  "path": "/api/v1/attempts/me/submit"
}
```

### Bảng danh mục mã lỗi và thông điệp hiển thị

| Mã lỗi (`code`) | HTTP | Thông điệp Sinh viên thấy | Thông điệp Giảng viên thấy | Gợi ý xử lý (`hint`) |
|---|---|---|---|---|
| `VALIDATION_ERROR` | 400 | Dữ liệu không hợp lệ | Dữ liệu gửi lên không đúng định dạng hoặc thiếu trường | Kiểm tra lại các ô nhập liệu |
| `UNAUTHORIZED` | 401 | Chưa xác thực hoặc phiên đã hết hạn | Phiên làm việc đã hết hạn | Đăng nhập lại để tiếp tục |
| `FORBIDDEN` | 403 | Không có quyền thực hiện thao tác này | Tài khoản không có quyền trên tài nguyên | Liên hệ Quản trị viên hoặc Giám thị |
| `NOT_FOUND` | 404 | Không tìm thấy phòng hoặc tài nguyên | Không tìm thấy bản ghi yêu cầu | Kiểm tra lại mã phòng hoặc đường dẫn |
| `CONFLICT` | 409 | Dữ liệu vừa được cập nhật bởi thao tác khác | Xung đột cập nhật dữ liệu đồng thời | Làm mới trang để lấy dữ liệu mới nhất |
| `STATE_INVALID` | 409 | Trạng thái bài thi/buổi điểm danh không hợp lệ | Trạng thái bản ghi không cho phép thực hiện thao tác | Tải lại trang để kiểm tra trạng thái mới nhất |
| `EXAM_NOT_OPEN` | 400 | Bài thi chưa mở hoặc đã kết thúc | Bài thi không ở trạng thái RUNNING | Chờ giảng viên bấm Bắt đầu bài thi |
| `EXAM_BANNED` | 403 | Sinh viên bị cấm thi | Sinh viên vượt ngưỡng vắng quy định | Liên hệ giảng viên phụ trách môn học |
| `EXAM_LATE_ENTRY` | 403 | Đã hết thời gian cho phép vào thi muộn | Thí sinh vào sau thời hạn cho phép | Giám thị có thể gia hạn hoặc can thiệp nếu cần |
| `ENTRY_DENIED` | 403 | Yêu cầu vào phòng thi đã bị từ chối | Giảng viên đã từ chối lượt thi này | Hỏi trực tiếp Giám thị tại phòng thi |
| `TIME_UP` | 400 | Thời gian làm bài đã kết thúc | Bài thi đã hết hạn làm bài | Hệ thống đang tự động thu bài |
| `IDENTITY_MISMATCH`| 422 | Thông tin không khớp danh sách lớp | MSSV hoặc họ tên không trùng khớp | Nhập chính xác Họ tên và MSSV theo danh sách |
| `JOIN_CODE_INVALID`| 404 | Mã không đúng hoặc phòng đã đóng | Mã tham gia 6 số không hợp lệ | Kiểm tra lại mã số trên bảng/máy chiếu |
| `DEVICE_NOT_ALLOWED`| 403 | Buổi này yêu cầu dùng điện thoại | Chính sách phòng thi không cho phép Desktop | Chuyển sang dùng trình duyệt trên điện thoại |
| `RATE_LIMITED` | 429 | Thao tác quá nhanh, vui lòng thử lại sau | Yêu cầu vượt ngưỡng tần suất (Rate limit) | Đợi vài giây rồi thực hiện lại |
| `DATABASE_ERROR` | 500 | Lỗi thao tác cơ sở dữ liệu trên máy chủ | Lỗi DB/Transaction/Deadlock tại endpoint | Sao chép mã lỗi kèm mã vết (Error ID) gửi Giám thị |
| `SERVER_BUSY` | 503 | Hệ thống đang bận, đang tự thử lại... | Cơ sở dữ liệu đang có tranh chấp khóa | Hệ thống tự động thử lại sau 1 giây |
| `INTERNAL_ERROR` | 500 | Đã xảy ra lỗi nội bộ trên máy chủ | Ngoại lệ chưa kiểm soát trên backend | Báo cho Quản trị viên kèm mã vết (Error ID) |


