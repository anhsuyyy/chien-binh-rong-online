@echo off
chcp 65001 >nul
title Tinh Linh Rong - Dong Bo Hinh Anh Assets_Game Vao Server & Client
python "%~dp0scripts\sync_assets.py"
echo.
echo [OK] Da dong bo toan bo hinh anh trong Assets_Game\ vao game!
pause
