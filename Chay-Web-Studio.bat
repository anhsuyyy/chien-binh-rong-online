@echo off
chcp 65001 >nul
title Tinh Linh Rồng 2D — Web Studio (:18888)
cd /d "%~dp0Studio"
start "" "http://127.0.0.1:18888"
node server.mjs
pause
