# 10 — Hướng dẫn chạy qua Cloudflare Quick Tunnel

> **Trạng thái: CHỜ NỘI DUNG.** Chủ dự án sẽ nhận hướng dẫn cài đặt từng bước **riêng** và dán vào file này.
> Agent **chỉ giữ mục lục rỗng — không tự bịa lệnh cài đặt, đường dẫn tải, hay ảnh chụp màn hình** (R10.2).
> Phần code/cấu hình trong dự án (profile `tunnel`, `run-tunnel.*`, `/diag`, `/public/health`) mô tả ở `docs/09` §6; kiến trúc ở `ARCHITECTURE.md` §9.2, §14, §15.

> ⚠️ **Đọc trước khi bật tunnel**: Quick Tunnel đưa ứng dụng ra internet ngay từ R7, trong khi cấu hình bảo mật hoãn tới R9. Cho tới khi chủ dự án gõ "KÍCH HOẠT R9" và R9 hoàn tất, chỉ dùng thử với **người tin cậy** — không điểm danh/thi thật, không đăng ký khuôn mặt thật qua internet (`ARCHITECTURE.md` §15, `docs/05` §8).

## Mục lục (nội dung sẽ được bổ sung)
1. Tổng quan & khi nào dùng Quick Tunnel
2. Chuẩn bị máy giảng viên
   - 2.1 Yêu cầu (Java, MySQL, Node/build đã có, Python cho `face-service` nếu bật khuôn mặt)
   - 2.2 Cài `cloudflared` *(chờ hướng dẫn riêng)*
3. Chạy lần đầu
   - 3.1 `run-tunnel.bat` / `run-tunnel.sh`
   - 3.2 Đọc URL `trycloudflare.com` và `runtime/public-url.txt`
   - 3.3 Kiểm tra bằng `/diag`
4. Quy trình một buổi học qua tunnel (checklist: `docs/09` §6.4)
5. Khi tunnel đứt / đổi URL giữa buổi (`docs/09` §6.5)
6. Xử lý sự cố thường gặp
7. Giới hạn của Quick Tunnel *(điền sau T9/T10 — `docs/09` §8.5)*
8. Khi nào cần chuyển sang phương án khác (tunnel có địa chỉ cố định / server có IP công khai) — *chờ quyết định sau T10*
9. R9 — cấu hình Cloudflare dashboard (rate limiting, Bot Fight Mode, Turnstile, Access) — *chỉ áp dụng được với tunnel có tài khoản; Quick Tunnel không có*
10. Tắt tunnel an toàn & dọn dẹp (`Ctrl+C`, xoá `runtime/public-url.txt`)
