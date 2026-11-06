# =================================================================
#   QR Attend & Exam - Khoi dong he thong noi bo (LAN)
#   Cach dung:
#     .\run-local.ps1           Chay he thong (tu xin quyen Administrator qua UAC)
#     .\run-local.ps1 -Check    Chi kiem tra moi truong, KHONG bat server
#     .\run-local.ps1 -Build    Build lai JAR bang Maven roi chay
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
    Read-Host "Nhan Enter de thoat..." | Out-Null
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

# 3. Cong 8088 va MySQL 3306
function Test-Listening([int]$p) {
    try { return [bool](Get-NetTCPConnection -State Listen -LocalPort $p -ErrorAction Stop) } catch { return $false }
}
$portBusy = Test-Listening $port
if (Test-Listening 3306) {
    Write-Host "[OK] MySQL dang chay o cong 3306." -ForegroundColor Green
} else {
    Write-Host "[CANH BAO] Khong thay MySQL dang chay o cong 3306. Hay bat MySQL / XAMPP truoc." -ForegroundColor Yellow
}

# 3b. Face service (Python 8099)
$facePortBusy = Test-Listening 8099
if ($facePortBusy) {
    Write-Host "[OK] Face service (Python) dang chay o cong 8099." -ForegroundColor Green
} else {
    $faceVenvPython = Join-Path $PSScriptRoot "face-service\.venv\Scripts\python.exe"
    if (Test-Path $faceVenvPython) {
        if (-not $Check) {
            Write-Host "[*] Dang khoi dong Face service (Python) tren cong 8099..." -ForegroundColor Yellow
            $faceDir = Join-Path $PSScriptRoot "face-service"
            Start-Process -FilePath $faceVenvPython -ArgumentList "-m", "uvicorn", "main:app", "--host", "127.0.0.1", "--port", "8099" -WorkingDirectory $faceDir -WindowStyle Hidden
            Start-Sleep -Seconds 2
            if (Test-Listening 8099) {
                Write-Host "[OK] Face service da san sang tren http://127.0.0.1:8099" -ForegroundColor Green
            } else {
                Write-Host "[i] Face service dang khoi dong..." -ForegroundColor Yellow
            }
        } else {
            Write-Host "[i] Face service chua bat, se tu dong khoi dong khi chay." -ForegroundColor Yellow
        }
    } else {
        Write-Host "[CANH BAO] Chua co moi truong Python face-service. Chay run-face-service.bat de cai dat." -ForegroundColor Yellow
    }
}

$hasJar = Test-Path $jarPath
$hasMvn = [bool](Get-Command mvn -ErrorAction SilentlyContinue)

if ($Check) {
    Write-Host ""
    Write-Host "------------------------- KET QUA KIEM TRA -------------------------"
    if ($isAdmin) { Write-Host "[OK] Dang chay voi quyen Administrator." -ForegroundColor Green }
    else { Write-Host "[i] Khong phai Administrator. Van chay duoc." -ForegroundColor Yellow }
    if ($hasJar) { Write-Host "[OK] Co file JAR: $(Join-Path $backendDir $jarPath)" -ForegroundColor Green }
    else { Write-Host "[!] Chua co file JAR. Se chay qua Maven, hoac dung -Build." -ForegroundColor Yellow }
    if ($hasMvn) { Write-Host "[OK] Co Maven mvn" -ForegroundColor Green }
    else { Write-Host "[i] Khong co Maven mvn. Khong sao neu da co file JAR." -ForegroundColor Yellow }
    if ($portBusy) { Write-Host "[!] Cong $port dang bi chiem (app co the da chay roi)." -ForegroundColor Yellow }
    else { Write-Host "[OK] Cong $port dang trong." -ForegroundColor Green }
    Write-Host ""
    Write-Host "Kiem tra xong, server CHUA duoc bat."
    Stop-Script 0
}

if ($portBusy) {
    Write-Host "[LOI] Cong $port dang bi chiem nen khong the khoi dong them mot ban nua." -ForegroundColor Red
    Write-Host "      Neu app da chay san, mo trinh duyet: http://localhost:$port" -ForegroundColor Yellow
    Stop-Script 1
}

# 4. Build neu duoc yeu cau
if ($Build) {
    if (-not $hasMvn) {
        Write-Host "[LOI] Khong tim thay Maven (mvn) trong PATH!" -ForegroundColor Red
        Stop-Script 1
    }
    Write-Host "[*] Dang build JAR bang Maven (lan dau co the mat vai phut)..." -ForegroundColor Yellow
    mvn -DskipTests package
    if ($LASTEXITCODE -ne 0) {
        Write-Host "[LOI] Build Maven that bai. Xem thong bao loi phia tren." -ForegroundColor Red
        Stop-Script 1
    }
    $hasJar = Test-Path $jarPath
}

# 5. Chay
$exitCode = 0
if ($hasJar) {
    Write-Host "[*] Chay goi JAR da dong goi: java -jar $jarPath" -ForegroundColor Green
    Write-Host "[*] Sau khi khoi dong, mo trinh duyet: http://localhost:$port" -ForegroundColor Cyan
    Write-Host "=================================================================" -ForegroundColor Cyan
    Write-Host ""
    java -jar $jarPath
    $exitCode = $LASTEXITCODE
} else {
    if (-not $hasMvn) {
        Write-Host "[LOI] Khong co file JAR va cung khong tim thay Maven (mvn) trong PATH!" -ForegroundColor Red
        Stop-Script 1
    }
    Write-Host "[*] Chua co file JAR, chay qua Maven: mvn spring-boot:run" -ForegroundColor Yellow
    Write-Host "[*] Sau khi khoi dong, mo trinh duyet: http://localhost:$port" -ForegroundColor Cyan
    Write-Host "=================================================================" -ForegroundColor Cyan
    Write-Host ""
    mvn spring-boot:run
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
