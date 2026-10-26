# QR Attend & Exam — Bộ tài liệu thiết kế cho AI Agent

Hệ thống web chạy local (LAN): **điểm danh bằng QR** + **thi trắc nghiệm / tự luận** có giám sát chống gian lận.
Stack: Java 17 + Spring Boot 3 (REST + WebSocket/STOMP) · Vue 3 + Vite + Pinia · MySQL 8.

## Cách dùng
1. Đưa **toàn bộ thư mục này** cho AI agent (Claude Code, Cursor, …).
2. Dán nội dung `AGENT_PROMPT.md` làm prompt đầu tiên; các phiên sau chỉ dán khối *Prompt khởi động* (§0).
3. Agent làm theo `docs/08-development-plan.md` từng phase, sau mỗi chức năng **bắt buộc** cập nhật `ARCHITECTURE.md` + `CHANGELOG.md`.
4. SQL: bạn tự chạy thủ công `database/schema.sql` rồi `database/sample-data.sql` (xem `database/SQL-NOTES.md`).

## Cấu trúc
```
qr-attend-exam/
├─ README.md                  # file này
├─ AGENT_PROMPT.md            # prompt chính cho AI agent (quy tắc + quy trình)
├─ ARCHITECTURE.md            # kiến trúc SỐNG — agent cập nhật mỗi lần thêm chức năng
├─ CHANGELOG.md               # lịch sử thay đổi ngắn gọn — agent ghi sau mỗi chức năng
├─ docs/
│  ├─ 01-requirements.md      # vai trò, use case, FR/NFR có mã
│  ├─ 02-business-rules.md    # công thức chuyên cần, cấm thi, chấm điểm, vòng đời
│  ├─ 03-database-design.md   # ERD + mô tả bảng (DDL nằm ở database/schema.sql)
│  ├─ 04-api-design.md        # REST + WebSocket topics
│  ├─ 05-exam-security.md     # chống gian lận, sự kiện, ngưỡng, giới hạn
│  ├─ 06-frontend-design.md   # cấu trúc Vue, route, store, realtime, animation
│  ├─ 07-export-reports.md    # xuất Excel / PDF / Word
│  ├─ 08-development-plan.md  # kế hoạch phase + checklist (agent tick ✅)
│  └─ 09-run-and-test.md      # cấu hình, chạy LAN, kịch bản kiểm thử
└─ database/
   ├─ SQL-NOTES.md            # ghi chú SQL + nhật ký đổi schema (1 file duy nhất)
   ├─ schema.sql              # CHỈ cấu trúc (code) — sửa trực tiếp, không tạo file mới
   └─ sample-data.sql         # CHỈ dữ liệu mẫu — bạn tự làm thủ công
```

## Quy ước tag trong tài liệu
- `[AGENT-ADDED]` — chức năng agent tự thêm, không có trong yêu cầu gốc (phải ghi lý do ở `ARCHITECTURE.md`).
- `[ASSUMPTION]` — giả định thiết kế, chờ chủ dự án xác nhận.
- `FR-xx` / `NFR-xx` — mã yêu cầu; `P#.#` — mã task trong kế hoạch.
