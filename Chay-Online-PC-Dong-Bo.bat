@echo off
chcp 65001 >nul
title Tinh Linh Rong - Chay Online Tren PC (Tu Dong Tro Trang Chu & Dong Bo Cloud)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\pc_online_sync.ps1"
pause
