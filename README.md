# QR Attend & Exam — Hệ thống Điểm danh QR & Thi trực tuyến

Hệ thống web chạy trên **LAN** hoặc qua **Cloudflare Quick Tunnel HTTPS** (cổng `8088`): **điểm danh bằng QR xoay / mã 6 số** + **thi trắc nghiệm / tự luận / hỗn hợp** có giám sát chống gian lận, kiểm tra vị trí GPS và xác thực khuôn mặt ẩn danh (`face-service` cục bộ).
Stack: Java 17 + Spring Boot 3 (REST + WebSocket/STOMP) · Vue 3 + Vite + Pinia + Element Plus · Python FastAPI (`face-service`) · MySQL 8 (tự động tạo DB & nạp schema/dữ liệu mẫu khi khởi chạy lần đầu trên DB trống).

## Cấu trúc thư mục
```
qr-attend-exam/
├─ README.md                    # tổng quan dự án & cấu trúc tài liệu
├─ AGENT_PROMPT.md              # quy tắc gốc cho AI agent
├─ AGENT_PROMPT_PHU_LUC_R.md    # phụ lục đặc tả Đợt R (Quick Tunnel, Concurrency, Face, Device)
├─ ARCHITECTURE.md              # kiến trúc SỐNG — phản ánh chính xác code hiện tại (cập nhật 2026-11-25)
├─ CHANGELOG.md                 # lịch sử thay đổi đầy đủ từ Phase 0 → 2026-11-25
├─ process.md                   # kế hoạch điều phối thực thi liên phiên Đợt R
├─ SQL-NOTES.md                 # ghi chú vận hành CSDL nhanh ở thư mục gốc
├─ run-local.bat / .ps1 / .sh   # chạy nhanh 1-jar trên LAN + tự in QR trên CMD
├─ run-tunnel.bat / .ps1 / .sh  # chạy kèm Cloudflare Quick Tunnel HTTPS (--protocol http2)
├─ run-face-service.bat / .sh   # khởi chạy dịch vụ xác thực khuôn mặt Python (127.0.0.1:8099)
├─ backend/                     # Spring Boot 3 (Java 17, kèm Maven Wrapper mvnw / mvnw.cmd)
├─ frontend/                    # Vue 3 + TypeScript + Vite + Pinia + ECharts
├─ face-service/                # FastAPI trích xuất vector 512 chiều trên RAM (ONNX / DCT+HOG fallback)
├─ docs/
│  ├─ 01-requirements.md        # vai trò, use case, FR/NFR
│  ├─ 02-business-rules.md      # chuyên cần, cấm thi, chấm điểm, vòng đời bài thi, luật B1–B7 & D20
│  ├─ 03-database-design.md     # ERD + mô tả 24 bảng (DDL chuẩn tại database/schema.sql)
│  ├─ 04-api-design.md          # REST endpoints + WebSocket topics
│  ├─ 05-exam-security.md       # chống gian lận, sự kiện thi, bảo vệ đáp án, riêng tư khuôn mặt
│  ├─ 06-frontend-design.md     # cấu trúc Vue, route, store, outbox đáp án, responsive
│  ├─ 07-export-reports.md      # xuất báo cáo Excel / PDF / Word
│  ├─ 08-development-plan.md    # lộ trình Phase 0→11, Phase R, Phase S & đợt hoàn thiện 11/2026
│  ├─ 09-run-and-test.md        # cấu hình cổng 8088, LAN/Tunnel, kịch bản kiểm thử
│  └─ 10-tunnel-setup.md        # đề cương cài đặt cloudflared thủ công
└─ database/
   ├─ SQL-NOTES.md              # quy tắc SQL + nhật ký thay đổi schema đầy đủ
   ├─ schema.sql                # DDL duy nhất của toàn hệ thống (đồng bộ cùng bản ở backend/src/main/resources/db/)
   └─ sample-data.sql           # dữ liệu mẫu khởi tạo tự động khi DB trống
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
