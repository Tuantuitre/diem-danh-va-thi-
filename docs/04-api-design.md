# 04 — Thiết kế API

Prefix `/api/v1`. JSON UTF-8. Thời gian ISO-8601 (`2026-10-24T08:30:00.000+07:00`). Phân trang `?page=0&size=20&sort=...` → `{items, page, size, total}`.

## 1. Quy ước chung
**Lỗi** (mọi endpoint): `{ "timestamp", "status", "code", "message", "fieldErrors":[{"field","message"}] }`
Mã: `VALIDATION_ERROR` · `UNAUTHORIZED` · `FORBIDDEN` · `NOT_FOUND` · `CONFLICT` · `STATE_INVALID` · `TOKEN_INVALID` · `SESSION_CLOSED` · `EXAM_NOT_OPEN` · `EXAM_BANNED` · `ALREADY_SUBMITTED` · `DEVICE_MISMATCH` · `MUST_CHANGE_PASSWORD` · `ACCOUNT_TEMP_LOCKED` · `ACCOUNT_LOCKED` · `RATE_LIMITED`.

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
| GET | `/students` | TEACHER | `?q&classId&term&subjectId&page&size` |
| GET | `/students/filter-options` | TEACHER | `?classId&term&subjectId` → `{terms[],subjects[],classes[]}` còn hợp lệ |
| GET/POST/DELETE | `/classes/{id}/students` | thêm/xoá SV vào lớp |
| POST | `/classes/{id}/students/import` | multipart xlsx (cột: MSSV, Họ tên) → `{created,updated,errors[]}` |
| GET | `/course-sections/{id}/attendance-summary` | bảng chuyên cần + màu + `examBanned` |
| PUT/DELETE | `/course-sections/{id}/ban-override/{studentId}` | `[AGENT-ADDED]` `{reason}` |
| PUT | `/course-sections/{id}/location` | `{geoLat,geoLng,geoRadiusM}` lưu vị trí lớp học mặc định |

## 4. Điểm danh (TEACHER)
| Method | Path | Ghi chú |
|---|---|---|
| GET | `/attendance/sessions?courseSectionId&status` | |
| POST | `/attendance/sessions` | `{courseSectionId,sessionNo,title,lateAfter,allowUnlisted,geoRequired,geoLat,geoLng,geoRadiusM}` (mặc định lấy từ lớp học phần) |
| GET/PUT/DELETE | `/attendance/sessions/{id}` | DELETE = xoá mềm |
| POST | `/attendance/sessions/{id}/open` | `{geoRadiusM?,geoLat?,geoLng?}` — GV chọn bán kính (5–500, mặc định từ lớp học phần) → `{qrToken,joinCode,joinUrl}` |
| PUT | `/attendance/sessions/{id}/location` | `{geoRadiusM,geoLat?,geoLng?}` — đổi khi `DRAFT`/`OPEN`, áp dụng cho các lần quét sau |
| GET | `/attendance/sessions/{id}/qr` | `{joinUrl,joinCode}` (`https://…`); PNG: `?format=png&size=600` |
| POST | `/attendance/sessions/{id}/complete` | OPEN→REVIEW |
| POST | `/attendance/sessions/{id}/reopen` | REVIEW→OPEN |
| POST | `/attendance/sessions/{id}/finalize` | REVIEW→FINALIZED; 409 `STATE_INVALID` + `pendingRecordIds[]` nếu còn ô trống (`PENDING`) |
| POST | `/attendance/sessions/{id}/unlock` | `{reason}` FINALIZED→REVIEW |
| GET | `/attendance/sessions/{id}/records` | + `status` filter |
| POST | `/attendance/sessions/{id}/records` | thêm tay `{studentCode,fullName,status,note}` |
| PUT | `/attendance/records/{id}` | sửa `status`, `note`, `fullName` |
| DELETE | `/attendance/records/{id}` | |
| GET | `/attendance/sessions/{id}/export?format=xlsx\|pdf\|docx` | stream file |
| GET | `/course-sections/{id}/attendance-summary/export?format=…` | bảng tổng hợp |

**Public (SV)**
| Method | Path | Ghi chú |
|---|---|---|
| GET | `/public/attendance/{qrToken}` | `{courseName,className,sessionNo,status,allowUnlisted,geoRequired,geoRadiusM,serverNow}` |
| POST | `/public/attendance/{qrToken}/check-in` | `{studentCode,fullName?,deviceId,lat?,lng?,accuracyM?}` → `{status,checkedInAt,fullName,locationStatus,distanceM?,warning?}`; `status`∈`PRESENT\|LATE\|UNEXCUSED\|PENDING`, `locationStatus`∈`OK\|OUT_OF_RANGE\|MISSING\|INACCURATE` (luôn 200, không lỗi khi thiếu GPS) |
| GET | `/public/time` | `{serverNow}` |

## 5. Bài thi (TEACHER)
| Method | Path | Ghi chú |
|---|---|---|
| GET/POST | `/exams` | lọc `courseSectionId,status,q` |
| GET/PUT/DELETE | `/exams/{id}` | DELETE = xoá mềm |
| PUT | `/exams/{id}/location` | `{geoRequired,geoLat,geoLng,geoRadiusM}` (mặc định lấy từ lớp học phần); publish bắt buộc có toạ độ nếu `geoRequired` |
| GET/POST | `/exams/{id}/questions` | POST nhận mảng (bulk); đáp án `isCorrect` nằm trong `options[]` |
| PUT/DELETE | `/exams/{id}/questions/{qid}` | chỉ khi DRAFT |
| PUT | `/exams/{id}/questions/reorder` | `[qid,...]` |
| POST | `/exams/{id}/questions/import` | multipart xlsx `[AGENT-ADDED]` |
| GET | `/exams/{id}/preview` | xem trước đề kiểu SV, không tạo lượt thi `[AGENT-ADDED]` |
| POST | `/exams/{id}/answers/reveal` | trả đáp án đúng (ghi audit) |
| POST | `/exams/{id}/publish` · `/unpublish` | publish nhận `{geoRadiusM?}` (5–500); sinh/xoá token+code |
| GET | `/exams/{id}/qr` | PNG hoặc `{joinUrl,joinCode}` |
| POST | `/exams/{id}/start` · `/end` · `/extend` | `/extend` `{minutes}` gia hạn cả bài, đẩy `TIME_SYNC` `[AGENT-ADDED]` |
| GET | `/exams/{id}/lobby` | danh sách SV đã vào |
| GET | `/exams/{id}/monitor` | snapshot: attempts + đếm + sự kiện gần nhất |
| GET | `/exams/{id}/attempts/{aid}/events` | timeline vi phạm |
| POST | `/exams/{id}/attempts/{aid}/warn` | `{message}` |
| POST | `/exams/{id}/attempts/{aid}/force-submit` | |
| POST | `/exams/{id}/force-submit-all` | |
| POST | `/exams/{id}/attempts/{aid}/extend` | `{minutes}` `[AGENT-ADDED]` |
| POST | `/exams/{id}/attempts/{aid}/reset` | cho vào lại `[AGENT-ADDED]` |
| POST | `/exams/{id}/attempts/{aid}/allow-entry` | SV `HOLD` → `JOINED` (`geo_override=1`, audit) |
| POST | `/exams/{id}/attempts/{aid}/deny-entry` | SV `HOLD` → `DENIED` |
| GET | `/exams/{id}/grading` | danh sách lượt + trạng thái chấm |
| GET | `/exams/{id}/attempts/{aid}` | chi tiết bài làm (đáp án SV + đúng/sai) |
| PUT | `/exams/{id}/attempts/{aid}/answers/{qid}/grade` | `{score,comment}` |
| PUT | `/exams/{id}/attempts/{aid}/score` | `{totalScore,reason}` sửa điểm |
| POST | `/exams/{id}/finalize` · `/unlock` `{reason}` | |
| POST | `/exams/{id}/release-results` | `[AGENT-ADDED]` |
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

