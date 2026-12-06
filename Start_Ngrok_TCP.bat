@echo off
setlocal EnableDelayedExpansion
chcp 65001 >nul
title Tinh Linh Rong - Ngrok Online Setup ^& Launcher

set "NGROK_EXE=%~dp0tools\ngrok\ngrok.exe"
set "NGROK_CFG=%~dp0tools\ngrok\ngrok.yml"

if not exist "%NGROK_EXE%" (
    echo [LOI] Khong tim thay %NGROK_EXE% !
    pause
    exit /b 1
)

if exist "%NGROK_CFG%" (
    findstr /i "authtoken" "%NGROK_CFG%" >nul 2>&1
    if !errorlevel! equ 0 goto HAS_TOKEN
)

echo ====================================================================
echo   CAU HINH AUTHTOKEN NGROK LAN DAU (LUU VINH VIEN VAO MAY)
echo ====================================================================
echo   Dang mo trinh duyet den trang lay Authtoken mien phi cua Ngrok:
echo   https://dashboard.ngrok.com/get-started/your-authtoken
echo.
start "" "https://dashboard.ngrok.com/get-started/your-authtoken"
set /p "USER_TOKEN=Dan ma Authtoken Ngrok cua ban vao day roi nhan Enter: "

if "%USER_TOKEN%"=="" (
    echo [HUY] Ban chua nhap Authtoken!
    pause
    exit /b 1
)

"%NGROK_EXE%" config add-authtoken %USER_TOKEN% --config "%NGROK_CFG%"
if errorlevel 1 (
    echo [LOI] Authtoken khong hop le!
    pause
    exit /b 1
)
echo [OK] Da luu Authtoken thanh cong vao %NGROK_CFG% !
echo.

:HAS_TOKEN
echo ====================================================================
echo   CHON CHE DO CHAY NGROK:
echo   [1] Ngrok HTTPS/WebSocket (Khuyen dung - Mien phi 100%% khong can the,
echo       copy link https://xxxx.ngrok-free.app dan vao Chon may chu!)
echo   [2] Ngrok Raw TCP (Copy dia chi 0.tcp.ap.ngrok.io:XXXXX)
echo   [3] Doi ma Authtoken Ngrok khac
echo ====================================================================
set /p "MODE=Nhap 1, 2 hoac 3 (Mac dinh = 1): "
if "%MODE%"=="" set "MODE=1"

if "%MODE%"=="3" (
    del /f /q "%NGROK_CFG%" >nul 2>&1
    goto :eof
)

if "%MODE%"=="2" (
    echo Dang mo Ngrok TCP cum Singapore ^(ap^) cong 7550...
    "%NGROK_EXE%" tcp --region ap 7550 --config "%NGROK_CFG%"
) else (
    echo Dang mo Ngrok HTTPS/WebSocket cong 7552...
    echo Hay copy link https://xxxx.ngrok-free.app dan vao Chon may chu!
    "%NGROK_EXE%" http 7552 --config "%NGROK_CFG%"
)
pause
