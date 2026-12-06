@echo off
chcp 65001 >nul
title Tinh Linh Rong - Cloudflare Online Tunnel (Free 0d)
echo ====================================================================
echo   TINH LINH RONG ONLINE - CLOUDFLARE TUNNEL (MIEN PHI 100%%)
echo   Hay copy duong link https://xxxx.trycloudflare.com ben duoi
echo   va dan vao o "Dia chi Server" trong man hinh Chon may chu!
echo ====================================================================
echo.
cloudflared tunnel --url http://127.0.0.1:7552 --no-autoupdate
pause
