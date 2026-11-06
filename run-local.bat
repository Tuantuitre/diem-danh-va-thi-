@echo off
setlocal EnableExtensions
title QR Attend ^& Exam - LAN Server

REM =================================================================
REM  Cach dung:
REM    run-local.bat           Chay he thong (dup chuot, hoac chuot phai - Run as administrator)
REM    run-local.bat check     Chi kiem tra moi truong (Java, MySQL, cong 8088, JAR), KHONG bat server
REM    run-local.bat seed      Nap lai du lieu mau (gv01, Le Anh Tuan, de thi, diem danh) vao MySQL
REM    run-local.bat build     Build lai JAR bang Maven roi chay (can cai Maven)
REM  Luu y: file nay phai de dinh dang CRLF va chi chua ky tu ASCII.
REM =================================================================

set "JARNAME=target\qr-attend-exam-1.0.0-SNAPSHOT.jar"
set "PORT=8088"
set "MODE=%~1"
set "RC=0"
set "PORTBUSY="
set "HASJAR="
set "HASMVN="

echo =================================================================
echo   QR Attend ^& Exam - Khoi dong he thong noi bo (LAN)
echo =================================================================
echo.

REM 1. Kiem tra Java
where java >nul 2>&1
if errorlevel 1 goto NOJAVA
echo [OK] Da tim thay Java:
java -version 2>&1 | findstr /i "version"

REM 2. Chuyen vao thu muc backend (dung duoc ca khi chay bang quyen Administrator)
cd /d "%~dp0backend" 2>nul
if errorlevel 1 goto NOBACKEND

REM 3. Kiem tra cong 8088 co dang bi chiem khong
netstat -ano | findstr /R /C:":%PORT% .*LISTENING" >nul 2>&1
if not errorlevel 1 set "PORTBUSY=1"

REM 4. Kiem tra MySQL (cong 3306)
netstat -ano | findstr /R /C:":3306 .*LISTENING" >nul 2>&1
if errorlevel 1 echo [CANH BAO] Khong thay MySQL dang chay o cong 3306. Hay bat MySQL / XAMPP truoc.
if not errorlevel 1 echo [OK] MySQL dang chay o cong 3306.

REM 4b. Kiem tra Face Service (Python - cong 8099)
netstat -ano | findstr /R /C:":8099 .*LISTENING" >nul 2>&1
if not errorlevel 1 (
    echo [OK] Face service Python dang chay o cong 8099.
    goto FACE_SERVICE_DONE
)
if /i "%MODE%"=="check" goto FACE_SERVICE_DONE
if /i "%MODE%"=="seed" goto FACE_SERVICE_DONE
if exist "%~dp0face-service\Scripts\python.exe" set "PYEXE=%~dp0face-service\Scripts\python.exe"
if exist "%~dp0face-service\.venv\Scripts\python.exe" set "PYEXE=%~dp0face-service\.venv\Scripts\python.exe"
if defined PYEXE (
    echo [*] Dang khoi dong Face service tren cong 8099...
    start "QR-Face-Service" /min "%PYEXE%" -m uvicorn main:app --app-dir "%~dp0face-service" --host 127.0.0.1 --port 8099
    timeout /t 3 /nobreak >nul 2>&1
    echo [OK] Face service da duoc khoi dong tren http://127.0.0.1:8099
    goto FACE_SERVICE_DONE
)
where python >nul 2>&1
if not errorlevel 1 (
    echo [*] Dang khoi tao face-service lan dau...
    call "%~dp0run-face-service.bat"
) else (
    echo [CANH BAO] Khong tim thay Python tren he thong.
)
:FACE_SERVICE_DONE

REM 5. Co JAR / Maven khong
if exist "%JARNAME%" set "HASJAR=1"
where mvn >nul 2>&1
if not errorlevel 1 set "HASMVN=1"

if /i "%MODE%"=="check" goto CHECK
if /i "%MODE%"=="seed" goto SEED
if defined PORTBUSY goto PORTBUSY_STOP
if /i "%MODE%"=="build" goto BUILD
if defined HASJAR goto RUN_JAR
goto RUN_MAVEN

:RUN_JAR
echo.
echo [*] Chay goi JAR da dong goi (kem giao dien Vue 3): java -jar %JARNAME%
echo [*] Sau khi khoi dong, mo trinh duyet: http://localhost:%PORT%
echo =================================================================
echo.
java -jar "%JARNAME%"
set "RC=%ERRORLEVEL%"
goto AFTER

:RUN_MAVEN
echo.
echo [*] Chua co file JAR trong backend\target, chay qua Maven: mvn spring-boot:run
if not defined HASMVN goto NOMVN
echo [*] Sau khi khoi dong, mo trinh duyet: http://localhost:%PORT%
echo =================================================================
echo.
call mvn spring-boot:run
set "RC=%ERRORLEVEL%"
goto AFTER

:SEED
echo.
echo =================================================================
echo   Nap du lieu mau vao MySQL (qr_attend_exam)
echo =================================================================
set "MYSQL_EXE="
if exist "C:\xampp\mysql\bin\mysql.exe" set "MYSQL_EXE=C:\xampp\mysql\bin\mysql.exe"
if not defined MYSQL_EXE (
    where mysql >nul 2>&1
    if not errorlevel 1 set "MYSQL_EXE=mysql"
)
if not defined MYSQL_EXE (
    echo [LOI] Khong tim thay mysql.exe. Hay cai dat MySQL hoac bat XAMPP.
    goto AFTER
)
echo [*] Dang nap database\sample-data.sql bang %MYSQL_EXE%...
"%MYSQL_EXE%" -u root -p123456 qr_attend_exam < "%~dp0database\sample-data.sql"
if errorlevel 1 (
    echo [LOI] Nap du lieu mau that bai. Hay kiem tra MySQL da bat chua va mat khau root la 123456.
) else (
    echo [OK] Da nap du lieu mau thanh cong vao qr_attend_exam!
    echo [i] Tai khoan: gv01 / 123456, admin / 123456
    echo [i] Sinh vien: 20231243 - Le Anh Tuan (Lop CNTT-K18A, mon Cong nghe Java)
)
goto END

:BUILD
if not defined HASMVN goto NOMVN
echo.
echo [*] Dang build JAR bang Maven (lan dau co the mat vai phut)...
call mvn -DskipTests package
if errorlevel 1 goto BUILDFAIL
echo [OK] Build xong.
goto RUN_JAR

:CHECK
echo.
echo ------------------------- KET QUA KIEM TRA -------------------------
net session >nul 2>&1
if not errorlevel 1 echo [OK] Dang chay voi quyen Administrator.
if errorlevel 1 echo [i] Khong phai Administrator. Van chay duoc; chi can quyen admin neu Windows Firewall hoi mo cong.
if defined HASJAR echo [OK] Co file JAR: %CD%\%JARNAME%
if not defined HASJAR echo [!] Chua co file JAR. Se chay qua Maven, hoac dung: run-local.bat build
if defined HASMVN echo [OK] Co Maven mvn
if not defined HASMVN echo [i] Khong co Maven mvn. Khong sao neu da co file JAR.
if defined PORTBUSY echo [!] Cong %PORT% dang bi chiem
if not defined PORTBUSY echo [OK] Cong %PORT% dang trong.
netstat -ano | findstr /R /C:":8099 .*LISTENING" >nul 2>&1
if not errorlevel 1 echo [OK] Face service Python dang chay o cong 8099.
if errorlevel 1 (
    if exist "%~dp0face-service\.venv\Scripts\python.exe" (
        echo [i] Face service chua bat, se tu dong khoi dong khi chay run-local.bat.
    ) else (
        echo [CANH BAO] Chua co moi truong Python face-service. Chay run-face-service.bat de cai dat.
    )
)
echo.
echo Kiem tra xong, server CHUA duoc bat. De chay that: dup chuot vao run-local.bat
goto END

:AFTER
echo.
echo =================================================================
echo Ung dung da dung lai. Ma thoat: %RC%
if not "%RC%"=="0" echo Neu thay loi ket noi database: kiem tra MySQL dang chay o cong 3306, DB qr_attend_exam, user root.
echo =================================================================
goto END

:PORTBUSY_STOP
echo.
echo [LOI] Cong %PORT% dang bi chiem nen khong the khoi dong them mot ban nua.
echo       Neu app da chay san, cu mo trinh duyet: http://localhost:%PORT%
echo       Neu muon chay lai: tat cua so server cu truoc.
goto END

:NOJAVA
echo [LOI] Khong tim thay Java tren may!
echo Vui long cai dat Java 17 hoac 21 tro len va them vao PATH.
goto END

:NOBACKEND
echo [LOI] Khong tim thay thu muc backend canh file run-local.bat!
goto END

:NOMVN
echo [LOI] Khong tim thay Maven mvn trong PATH, va khong co san file JAR de chay.
echo Vui long cai Apache Maven, hoac dung ban da dong goi san file JAR.
goto END

:BUILDFAIL
echo [LOI] Build Maven that bai. Xem thong bao loi phia tren.
goto END

:END
echo.
pause
endlocal
