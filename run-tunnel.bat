@echo off
chcp 65001 >nul
setlocal
echo ============================================================================
echo [R7.1] Khoi dong Cloudflare Quick Tunnel HTTPS cho QR-Attend-Exam (cong 8088)
echo Luu y: Hay copy URL https://xxxx.trycloudflare.com in ra ben duoi
echo va dat bien moi truong APP_PUBLIC_BASE_URL hoac dan vao trang /diag!
echo ============================================================================
cloudflared tunnel --url http://localhost:8088
