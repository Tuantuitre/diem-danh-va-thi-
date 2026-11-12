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
echo "[OK] Java đã sẵn sàng: $(java -version 2>&1 | head -n 1)"

# 2. Khởi động Face service chạy ngầm (nếu chưa chạy)
if ! lsof -i :8099 >/dev/null 2>&1 && ! nc -z 127.0.0.1 8099 >/dev/null 2>&1; then
    if [ -f "$DIR/run-face-service.sh" ]; then
        chmod +x "$DIR/run-face-service.sh" 2>/dev/null || true
        echo "[*] Đang khởi động Face service chạy nền (cổng 8099)..."
        nohup "$DIR/run-face-service.sh" >/dev/null 2>&1 &
        sleep 2
    fi
fi

# 3. Dò IP LAN và tạo runtime/public-url.txt nếu chưa có
mkdir -p "$DIR/runtime" "$DIR/backend/runtime"
LAN_IP=""
if command -v hostname &>/dev/null && hostname -I &>/dev/null; then
    LAN_IP=$(hostname -I | awk '{print $1}')
elif command -v ipconfig &>/dev/null; then
    LAN_IP=$(ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1 2>/dev/null || true)
fi

PUBLIC_URL_FILE="$DIR/runtime/public-url.txt"
if [ ! -s "$PUBLIC_URL_FILE" ]; then
    if [ -n "$LAN_IP" ]; then
        echo "http://${LAN_IP}:8088" > "$PUBLIC_URL_FILE"
        echo "http://${LAN_IP}:8088" > "$DIR/backend/runtime/public-url.txt"
    else
        echo "http://localhost:8088" > "$PUBLIC_URL_FILE"
        echo "http://localhost:8088" > "$DIR/backend/runtime/public-url.txt"
    fi
fi
ACTIVE_URL=$(cat "$PUBLIC_URL_FILE" | tr -d '\r\n')

echo "================================================================="
echo "  [OK] HỆ THỐNG QR ATTEND & EXAM ĐÃ SẴN SÀNG!"
echo "================================================================="
echo "  [*] Máy chủ (Localhost): http://localhost:8088"
if [ -n "$LAN_IP" ]; then
    echo "  [*] Mạng nội bộ (LAN)  : http://${LAN_IP}:8088"
fi
if [ -n "$ACTIVE_URL" ]; then
    echo "  [*] Public URL hiện tại: ${ACTIVE_URL}"
fi
echo ""
echo "  [i] Dùng điện thoại kết nối cùng Wi-Fi/LAN để quét QR!"
echo "================================================================="
echo ""

# 4. Chạy ứng dụng
if [ -f "target/qr-attend-exam-1.0.0-SNAPSHOT.jar" ]; then
    echo "[*] Chạy gói JAR đã đóng gói..."
    java -jar target/qr-attend-exam-1.0.0-SNAPSHOT.jar
else
    echo "[*] Chạy qua Maven spring-boot:run..."
    if [ -f "./mvnw" ]; then
        chmod +x ./mvnw 2>/dev/null || true
        ./mvnw spring-boot:run
    elif command -v mvn &> /dev/null; then
        mvn spring-boot:run
    else
        echo "[LỖI] Không tìm thấy Maven (mvn) hoặc Maven Wrapper (./mvnw)!"
        exit 1
    fi
fi
