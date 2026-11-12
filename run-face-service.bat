@echo off
chcp 65001 >nul
setlocal EnableExtensions
title QR Attend - Face Service [Port 8099]
cd /d "%~dp0face-service"

REM Kiem tra neu port 8099 da dang lang nghe
netstat -ano | findstr /R /C:":8099 .*LISTENING" >nul 2>&1
if not errorlevel 1 (
    echo [OK] Face service da dang chay tren http://127.0.0.1:8099
    exit /b 0
)

REM Tim lenh python
set "PYTHON_CMD="
where python >nul 2>&1 && set "PYTHON_CMD=python"
if not defined PYTHON_CMD (
    where py >nul 2>&1 && set "PYTHON_CMD=py"
)

REM Neu chua co .venv va khong co Python -> canh bao nhe va thoat an toan
if not exist ".venv\Scripts\python.exe" (
    if not defined PYTHON_CMD (
        echo =================================================================
        echo [CANH BAO] Khong tim thay Python tren may tinh nay.
        echo [i] Face service se khong khoi dong.
        echo [i] Backend Spring Boot van chay binh thuong voi chuc nang nhan dien tam tat.
        echo =================================================================
        exit /b 0
    )
    echo [face-service] Dang tao moi truong ao Python .venv lan dau [co the mat vai phut]...
    "%PYTHON_CMD%" -m venv .venv
    if errorlevel 1 (
        echo [CANH BAO] Khong the tao moi truong ao .venv. Bo qua Face service.
        exit /b 0
    )
    echo [face-service] Dang cai dat cac goi thu vien tu requirements.txt...
    call ".venv\Scripts\activate.bat"
    python -m pip install --upgrade pip --quiet >nul 2>&1
    pip install --disable-pip-version-check -q -r requirements.txt
    if errorlevel 1 (
        echo [CANH BAO] Cai dat thu vien requirements.txt that bai. Bo qua Face service.
        exit /b 0
    )
)

call .venv\Scripts\activate.bat

if "%FACE_SERVICE_SECRET%"=="" set FACE_SERVICE_SECRET=local-dev-face-secret
if "%FACE_PYTHON_WORKERS%"=="" set FACE_PYTHON_WORKERS=2

echo =================================================================
echo [face-service] Khoi dong tren http://127.0.0.1:8099 [workers=%FACE_PYTHON_WORKERS%]
echo =================================================================
uvicorn main:app --host 127.0.0.1 --port 8099 --workers %FACE_PYTHON_WORKERS%
