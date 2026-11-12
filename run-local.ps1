# =================================================================
#   QR Attend & Exam - Khoi dong he thong noi bo (LAN)
#   Cach dung:
#     .\run-local.ps1           Chay he thong (tu xin quyen Administrator qua UAC)
#     .\run-local.ps1 -Check    Chi kiem tra moi truong, KHONG bat server
#     .\run-local.ps1 -Build    Build lai JAR bang Maven/Wrapper roi chay
#   Chuot phai file .ps1 -> "Run with PowerShell". Neu bi chan ExecutionPolicy, dung run-local.bat.
# =================================================================
param(
    [switch]$Check,
    [switch]$Build,
    [switch]$NoElevate
)

$host.UI.RawUI.WindowTitle = "QR Attend & Exam - LAN Server"
$port = 8088
$jarPath = "target\qr-attend-exam-1.0.0-SNAPSHOT.jar"

function Stop-Script([int]$code) {
    Write-Host ""
    if (-not $env:NO_PAUSE -and [Environment]::UserInteractive) {
        Read-Host "Nhan Enter de thoat..." | Out-Null
    }
    exit $code
}

# 0. Tu xin quyen Administrator (UAC) va bo qua ExecutionPolicy cho lan chay nay
$isAdmin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $isAdmin -and -not $NoElevate -and -not $Check) {
    $argList = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', "`"$PSCommandPath`"")
    if ($Build) { $argList += '-Build' }
    try {
        Start-Process -FilePath 'powershell.exe' -ArgumentList $argList -Verb RunAs -ErrorAction Stop
        exit 0
    } catch {
        Write-Host "[i] Khong duoc cap quyen Administrator, chay tiep voi quyen thuong." -ForegroundColor Yellow
    }
}

Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  QR Attend & Exam - Khoi dong he thong noi bo (LAN)" -ForegroundColor Cyan
Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host ""

# 1. Kiem tra Java
if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    Write-Host "[LOI] Khong tim thay Java tren he thong!" -ForegroundColor Red
    Write-Host "Vui long cai dat Java 17 hoac 21 tro len va them vao PATH." -ForegroundColor Yellow
    Stop-Script 1
}
Write-Host "[OK] Da tim thay Java:" -ForegroundColor Green
cmd /c "java -version 2>&1" | Select-Object -First 1

# 2. Thu muc backend
$backendDir = Join-Path $PSScriptRoot "backend"
if (-not (Test-Path $backendDir)) {
    Write-Host "[LOI] Khong tim thay thu muc backend tai: $backendDir" -ForegroundColor Red
    Stop-Script 1
}
Set-Location $backendDir

# 3. Kiem tra cong 8088
function Test-Listening([int]$p) {
    try { return [bool](Get-NetTCPConnection -State Listen -LocalPort $p -ErrorAction Stop) } catch { return $false }
}
$portBusy = Test-Listening $port

# 4. Kiem tra va ho tro MySQL (cong 3306)
$mysqlExe = $null
if (Test-Path "C:\xampp\mysql\bin\mysql.exe") {
    $mysqlExe = "C:\xampp\mysql\bin\mysql.exe"
} elseif (Get-Command mysql -ErrorAction SilentlyContinue) {
    $mysqlExe = "mysql"
}

$mysqlRunning = Test-Listening 3306
if (-not $mysqlRunning) {
    $xamppMysqld = "C:\xampp\mysql\bin\mysqld.exe"
    $xamppIni = "C:\xampp\mysql\bin\my.ini"
    if ((Test-Path $xamppMysqld) -and (Test-Path $xamppIni)) {
        Write-Host "[*] Phat hien XAMPP MySQL chua bat. Dang tu dong khoi dong MySQL..." -ForegroundColor Yellow
        Start-Process -FilePath $xamppMysqld -ArgumentList "--defaults-file=$xamppIni", "--standalone" -WindowStyle Hidden
        Start-Sleep -Seconds 3
        $mysqlRunning = Test-Listening 3306
        if ($mysqlRunning) {
            Write-Host "[OK] Da tu dong khoi dong XAMPP MySQL thanh cong tren cong 3306." -ForegroundColor Green
        } else {
            Write-Host "[CANH BAO] Khong the tu dong khoi dong mysqld.exe. Vui long bat qua XAMPP Control Panel." -ForegroundColor Yellow
        }
    } else {
        Write-Host "[CANH BAO] Khong thay MySQL dang chay o cong 3306. Hay bat MySQL / XAMPP truoc." -ForegroundColor Yellow
    }
} else {
    Write-Host "[OK] MySQL dang chay o cong 3306." -ForegroundColor Green
}

# 4b. Tu dong xac thuc mat khau root MySQL (rong "" hoac 123456)
$dbPass = ""
$mysqlAuthArgs = @("-u", "root")
if ($mysqlExe -and $mysqlRunning) {
    $testEmpty = & $mysqlExe -u root -e "SELECT 1;" 2>&1
    if ($LASTEXITCODE -eq 0) {
        $dbPass = ""
        $mysqlAuthArgs = @("-u", "root")
        Write-Host "[OK] MySQL xac thuc: user root voi mat khau rong (chuan XAMPP)." -ForegroundColor Green
    } else {
        $testPass = & $mysqlExe -u root -p123456 -e "SELECT 1;" 2>&1
        if ($LASTEXITCODE -eq 0) {
            $dbPass = "123456"
            $mysqlAuthArgs = @("-u", "root", "-p123456")
            Write-Host "[OK] MySQL xac thuc: user root voi mat khau 123456." -ForegroundColor Green
        } else {
            Write-Host "[CANH BAO] Khong the dang nhap MySQL root voi mat khau rong hoac 123456." -ForegroundColor Yellow
        }
    }

    # 4c. Kiem tra database qr_attend_exam va bang users da co chua
    $testDb = & $mysqlExe $mysqlAuthArgs -e "USE qr_attend_exam; SELECT 1 FROM users LIMIT 1;" 2>&1
    if ($LASTEXITCODE -ne 0) {
        Write-Host "[*] Database qr_attend_exam chua co hoac chua co bang users." -ForegroundColor Yellow
        Write-Host "[*] Dang tu dong tao cau truc tu database\schema.sql..." -ForegroundColor Yellow
        $schemaPath = Join-Path $PSScriptRoot "database\schema.sql"
        if (Test-Path $schemaPath) {
            cmd /c "`"$mysqlExe`" $($mysqlAuthArgs -join ' ') < `"$schemaPath`""
            if ($LASTEXITCODE -eq 0) {
                Write-Host "[OK] Da tao thanh cong database qr_attend_exam!" -ForegroundColor Green
                $samplePath = Join-Path $PSScriptRoot "database\sample-data.sql"
                if (Test-Path $samplePath) {
                    Write-Host "[*] Dang nap du lieu mau tu database\sample-data.sql..." -ForegroundColor Yellow
                    cmd /c "`"$mysqlExe`" $($mysqlAuthArgs -join ' ') qr_attend_exam < `"$samplePath`""
                    if ($LASTEXITCODE -eq 0) {
                        Write-Host "[OK] Da nap du lieu mau: gv01 / 123456, admin / 123456." -ForegroundColor Green
                    }
                }
            }
        }
    }
}

# 5. Face service (Python 8099) - Non-blocking
$facePortBusy = Test-Listening 8099
if ($facePortBusy) {
    Write-Host "[OK] Face service (Python) dang chay o cong 8099." -ForegroundColor Green
} else {
    $faceBat = Join-Path $PSScriptRoot "run-face-service.bat"
    $hasPython = [bool](Get-Command python -ErrorAction SilentlyContinue) -or (Test-Path (Join-Path $PSScriptRoot "face-service\.venv\Scripts\python.exe"))
    if ($hasPython -and (Test-Path $faceBat)) {
        if (-not $Check) {
            Write-Host "[*] Dang khoi dong Face service trong cua so nen (cong 8099)..." -ForegroundColor Yellow
            Start-Process -FilePath "cmd.exe" -ArgumentList "/c", "`"$faceBat`"" -WindowStyle Minimized
            Start-Sleep -Seconds 2
            if (Test-Listening 8099) {
                Write-Host "[OK] Face service da san sang tren http://127.0.0.1:8099" -ForegroundColor Green
            } else {
                Write-Host "[i] Face service dang khoi dong ngam (backend van chay binh thuong)." -ForegroundColor Yellow
            }
        } else {
            Write-Host "[i] Face service chua bat, se tu dong khoi dong khi chay." -ForegroundColor Yellow
        }
    } else {
        Write-Host "[CANH BAO] Khong tim thay Python. Face verification se tam tat (backend van chay binh thuong)." -ForegroundColor Yellow
    }
}

# 6. Maven & JAR check
$hasJar = Test-Path $jarPath
$mvnCmd = $null
if (Test-Path "mvnw.cmd") {
    $mvnCmd = ".\mvnw.cmd"
} elseif (Test-Path "$backendDir\mvnw.cmd") {
    $mvnCmd = "$backendDir\mvnw.cmd"
} elseif (Get-Command mvn -ErrorAction SilentlyContinue) {
    $mvnCmd = "mvn"
}
$hasMvn = ($mvnCmd -ne $null)

# 7. Phat hien IP LAN thuc te & dong bo runtime/public-url.txt
$lanIp = (Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue | Where-Object { 
    $_.IPAddress -notmatch '^(127\.|169\.254\.)' -and ($_.IPAddress -match '^(192\.168\.|10\.|172\.(1[6-9]|2[0-9]|3[01])\.)') 
} | Select-Object -ExpandProperty IPAddress -First 1)

$runtimeDir = Join-Path $PSScriptRoot "runtime"
$backendRuntimeDir = Join-Path $backendDir "runtime"
if (-not (Test-Path $runtimeDir)) { New-Item -ItemType Directory -Path $runtimeDir -Force | Out-Null }
if (-not (Test-Path $backendRuntimeDir)) { New-Item -ItemType Directory -Path $backendRuntimeDir -Force | Out-Null }

$publicUrlFile = Join-Path $runtimeDir "public-url.txt"
$activeUrl = $null
if (Test-Path $publicUrlFile) {
    $activeUrl = (Get-Content $publicUrlFile -Raw -ErrorAction SilentlyContinue).Trim()
}
if ([string]::IsNullOrWhiteSpace($activeUrl)) {
    if ($lanIp) {
        $activeUrl = "http://${lanIp}:${port}"
    } else {
        $activeUrl = "http://localhost:${port}"
    }
    Set-Content -Path $publicUrlFile -Value $activeUrl -Encoding UTF8
    Set-Content -Path (Join-Path $backendRuntimeDir "public-url.txt") -Value $activeUrl -Encoding UTF8
}

if ($Check) {
    Write-Host ""
    Write-Host "------------------------- KET QUA KIEM TRA -------------------------"
    if ($isAdmin) { Write-Host "[OK] Dang chay voi quyen Administrator." -ForegroundColor Green }
    else { Write-Host "[i] Khong phai Administrator. Van chay duoc." -ForegroundColor Yellow }
    if ($hasJar) { Write-Host "[OK] Co file JAR: $(Join-Path $backendDir $jarPath)" -ForegroundColor Green }
    else { Write-Host "[!] Chua co file JAR. Se chay qua Maven, hoac dung -Build." -ForegroundColor Yellow }
    if ($hasMvn) { Write-Host "[OK] Co Maven / Maven Wrapper: $mvnCmd" -ForegroundColor Green }
    else { Write-Host "[!] Khong co Maven mvn hoac mvnw.cmd." -ForegroundColor Yellow }
    if ($portBusy) { Write-Host "[!] Cong $port dang bi chiem (app co the da chay roi)." -ForegroundColor Yellow }
    else { Write-Host "[OK] Cong $port dang trong." -ForegroundColor Green }
    if ($mysqlRunning) { Write-Host "[OK] MySQL dang chay o cong 3306." -ForegroundColor Green }
    else { Write-Host "[!] MySQL chua chay o cong 3306." -ForegroundColor Yellow }
    if ($facePortBusy) { Write-Host "[OK] Face service dang chay o cong 8099." -ForegroundColor Green }
    if ($lanIp) { Write-Host "[OK] Dia chi IP mang LAN: $lanIp" -ForegroundColor Green }
    if ($activeUrl) { Write-Host "[OK] Public URL: $activeUrl" -ForegroundColor Green }
    Write-Host ""
    Write-Host "Kiem tra xong, server CHUA duoc bat."
    Stop-Script 0
}

if ($portBusy) {
    Write-Host "[LOI] Cong $port dang bi chiem nen khong the khoi dong them mot ban nua." -ForegroundColor Red
    Write-Host "      Neu app da chay san, mo trinh duyet: http://localhost:$port" -ForegroundColor Yellow
    Stop-Script 1
}

# 8. Build neu duoc yeu cau
if ($Build) {
    if (-not $hasMvn) {
        Write-Host "[LOI] Khong tim thay Maven (mvn) trong PATH va khong co mvnw.cmd!" -ForegroundColor Red
        Stop-Script 1
    }
    Write-Host "[*] Dang build JAR bang Maven / Wrapper ($mvnCmd) (lan dau co the mat vai phut)..." -ForegroundColor Yellow
    & $mvnCmd -DskipTests package
    if ($LASTEXITCODE -ne 0) {
        Write-Host "[LOI] Build Maven that bai. Xem thong bao loi phia tren." -ForegroundColor Red
        Stop-Script 1
    }
    $hasJar = Test-Path $jarPath
}

# 9. Chay ung dung
Write-Host ""
Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  [OK] HE THONG QR ATTEND & EXAM SAN SANG!" -ForegroundColor Green
Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  [*] May chu (Localhost): http://localhost:$port" -ForegroundColor White
if ($lanIp) {
    Write-Host "  [*] Mang noi bo (LAN)  : http://${lanIp}:${port}" -ForegroundColor Yellow
}
if ($activeUrl) {
    Write-Host "  [*] Public URL hien tai: $activeUrl" -ForegroundColor Cyan
}
Write-Host ""
Write-Host "  [i] Dung dien thoai ket noi cung Wi-Fi/LAN de quet QR diem danh & thi!" -ForegroundColor White
Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host ""

$env:SPRING_DATASOURCE_PASSWORD = $dbPass
$exitCode = 0
if ($hasJar) {
    java -jar $jarPath "--spring.datasource.password=$dbPass"
    $exitCode = $LASTEXITCODE
} else {
    if (-not $hasMvn) {
        Write-Host "[LOI] Khong co file JAR va khong tim thay Maven (mvn / mvnw.cmd) tren he thong!" -ForegroundColor Red
        Stop-Script 1
    }
    Write-Host "[*] Chua co file JAR, chay qua Maven: $mvnCmd spring-boot:run" -ForegroundColor Yellow
    & $mvnCmd spring-boot:run "-Dspring-boot.run.arguments=--spring.datasource.password=$dbPass"
    $exitCode = $LASTEXITCODE
}

Write-Host ""
Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "Ung dung da dung lai. Ma thoat: $exitCode" -ForegroundColor Yellow
if ($exitCode -ne 0) {
    Write-Host "Neu thay loi ket noi database: kiem tra MySQL o cong 3306, DB qr_attend_exam, user root." -ForegroundColor Yellow
}
Write-Host "=================================================================" -ForegroundColor Cyan
Stop-Script $exitCode
