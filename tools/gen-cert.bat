@echo off
setlocal enabledelayedexpansion

REM Create config directory if not exists
if not exist "backend\config" mkdir "backend\config"

REM Find LAN IP
for /f "tokens=4" %%a in ('route print ^| findstr 0.0.0.0 ^| findstr /v "0.0.0.0.*0.0.0.0"') do (
    set LAN_IP=%%a
    goto :found_ip
)

:found_ip
if "%LAN_IP%"=="" set LAN_IP=127.0.0.1

echo Detected LAN IP: %LAN_IP%
echo Generating self-signed certificate for SAN=ip:%LAN_IP%,dns:localhost ...

REM Remove old keystore if exists
if exist "backend\config\keystore.p12" del "backend\config\keystore.p12"

keytool -genkeypair -alias qrae -keyalg RSA -keysize 2048 -validity 825 -storetype PKCS12 -keystore backend\config\keystore.p12 -storepass changeit -dname "CN=qr-attend-exam" -ext "SAN=ip:%LAN_IP%,dns:localhost,ip:127.0.0.1"

echo Done. Keystore created at backend\config\keystore.p12 with password 'changeit'.
