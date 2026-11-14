# QR Attend & Exam — Bộ tài liệu thiết kế cho AI Agent

Hệ thống web chạy local (LAN): **điểm danh bằng QR** + **thi trắc nghiệm / tự luận** có giám sát chống gian lận.
Stack: Java 17 + Spring Boot 3 (REST + WebSocket/STOMP) · Vue 3 + Vite + Pinia · MySQL 8.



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
- `R#.#` / `T#` / `B#` / `D#` / `A#` — Đợt R: task / kịch bản kiểm thử / luật bất biến / quyết định chủ dự án / giả định (`ARCHITECTURE.md` §5, §7, §9).

## Lưu ý khi chuyển sang máy mới (nhận diện khuôn mặt ONNX)
- File model `face-service/models/w600k_mbf.onnx` nằm trong `.gitignore` nên không đi theo repo khi `git clone`.
- Nếu thiếu file này, `face-service` vẫn chạy bằng thuật toán dự phòng (DCT) nhưng độ chính xác thấp hơn và **không so khớp được** với dữ liệu khuôn mặt đã đăng ký từ máy có ONNX (hoặc ngược lại).
- Khi chuyển máy: copy file `face-service/models/w600k_mbf.onnx` từ máy cũ sang thư mục `face-service/models/` của máy mới, rồi khởi động lại (kiểm tra `http://127.0.0.1:8099/health` trả `"onnxLoaded": true`). Nếu không có file ONNX và dùng DB cũ, hãy reset/xoá mẫu khuôn mặt cũ trong trang Quản lý khuôn mặt để sinh viên đăng ký lại.
