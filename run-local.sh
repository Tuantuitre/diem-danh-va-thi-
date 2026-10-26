#!/usr/bin/env bash
# =================================================================
#   QR Attend & Exam — Khởi động hệ thống nội bộ (LAN)
# =================================================================

set -e

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" >/dev/null 2>&1 && pwd)"
cd "$DIR/backend"

echo "================================================================="
echo "   QR Attend & Exam — Khởi động hệ thống nội bộ (LAN)"
echo "================================================================="
echo ""

# 1. Kiểm tra Java
if ! command -v java &> /dev/null; then
    echo "[LỖI] Không tìm thấy Java trên hệ thống. Vui lòng cài đặt Java 17 hoặc 21!"
    exit 1
fi

# 2. Chạy ứng dụng
if [ -f "target/qr-attend-exam-1.0.0-SNAPSHOT.jar" ]; then
    echo "[*] Chạy gói JAR đã đóng gói..."
    java -jar target/qr-attend-exam-1.0.0-SNAPSHOT.jar
else
    echo "[*] Chạy qua Maven spring-boot:run..."
    mvn spring-boot:run
fi
