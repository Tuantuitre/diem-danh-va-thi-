@echo off
setlocal EnableExtensions
title QR Attend ^& Exam - LAN Server

REM Tat QuickEdit Mode cua Windows CMD de tranh chuot click vao cua so lam treo stdout
powershell -NoProfile -ExecutionPolicy Bypass -Command "$h=[System.IntPtr]::Zero; Add-Type -TypeDefinition 'using System; using System.Runtime.InteropServices; public class WinCon { [DllImport(\"kernel32.dll\")] public static extern IntPtr GetStdHandle(int n); [DllImport(\"kernel32.dll\")] public static extern bool GetConsoleMode(IntPtr h, out uint m); [DllImport(\"kernel32.dll\")] public static extern bool SetConsoleMode(IntPtr h, uint m); public static void Fix() { IntPtr h = GetStdHandle(-10); uint m; if (GetConsoleMode(h, out m)) { SetConsoleMode(h, m & ~0x0040u); } } }'; [WinCon]::Fix()" >nul 2>&1

REM =================================================================
REM  Cach dung:
REM    run-local.bat           Chay he thong (dup chuot, hoac chuot phai - Run as administrator)
REM    run-local.bat check     Chi kiem tra moi truong (Java, MySQL, cong 8088, JAR), KHONG bat server
REM    run-local.bat seed      Nap lai du lieu mau (gv01, Le Anh Tuan, de thi, diem danh) vao MySQL
REM    run-local.bat build     Build lai JAR bang Maven/Maven Wrapper roi chay
REM  Luu y: file nay phai de dinh dang CRLF va chi chua ky tu ASCII.
REM =================================================================

set "PORT=8088"
set "JARNAME=target\qr-attend-exam-1.0.0-SNAPSHOT.jar"
set "MODE=%~1"
set "RC=0"
set "PORTBUSY="
set "HASJAR="
set "HASMVN="
set "MVN_CMD="
set "MYSQL_EXE="
set "MYSQL_AUTH="
set "DB_PASS="
set "LAN_IP="

echo =================================================================
echo   QR Attend ^& Exam - Khoi dong he thong noi bo [LAN]
echo =================================================================
echo.

REM 1. Kiem tra Java
where java >nul 2>&1
if errorlevel 1 goto NOJAVA
echo [OK] Da tim thay Java:
java -version 2>&1 | findstr /i "version"

REM 2. Chuyen vao thu muc backend (chay duoc ca khi Run as Administrator)
cd /d "%~dp0backend" 2>nul
if errorlevel 1 goto NOBACKEND

REM 3. Kiem tra cong 8088 co bi chiem khong
netstat -ano | findstr /R /C:":%PORT% .*LISTENING" >nul 2>&1
if not errorlevel 1 set "PORTBUSY=1"

REM 4. Tim Maven hoac Maven Wrapper (mvnw.cmd)
where mvn >nul 2>&1
if not errorlevel 1 (
    set "HASMVN=1"
    set "MVN_CMD=mvn"
) else (
    if exist "%~dp0backend\mvnw.cmd" (
        set "HASMVN=1"
        set "MVN_CMD=%~dp0backend\mvnw.cmd"
    )
)

REM 5. Kiem tra file JAR da dong goi san
if exist "%JARNAME%" set "HASJAR=1"

REM 6. Kiem tra va ho tro MySQL (cong 3306)
if exist "C:\xampp\mysql\bin\mysql.exe" set "MYSQL_EXE=C:\xampp\mysql\bin\mysql.exe"
if not defined MYSQL_EXE (
    where mysql >nul 2>&1
    if not errorlevel 1 set "MYSQL_EXE=mysql"
)

netstat -ano | findstr /R /C:":3306 .*LISTENING" >nul 2>&1
if errorlevel 1 (
    if exist "C:\xampp\mysql\bin\mysqld.exe" (
        echo [*] MySQL chua chay tren cong 3306. Dang tu dong khoi dong XAMPP MySQL...
        start "XAMPP-MySQL" /min "C:\xampp\mysql\bin\mysqld.exe" --defaults-file="C:\xampp\mysql\bin\my.ini" --standalone
        timeout /t 3 /nobreak >nul 2>&1
        netstat -ano | findstr /R /C:":3306 .*LISTENING" >nul 2>&1
        if not errorlevel 1 (
            echo [OK] Da tu dong bat XAMPP MySQL thanh cong tren cong 3306.
        ) else (
            echo [CANH BAO] Khong the tu dong bat mysqld.exe. Vui long mo XAMPP Control Panel va Start MySQL.
        )
    ) else (
        echo [CANH BAO] Khong thay MySQL dang chay o cong 3306. Hay bat MySQL / XAMPP truoc.
    )
) else (
    echo [OK] MySQL dang chay o cong 3306.
)

REM 6b. Tu dong xac thuc mat khau root MySQL (rong "" mac dinh XAMPP hoac 123456)
if defined MYSQL_EXE (
    "%MYSQL_EXE%" -u root -e "SELECT 1;" >nul 2>&1
    if not errorlevel 1 (
        set "DB_PASS="
        set "MYSQL_AUTH=-u root"
        echo [OK] MySQL xac thuc: user root voi mat khau rong [chuan XAMPP].
    ) else (
        "%MYSQL_EXE%" -u root -p123456 -e "SELECT 1;" >nul 2>&1
        if not errorlevel 1 (
            set "DB_PASS=123456"
            set "MYSQL_AUTH=-u root -p123456"
            echo [OK] MySQL xac thuc: user root voi mat khau 123456.
        ) else (
            echo [CANH BAO] Khong the dang nhap MySQL root voi mat khau rong hoac 123456.
        )
    )
)

REM 6c. Kiem tra co so du lieu qr_attend_exam va tai khoan mau gv01
if defined MYSQL_AUTH (
    "%MYSQL_EXE%" %MYSQL_AUTH% -e "USE qr_attend_exam; SELECT 1 FROM users LIMIT 1;" >nul 2>&1
    if errorlevel 1 (
        echo [*] Database qr_attend_exam chua khoi tao. Dang tu dong tao cau truc tu database\schema.sql...
        "%MYSQL_EXE%" %MYSQL_AUTH% < "%~dp0database\schema.sql"
        if not errorlevel 1 (
            echo [OK] Da khoi tao thanh cong database qr_attend_exam!
            echo [*] Dang nap du lieu mau khoi tao tu database\sample-data.sql...
            "%MYSQL_EXE%" %MYSQL_AUTH% qr_attend_exam < "%~dp0database\sample-data.sql"
            if not errorlevel 1 (
                echo [OK] Da nap du lieu mau: gv01 / 123456, admin / 123456.
            )
        )
    ) else (
        "%MYSQL_EXE%" %MYSQL_AUTH% -e "USE qr_attend_exam; SELECT 1 FROM users WHERE username='gv01' LIMIT 1;" >nul 2>&1
        if errorlevel 1 (
            echo [*] Phat hien thieu tai khoan mau gv01. Dang bo sung tu database\sample-data.sql...
            "%MYSQL_EXE%" %MYSQL_AUTH% qr_attend_exam < "%~dp0database\sample-data.sql" >nul 2>&1
            if not errorlevel 1 echo [OK] Da nap bo sung tai khoan mau: gv01 / 123456, admin / 123456.
        )
    )
)

REM 7. Kiem tra va khoi dong Face Service (Python - cong 8099) KHONG BI CHAN (Non-blocking)
netstat -ano | findstr /R /C:":8099 .*LISTENING" >nul 2>&1
if not errorlevel 1 (
    echo [OK] Face service Python dang chay o cong 8099.
    goto FACE_SERVICE_DONE
)
if /i "%MODE%"=="check" goto FACE_SERVICE_DONE
if /i "%MODE%"=="seed" goto FACE_SERVICE_DONE

set "PY_READY="
where python >nul 2>&1 && set "PY_READY=1"
if exist "%~dp0face-service\.venv\Scripts\python.exe" set "PY_READY=1"

if not defined PY_READY goto FACE_NO_PY

echo [*] Dang khoi dong Face service trong cua so nen [cong 8099]...
start "QR-Face-Service" /min cmd /c call "%~dp0run-face-service.bat"
set /a FACE_WAIT=0
:FACE_WAIT_LOOP
ping -n 2 127.0.0.1 >nul
netstat -ano | findstr /R /C:":8099 .*LISTENING" >nul 2>&1
if not errorlevel 1 goto FACE_UP
set /a FACE_WAIT+=1
if %FACE_WAIT% LSS 20 goto FACE_WAIT_LOOP
echo [CANH BAO] Face service CHUA chay sau 20 giay. Mo cua so "QR-Face-Service" de xem loi,
echo            hoac chay tay: run-face-service.bat. Nhan dien khuon mat se bao "tam ngung".
goto FACE_SERVICE_DONE

:FACE_UP
echo [OK] Face service da san sang tren http://127.0.0.1:8099
goto FACE_SERVICE_DONE

:FACE_NO_PY
echo [CANH BAO] Khong tim thay Python. Face verification se tam tat [backend van chay binh thuong].

:FACE_SERVICE_DONE

REM 8. Tu dong phat hien IP LAN thuc te va dong bo runtime\public-url.txt
for /f "usebackq tokens=*" %%i in (`powershell -NoProfile -ExecutionPolicy Bypass -Command "$ip = (Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue | Where-Object { $_.IPAddress -notmatch '^(127\.|169\.254\.)' -and ($_.IPAddress -match '^(192\.168\.|10\.|172\.(1[6-9]|2[0-9]|3[01])\.)') } | Select-Object -ExpandProperty IPAddress -First 1); if ($ip) { Write-Output $ip }"`) do set "LAN_IP=%%i"

if not defined LAN_IP (
    for /f "tokens=2 delims=:" %%a in ('ipconfig ^| findstr /i "IPv4" ^| findstr /v "127.0.0.1"') do (
        if not defined LAN_IP for /f "tokens=1" %%b in ("%%a") do set "LAN_IP=%%b"
    )
)

if not exist "%~dp0runtime" mkdir "%~dp0runtime" 2>nul
if not exist "%~dp0backend\runtime" mkdir "%~dp0backend\runtime" 2>nul

set "ACTIVE_URL="
if exist "%~dp0runtime\public-url.txt" (
    set /p ACTIVE_URL=<"%~dp0runtime\public-url.txt"
)
if "%ACTIVE_URL%"=="ECHO is off." set "ACTIVE_URL="
if "%ACTIVE_URL%"=="ECHO is on." set "ACTIVE_URL="
if not defined ACTIVE_URL (
    if defined LAN_IP (
        set "ACTIVE_URL=http://%LAN_IP%:%PORT%"
    ) else (
        set "ACTIVE_URL=http://localhost:%PORT%"
    )
)
if defined ACTIVE_URL (
    if not exist "%~dp0runtime\public-url.txt" (
        > "%~dp0runtime\public-url.txt" echo %ACTIVE_URL%
        > "%~dp0backend\runtime\public-url.txt" echo %ACTIVE_URL% 2>nul
    )
)

if /i "%MODE%"=="check" goto CHECK
if /i "%MODE%"=="seed" goto SEED
if defined PORTBUSY goto PORTBUSY_STOP
if /i "%MODE%"=="build" goto BUILD
if defined HASJAR goto RUN_JAR
if defined HASMVN goto RUN_MAVEN
goto NOMVN

:RUN_JAR
echo.
echo =================================================================
echo   [OK] HE THONG QR ATTEND ^& EXAM SAN SANG!
echo =================================================================
echo   [*] May chu [Localhost]: http://localhost:%PORT%
if defined LAN_IP echo   [*] Mang noi bo [LAN]  : http://%LAN_IP%:%PORT%
if defined ACTIVE_URL echo   [*] Public URL hien tai: %ACTIVE_URL%
echo.
echo   [i] Dung dien thoai ket noi cung Wi-Fi/LAN de quet QR diem danh ^& thi!
echo =================================================================
echo.
set "SPRING_DATASOURCE_PASSWORD=%DB_PASS%"
start "" "http://localhost:%PORT%/login"
java -jar "%JARNAME%" --spring.datasource.password="%DB_PASS%"
set "RC=%ERRORLEVEL%"
goto AFTER

:RUN_MAVEN
echo.
echo [*] Chua co file JAR, khoi dong qua %MVN_CMD%: spring-boot:run...
echo =================================================================
echo   [OK] HE THONG QR ATTEND ^& EXAM SAN SANG!
echo =================================================================
echo   [*] May chu [Localhost]: http://localhost:%PORT%
if defined LAN_IP echo   [*] Mang noi bo [LAN]  : http://%LAN_IP%:%PORT%
if defined ACTIVE_URL echo   [*] Public URL hien tai: %ACTIVE_URL%
echo.
echo   [i] Dung dien thoai ket noi cung Wi-Fi/LAN de quet QR diem danh ^& thi!
echo =================================================================
echo.
set "SPRING_DATASOURCE_PASSWORD=%DB_PASS%"
start "" "http://localhost:%PORT%/login"
call %MVN_CMD% spring-boot:run -Dspring-boot.run.arguments="--spring.datasource.password=%DB_PASS%"
set "RC=%ERRORLEVEL%"
goto AFTER

:SEED
echo.
echo =================================================================
echo   Nap du lieu mau vao MySQL [qr_attend_exam]
echo =================================================================
if not defined MYSQL_EXE (
    echo [LOI] Khong tim thay mysql.exe. Hay cai dat MySQL hoac bat XAMPP.
    goto AFTER
)
if not defined MYSQL_AUTH set "MYSQL_AUTH=-u root"
echo [*] Dang nap database\sample-data.sql bang %MYSQL_EXE%...
"%MYSQL_EXE%" %MYSQL_AUTH% qr_attend_exam < "%~dp0database\sample-data.sql"
if errorlevel 1 (
    echo [LOI] Nap du lieu mau that bai. Hay kiem tra MySQL da bat chua.
) else (
    echo [OK] Da nap du lieu mau thanh cong vao qr_attend_exam!
    echo [i] Tai khoan: gv01 / 123456, admin / 123456
    echo [i] Sinh vien: 20231243 - Le Anh Tuan [Lop CNTT-K18A, mon Cong nghe Java]
)
goto END

:BUILD
if not defined HASMVN goto NOMVN
echo.
echo [*] Dang build JAR bang %MVN_CMD% [lan dau co the mat vai phut]...
call %MVN_CMD% -DskipTests package
if errorlevel 1 goto BUILDFAIL
echo [OK] Build xong goi JAR.
set "HASJAR=1"
goto RUN_JAR

:CHECK
echo.
echo ------------------------- KET QUA KIEM TRA -------------------------
net session >nul 2>&1
if not errorlevel 1 echo [OK] Dang chay voi quyen Administrator.
if errorlevel 1 echo [i] Khong phai Administrator. Van chay duoc; chi can quyen admin neu Windows Firewall hoi mo cong.
if defined HASJAR echo [OK] Co file JAR: %CD%\%JARNAME%
if not defined HASJAR echo [!] Chua co file JAR. Se chay qua %MVN_CMD%, hoac dung: run-local.bat build
if defined HASMVN echo [OK] Co cong cu build: %MVN_CMD%
if not defined HASMVN echo [!] Khong co Maven mvn hoac mvnw.cmd.
if defined PORTBUSY echo [!] Cong %PORT% dang bi chiem
if not defined PORTBUSY echo [OK] Cong %PORT% dang trong.
netstat -ano | findstr /R /C:":3306 .*LISTENING" >nul 2>&1
if not errorlevel 1 (
    echo [OK] MySQL dang chay tren cong 3306.
    if defined MYSQL_AUTH echo [OK] MySQL xac thuc thanh cong [%MYSQL_AUTH%].
) else (
    echo [CANH BAO] MySQL chua bat tren cong 3306.
)
netstat -ano | findstr /R /C:":8099 .*LISTENING" >nul 2>&1
if not errorlevel 1 echo [OK] Face service Python dang chay o cong 8099.
if errorlevel 1 (
    if exist "%~dp0face-service\.venv\Scripts\python.exe" (
        echo [i] Face service chua bat, se tu dong khoi dong ngam khi chay run-local.bat.
    ) else (
        echo [i] Chua co moi truong Python face-service. Chay run-face-service.bat neu can xac thuc khuon mat.
    )
)
if defined LAN_IP echo [OK] Dia chi IP mang LAN: %LAN_IP%
if defined ACTIVE_URL echo [OK] Public URL dang dung: %ACTIVE_URL%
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
echo [LOI] Khong tim thay Maven hoac Maven Wrapper [mvnw.cmd], va chua co file JAR san.
echo Vui long kiem tra thu muc backend co pom.xml va mvnw.cmd.
goto END

:BUILDFAIL
echo [LOI] Build that bai. Xem thong bao loi phia tren.
goto END

:END
echo.
if not defined NO_PAUSE pause
endlocal
