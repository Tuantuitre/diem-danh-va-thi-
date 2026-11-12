#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/face-service"

# Kiem tra cong 8099 da chay chua
if lsof -i :8099 >/dev/null 2>&1 || nc -z 127.0.0.1 8099 >/dev/null 2>&1; then
  echo "[OK] Face service đã đang chạy trên http://127.0.0.1:8099"
  exit 0
fi

# Tim python3 hoac python
PYTHON_CMD=""
if command -v python3 &>/dev/null; then
  PYTHON_CMD="python3"
elif command -v python &>/dev/null; then
  PYTHON_CMD="python"
fi

if [ ! -f ".venv/bin/activate" ]; then
  if [ -z "$PYTHON_CMD" ]; then
    echo "================================================================="
    echo "[CẢNH BÁO] Không tìm thấy Python 3 trên hệ thống."
    echo "[i] Face service sẽ không khởi động."
    echo "[i] Backend Spring Boot vẫn chạy bình thường với nhận diện tạm tắt."
    echo "================================================================="
    exit 0
  fi
  echo "[face-service] Đang tạo môi trường ảo Python .venv..."
  "$PYTHON_CMD" -m venv .venv || {
    echo "[CẢNH BÁO] Tạo môi trường ảo .venv thất bại. Bỏ qua Face service."
    exit 0
  }
  source .venv/bin/activate
  echo "[face-service] Đang cài đặt thư viện từ requirements.txt..."
  pip install --disable-pip-version-check -q -r requirements.txt || {
    echo "[CẢNH BÁO] Cài đặt requirements.txt thất bại. Bỏ qua Face service."
    exit 0
  }
else
  source .venv/bin/activate
fi

export FACE_SERVICE_SECRET="${FACE_SERVICE_SECRET:-local-dev-face-secret}"
WORKERS="${FACE_PYTHON_WORKERS:-2}"

echo "================================================================="
echo "[face-service] Khởi động trên http://127.0.0.1:8099 (workers=${WORKERS})..."
echo "================================================================="
exec uvicorn main:app --host 127.0.0.1 --port 8099 --workers "${WORKERS}"
