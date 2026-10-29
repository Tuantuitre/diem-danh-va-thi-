@echo off
setlocal EnableExtensions
title QR Attend ^& Exam - Nap Du Lieu Mau

echo =================================================================
echo   QR Attend ^& Exam - Nap Du Lieu Mau Vao MySQL (qr_attend_exam)
echo =================================================================
echo.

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

echo [*] Tim thay MySQL tai: %MYSQL_EXE%
echo [*] Dang nap database\sample-data.sql vao co so du lieu qr_attend_exam...
echo.

"%MYSQL_EXE%" -u root -p123456 qr_attend_exam < "%~dp0database\sample-data.sql"
if errorlevel 1 (
    echo.
    echo [LOI] Nap du lieu mau that bai!
    echo Hay kiem tra MySQL dang chay o cong 3306 va mat khau root la 123456.
) else (
    echo.
    echo =================================================================
    echo [THANH CONG] Da nap toan bo du lieu mau vao qr_attend_exam!
    echo =================================================================
    echo.
    echo 1. TAI KHOAN DANG NHAP (Mat khau tat ca la: 123456):
    echo    - Giảng viên 01 : gv01     (Day mon IT3242 Cong nghe Java)
    echo    - Giảng viên 02 : gv02     (Day mon IT3080 Mang may tinh)
    echo    - Quan tri vien : admin
    echo    - Quan ly khoa  : qlcntt   (Khoa Cong nghe thong tin)
    echo.
    echo 2. SINH VIEN MAU:
    echo    - Ho va ten     : Le Anh Tuan
    echo    - MSSV          : 20231243
    echo    - Email         : 20231243@eaut.edu.vn
    echo    - Lop / Khoa    : CNTT-K18A / Khoa 18 (K18)
    echo    - Mon dang hoc  : IT3242 - Cong nghe Java (GV: gv01)
    echo.
    echo 3. CHUC NANG SAN SANG TEST NGAY:
    echo    - Diem danh dang MO : Ma vao phong 123456 (URL: /a/attend-open-test-token-123)
    echo    - Bai thi dang MO   : Ma vao phong 654321 (URL: /e/exam-open-test-token-123)
    echo    - Bai thi da thi    : Mon Co so du lieu (vao menu Cham thi de test cham/sua diem trăc nghiem)
    echo =================================================================
)

:END
echo.
pause
endlocal

