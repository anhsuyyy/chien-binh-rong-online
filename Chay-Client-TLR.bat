@echo off
cd /d "%~dp0Client"
if exist "game.jar.new" (
    powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*game.jar*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }" >nul 2>&1
    timeout /t 1 /nobreak >nul
    move /y "game.jar.new" "game.jar" >nul 2>&1
)
start "" "jre\bin\javaw.exe" "-Dfile.encoding=UTF-8" -jar "game.jar"
