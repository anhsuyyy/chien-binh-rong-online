@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion
title Tinh Linh Rong - Cloudflare Tunnel Co Dinh (Named Tunnel)
cd /d "%~dp0"

echo ====================================================================
echo   TINH LINH RONG ONLINE - CLOUDFLARE TUNNEL CO DINH (KHONG DOI LINK)
echo ====================================================================
echo.

set "TOKEN_FILE=%~dp0cloudflare_token.txt"

if exist "%TOKEN_FILE%" goto :RUN_TUNNEL

echo [Lan dau chay] Hay dan Token Cloudflare Tunnel cua ban vao day
echo (chi dan chuoi eyJ..., KHONG dan ca dong lenh cloudflared):
echo.
set /p "CF_TOKEN=Dan Token: "
if "!CF_TOKEN!"=="" (
    echo [LOI] Ban chua dan Token!
    pause
    exit /b 1
)
>"%TOKEN_FILE%" echo !CF_TOKEN!
echo.
echo [OK] Da luu Token vao file cloudflare_token.txt!
echo.

:RUN_TUNNEL
set /p CF_TOKEN=<"%TOKEN_FILE%"
set "CF_TOKEN=!CF_TOKEN: =!"
echo Dang ket noi Cloudflare Tunnel co dinh...
echo (Giu cua so nay mo khi dang choi Online. Bam Ctrl+C de tat.)
echo.
cloudflared tunnel --no-autoupdate run --token !CF_TOKEN!
pause
