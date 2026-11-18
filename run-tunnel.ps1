# run-tunnel.ps1: Start Cloudflare Tunnel, capture HTTPS URL, write to runtime/public-url.txt (S1)
$ErrorActionPreference = "Continue"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

Write-Host "============================================================================" -ForegroundColor Cyan
Write-Host "[S1] Khoi dong Cloudflare Quick Tunnel HTTPS cho QR-Attend-Exam (cong 8088)" -ForegroundColor Green
Write-Host "============================================================================" -ForegroundColor Cyan

$baseDir = $PSScriptRoot
if (-not $baseDir) { $baseDir = Get-Location }
Set-Location $baseDir

if (-not (Test-Path (Join-Path $baseDir "runtime"))) {
    New-Item -ItemType Directory -Path (Join-Path $baseDir "runtime") -Force | Out-Null
}
if (-not (Test-Path (Join-Path $baseDir "backend/runtime"))) {
    New-Item -ItemType Directory -Path (Join-Path $baseDir "backend/runtime") -Force | Out-Null
}

# 1. Tim cloudflared (uu tien tools\cloudflared.exe, tiep theo PATH, neu chua co thi tu dong tai)
$cfExe = $null
$localCf = Join-Path $baseDir "tools\cloudflared.exe"
if (Test-Path $localCf) {
    $cfExe = $localCf
} else {
    $cmd = Get-Command cloudflared -ErrorAction SilentlyContinue
    if ($cmd) {
        $cfExe = $cmd.Source
    }
}

if (-not $cfExe) {
    Write-Host "[*] Chua tim thay cloudflared.exe. Dang tu dong tai phien ban chinh thuc tu Cloudflare..." -ForegroundColor Yellow
    $toolsDir = Join-Path $baseDir "tools"
    if (-not (Test-Path $toolsDir)) { New-Item -ItemType Directory -Path $toolsDir -Force | Out-Null }
    $downloadUrl = "https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-windows-amd64.exe"
    try {
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12 -bor [Net.SecurityProtocolType]::Tls13
        Invoke-WebRequest -Uri $downloadUrl -OutFile $localCf -TimeoutSec 60
        if (Test-Path $localCf) {
            $cfExe = $localCf
            Write-Host "[OK] Da tai thanh cong cloudflared vao tools\cloudflared.exe!" -ForegroundColor Green
        }
    } catch {
        Write-Host "[CANH BAO] Khong the tu dong tai cloudflared: $($_.Exception.Message)" -ForegroundColor Red
        Write-Host "Vui long kiem tra ket noi mang hoac cai dat theo docs/10-tunnel-setup.md" -ForegroundColor Yellow
        Write-Host "Nhan Enter de thoat..."
        Read-Host | Out-Null
        exit 1
    }
}

$logFile = Join-Path $baseDir "runtime/cloudflared.log"
if (Test-Path $logFile) { Remove-Item $logFile -Force }

Write-Host "Dang ket noi Cloudflare tunnel toi http://localhost:8088 bang $cfExe ..." -ForegroundColor Yellow

$proc = Start-Process -FilePath $cfExe -ArgumentList "tunnel --protocol http2 --url http://localhost:8088" -RedirectStandardError $logFile -NoNewWindow -PassThru

$foundUrl = $null
$timeoutSeconds = 25
$start = Get-Date

while ((Get-Date) - $start -lt [TimeSpan]::FromSeconds($timeoutSeconds)) {
    if (Test-Path $logFile) {
        $content = Get-Content $logFile -Raw -ErrorAction SilentlyContinue
        if ($content -match '(https:\/\/[a-zA-Z0-9\-]+\.trycloudflare\.com)') {
            $foundUrl = $matches[1]
            break
        }
    }
    Start-Sleep -Milliseconds 500
}

if ($foundUrl) {
    Set-Content -Path "runtime/public-url.txt" -Value $foundUrl -Encoding UTF8
    Set-Content -Path "backend/runtime/public-url.txt" -Value $foundUrl -Encoding UTF8
    try {
        $body = @{ url = $foundUrl } | ConvertTo-Json
        Invoke-RestMethod -Uri "http://localhost:8088/api/v1/public/tunnel-url" -Method Post -ContentType "application/json" -Body $body -TimeoutSec 3 | Out-Null
        Write-Host "  [AUTO-SYNC] Da cap nhat truc tiep vao backend Spring Boot dang chay tren cong 8088!" -ForegroundColor Green
    } catch {
        # Backend not running yet or starting
    }
    Write-Host ""
    Write-Host "============================================================================" -ForegroundColor Green
    Write-Host "  DA KHOI TAO THANH CONG TUNNEL HTTPS:" -ForegroundColor Green
    Write-Host "  $foundUrl" -ForegroundColor White -BackgroundColor DarkGreen
    Write-Host ""
    Write-Host "  Da ghi vao file: runtime/public-url.txt (Backend tu dong nhan URL nay)" -ForegroundColor Cyan
    Write-Host "  Cac link thi, diem danh, ma QR se tu dong truyen dia chi nay cho sinh vien!" -ForegroundColor Cyan
    Write-Host "  Bien moi truong: PUBLIC_BASE_URL=$foundUrl" -ForegroundColor Yellow
    Write-Host "============================================================================" -ForegroundColor Green
    Write-Host "Nhan Ctrl+C de dung tunnel khi ket thuc ca thi." -ForegroundColor Gray
} else {
    Write-Host "[CANH BAO] Chua bat duoc URL tu cloudflared sau $timeoutSeconds s. Hay kiem tra $logFile" -ForegroundColor Yellow
    Write-Host "Nhan Enter de thoat..."
    Read-Host | Out-Null
    exit 1
}

try {
    $proc.WaitForExit()
} finally {
    if (Test-Path "runtime/public-url.txt") {
        Remove-Item "runtime/public-url.txt" -Force -ErrorAction SilentlyContinue
    }
    if (Test-Path "backend/runtime/public-url.txt") {
        Remove-Item "backend/runtime/public-url.txt" -Force -ErrorAction SilentlyContinue
    }
    try {
        Invoke-RestMethod -Uri "http://localhost:8088/api/v1/public/tunnel-url" -Method Post -ContentType "application/json" -Body (@{ url = "reset" } | ConvertTo-Json) -TimeoutSec 2 | Out-Null
    } catch {}
    Write-Host "`n[TUNNEL DA DUNG] Da khoi phuc backend ve dia chi mang LAN mac dinh." -ForegroundColor Yellow
}
