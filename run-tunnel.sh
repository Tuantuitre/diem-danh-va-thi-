#!/usr/bin/env bash
set -euo pipefail
mkdir -p runtime backend/runtime
echo "============================================================================"
echo "[S1] Khởi động Cloudflare Quick Tunnel HTTPS cho QR-Attend-Exam (cổng 8088)"
echo "============================================================================"

LOGFILE="runtime/cloudflared.log"
rm -f "$LOGFILE"

cloudflared tunnel --url http://localhost:8088 2>"$LOGFILE" &
CF_PID=$!

trap "kill $CF_PID 2>/dev/null || true" EXIT INT TERM

echo "Đang đợi URL HTTPS từ Cloudflare..."
for i in {1..25}; do
  if [ -f "$LOGFILE" ]; then
    URL=$(grep -oE 'https://[a-zA-Z0-9.-]+\.trycloudflare\.com' "$LOGFILE" | head -n 1 || true)
    if [ -n "$URL" ]; then
      echo "$URL" > runtime/public-url.txt
      echo "$URL" > backend/runtime/public-url.txt
      echo "============================================================================"
      echo "  ĐÃ KHỞI TẠO THÀNH CÔNG TUNNEL HTTPS:"
      echo "  $URL"
      echo "  Đã ghi vào file: runtime/public-url.txt"
      echo "  Biến môi trường tương đương: PUBLIC_BASE_URL=$URL"
      echo "============================================================================"
      break
    fi
  fi
  sleep 1
done

wait $CF_PID
