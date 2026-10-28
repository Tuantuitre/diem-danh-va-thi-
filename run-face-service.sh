#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/face-service"

if [ ! -d ".venv" ]; then
  echo "[face-service] Đang tạo môi trường ảo Python .venv..."
  python3 -m venv .venv
fi

source .venv/bin/activate
pip install --disable-pip-version-check -q -r requirements.txt

export FACE_SERVICE_SECRET="${FACE_SERVICE_SECRET:-local-dev-face-secret}"
WORKERS="${FACE_PYTHON_WORKERS:-2}"

echo "[face-service] Khởi động trên http://127.0.0.1:8099 (workers=${WORKERS})..."
exec uvicorn main:app --host 127.0.0.1 --port 8099 --workers "${WORKERS}"
