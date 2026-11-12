@echo off
setlocal EnableExtensions
title QR Attend ^& Exam - Nap Du Lieu Mau
cd /d "%~dp0"

echo =================================================================
echo   QR Attend ^& Exam - Nap Du Lieu Mau Vao MySQL [qr_attend_exam]
echo =================================================================
echo.

REM 1. Tim mysql.exe
set "MYSQL_EXE="
if exist "C:\xampp\mysql\bin\mysql.exe" set "MYSQL_EXE=C:\xampp\mysql\bin\mysql.exe"
if not defined MYSQL_EXE (
    where mysql >nul 2>&1
    if not errorlevel 1 set "MYSQL_EXE=mysql"
)

if not defined MYSQL_EXE (
    echo [LOI] Khong tim thay mysql.exe!
    echo Vui long kiem tra XAMPP da cai dat tai C:\xampp hoac them MySQL vao PATH.
    goto END
)

REM 2. Kiem tra MySQL dang chay o cong 3306
netstat -ano | findstr /R /C:":3306 .*LISTENING" >nul 2>&1
if errorlevel 1 (
    if exist "C:\xampp\mysql\bin\mysqld.exe" (
        echo [*] MySQL chua chay tren cong 3306. Dang tu dong khoi dong XAMPP MySQL...
        start "XAMPP-MySQL" /min "C:\xampp\mysql\bin\mysqld.exe" --defaults-file="C:\xampp\mysql\bin\my.ini" --standalone
        timeout /t 3 /nobreak >nul 2>&1
    ) else (
        echo [LOI] MySQL chua duoc bat o cong 3306. Hay bat MySQL / XAMPP truoc khi nap du lieu.
        goto END
    )
)

REM 3. Do mat khau root (rong "" mac dinh XAMPP hoac 123456)
set "MYSQL_AUTH="
"%MYSQL_EXE%" -u root -e "SELECT 1;" >nul 2>&1
if not errorlevel 1 (
    set "MYSQL_AUTH=-u root"
    echo [OK] Xac thuc thanh cong voi user root [mat khau rong - mac dinh XAMPP].
) else (
    "%MYSQL_EXE%" -u root -p123456 -e "SELECT 1;" >nul 2>&1
    if not errorlevel 1 (
        set "MYSQL_AUTH=-u root -p123456"
        echo [OK] Xac thuc thanh cong voi user root [mat khau 123456].
    )
)

if not defined MYSQL_AUTH (
    echo [LOI] Khong the dang nhap MySQL bang user root voi mat khau rong hoac 123456.
    echo Vui long kiem tra lai thong tin tai khoan root cua MySQL.
    goto END
)

REM 4. Kiem tra co so du lieu qr_attend_exam va bang users da co chua, neu chua thi chay schema.sql truoc
"%MYSQL_EXE%" %MYSQL_AUTH% -e "USE qr_attend_exam; SELECT 1 FROM users LIMIT 1;" >nul 2>&1
if errorlevel 1 (
    echo [*] Chua tim thay database qr_attend_exam hoac bang users. Dang khoi tao tu database\schema.sql...
    "%MYSQL_EXE%" %MYSQL_AUTH% < "%~dp0database\schema.sql"
    if errorlevel 1 (
        echo [LOI] Khoi tao schema that bai!
        goto END
    )
    echo [OK] Da tao thanh cong cau truc database qr_attend_exam!
)

REM 5. Nap du lieu mau sample-data.sql
echo [*] Dang nap du lieu mau tu database\sample-data.sql...
"%MYSQL_EXE%" %MYSQL_AUTH% qr_attend_exam < "%~dp0database\sample-data.sql"
if errorlevel 1 (
    echo.
    echo [LOI] Nap du lieu mau that bai!
) else (
    echo.
    echo =================================================================
    echo [THANH CONG] Da nap toan bo du lieu mau vao qr_attend_exam!
    echo =================================================================
    echo.
    echo 1. TAI KHOAN DANG NHAP [Mat khau tat ca la: 123456]:
    echo    - Giang vien 01 : gv01     [Day mon IT3242 Cong nghe Java]
    echo    - Giang vien 02 : gv02     [Day mon IT3080 Mang may tinh]
    echo    - Quan tri vien : admin
    echo    - Quan ly khoa  : qlcntt   [Khoa Cong nghe thong tin]
    echo.
    echo 2. SINH VIEN MAU:
    echo    - Ho va ten     : Le Anh Tuan
    echo    - MSSV          : 20231243
    echo    - Email         : 20231243@eaut.edu.vn
    echo    - Lop / Khoa    : CNTT-K18A / Khoa 18 [K18]
    echo    - Mon dang hoc  : IT3242 - Cong nghe Java [GV: gv01]
    echo.
    echo 3. CHUC NANG SAN SANG TEST NGAY:
    echo    - Diem danh dang MO : Ma vao phong 123456 [URL: /a/attend-open-test-token-123]
    echo    - Bai thi dang MO   : Ma vao phong 654321 [URL: /e/exam-open-test-token-123]
    echo    - Bai thi da thi    : Mon Co so du lieu [vao menu Cham thi de test cham/sua diem trac nghiem]
    echo =================================================================
)

:END
echo.
if not defined NO_PAUSE pause
endlocal
