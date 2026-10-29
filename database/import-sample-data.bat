@echo off
setlocal EnableExtensions
title QR Attend ^& Exam - Import Sample Data

echo =================================================================
echo   Import Sample Data into MySQL (qr_attend_exam)
echo =================================================================

set "MYSQL_EXE="
if exist "C:\xampp\mysql\bin\mysql.exe" set "MYSQL_EXE=C:\xampp\mysql\bin\mysql.exe"
if not defined MYSQL_EXE (
    where mysql >nul 2>&1
    if not errorlevel 1 set "MYSQL_EXE=mysql"
)

if not defined MYSQL_EXE (
    echo [ERROR] Cannot find mysql.exe!
    pause
    exit /b 1
)

"%MYSQL_EXE%" -u root -p123456 qr_attend_exam < "%~dp0sample-data.sql"
if errorlevel 1 (
    echo [ERROR] Import failed!
) else (
    echo [SUCCESS] Sample data imported successfully into qr_attend_exam!
)

pause
endlocal

