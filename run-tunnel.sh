#!/usr/bin/env bash
set -euo pipefail
echo "============================================================================"
echo "[R7.1] Khởi động Cloudflare Quick Tunnel HTTPS cho QR-Attend-Exam (cổng 8088)"
echo "Lưu ý: Hãy copy URL https://xxxx.trycloudflare.com in ra bên dưới"
echo "và đặt biến môi trường APP_PUBLIC_BASE_URL hoặc dán vào trang /diag!"
echo "============================================================================"
exec cloudflared tunnel --url http://localhost:8088
