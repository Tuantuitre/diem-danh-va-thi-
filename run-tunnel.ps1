# run-tunnel.ps1: Start Cloudflare Tunnel, capture HTTPS URL, write to runtime/public-url.txt (S1)
$ErrorActionPreference = "Continue"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

Write-Host "============================================================================" -ForegroundColor Cyan
Write-Host "[S1] Khoi dong Cloudflare Quick Tunnel HTTPS cho QR-Attend-Exam (cong 8088)" -ForegroundColor Green
Write-Host "============================================================================" -ForegroundColor Cyan

if (-not (Test-Path "runtime")) {
    New-Item -ItemType Directory -Path "runtime" -Force | Out-Null
}

# Check cloudflared installed
$cf = Get-Command cloudflared -ErrorAction SilentlyContinue
if (-not $cf) {
    Write-Host "[CANH BAO] Khong tim thay lenh 'cloudflared'. Vui long cai dat theo docs/10-tunnel-setup.md" -ForegroundColor Red
    exit 1
}

$logFile = "runtime/cloudflared.log"
if (Test-Path $logFile) { Remove-Item $logFile -Force }

Write-Host "Dang ket noi Cloudflare tunnel toi http://localhost:8088 ..." -ForegroundColor Yellow

$proc = Start-Process -FilePath "cloudflared" -ArgumentList "tunnel --url http://localhost:8088" -RedirectStandardError $logFile -NoNewWindow -PassThru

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
}

try {
    $proc.WaitForExit()
} finally {
    if (Test-Path "runtime/public-url.txt") {
        Remove-Item "runtime/public-url.txt" -Force -ErrorAction SilentlyContinue
    }
    try {
        Invoke-RestMethod -Uri "http://localhost:8088/api/v1/public/tunnel-url" -Method Post -ContentType "application/json" -Body (@{ url = "reset" } | ConvertTo-Json) -TimeoutSec 2 | Out-Null
    } catch {}
    Write-Host "`n[TUNNEL DA DUNG] Da khoi phuc backend ve dia chi mang LAN mac dinh." -ForegroundColor Yellow
}
