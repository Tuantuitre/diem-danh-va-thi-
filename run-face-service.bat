@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0face-service"

if not exist ".venv" (
    echo [face-service] Dang tao moi truong ao Python .venv...
    python -m venv .venv
)

call .venv\Scripts\activate.bat
pip install --disable-pip-version-check -q -r requirements.txt

if "%FACE_SERVICE_SECRET%"=="" set FACE_SERVICE_SECRET=local-dev-face-secret
if "%FACE_PYTHON_WORKERS%"=="" set FACE_PYTHON_WORKERS=2

echo [face-service] Khoi dong tren http://127.0.0.1:8099 (workers=%FACE_PYTHON_WORKERS%)...
uvicorn main:app --host 127.0.0.1 --port 8099 --workers %FACE_PYTHON_WORKERS%
