@echo off
chcp 65001 >nul
setlocal
title QR Attend ^& Exam - Cloudflare Tunnel HTTPS

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-tunnel.ps1"
set "RC=%ERRORLEVEL%"

if not "%RC%"=="0" (
    echo.
    echo =================================================================
    echo [THONG BAO] Cloudflare Tunnel da dung lai voi ma loi: %RC%
    echo =================================================================
    echo Nhan phim bat ky de dong cua so nay...
    pause >nul
)
endlocal
