@echo off
setlocal EnableExtensions
title QR Attend ^& Exam - Import Sample Data
cd /d "%~dp0"

echo =================================================================
echo   Import Sample Data into MySQL [qr_attend_exam]
echo =================================================================
echo.

set "MYSQL_EXE="
if exist "C:\xampp\mysql\bin\mysql.exe" set "MYSQL_EXE=C:\xampp\mysql\bin\mysql.exe"
if not defined MYSQL_EXE (
    where mysql >nul 2>&1
    if not errorlevel 1 set "MYSQL_EXE=mysql"
)

if not defined MYSQL_EXE (
    echo [ERROR] Cannot find mysql.exe!
    echo Please install XAMPP at C:\xampp or add MySQL to PATH.
    pause
    exit /b 1
)

REM Check if MySQL running
netstat -ano | findstr /R /C:":3306 .*LISTENING" >nul 2>&1
if errorlevel 1 (
    if exist "C:\xampp\mysql\bin\mysqld.exe" (
        echo [*] MySQL is not running on port 3306. Auto-starting XAMPP MySQL...
        start "XAMPP-MySQL" /min "C:\xampp\mysql\bin\mysqld.exe" --defaults-file="C:\xampp\mysql\bin\my.ini" --standalone
        timeout /t 3 /nobreak >nul 2>&1
    )
)

REM Detect root password (empty vs 123456)
set "MYSQL_AUTH="
"%MYSQL_EXE%" -u root -e "SELECT 1;" >nul 2>&1
if not errorlevel 1 (
    set "MYSQL_AUTH=-u root"
    echo [OK] Connected to MySQL with user root [empty password - XAMPP default].
) else (
    "%MYSQL_EXE%" -u root -p123456 -e "SELECT 1;" >nul 2>&1
    if not errorlevel 1 (
        set "MYSQL_AUTH=-u root -p123456"
        echo [OK] Connected to MySQL with user root [password 123456].
    )
)

if not defined MYSQL_AUTH (
    echo [ERROR] Cannot connect to MySQL root with empty password or 123456.
    pause
    exit /b 1
)

REM Ensure schema exists
"%MYSQL_EXE%" %MYSQL_AUTH% -e "USE qr_attend_exam; SELECT 1 FROM users LIMIT 1;" >nul 2>&1
if errorlevel 1 (
    echo [*] Initializing database schema from schema.sql...
    "%MYSQL_EXE%" %MYSQL_AUTH% < "%~dp0schema.sql"
)

echo [*] Importing sample-data.sql into qr_attend_exam...
"%MYSQL_EXE%" %MYSQL_AUTH% qr_attend_exam < "%~dp0sample-data.sql"
if errorlevel 1 (
    echo.
    echo [ERROR] Import failed!
) else (
    echo.
    echo [SUCCESS] Sample data imported successfully into qr_attend_exam!
)

pause
endlocal
