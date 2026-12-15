@echo off
chcp 65001 >nul
title Tinh Linh Rồng 2D — KryoNet Server (TCP :7550 / HTTP :7551)
cd /d "%~dp0Server"
if not exist "lib" mkdir "lib"
copy /Y "..\Client\game.jar" "lib\game-proto.jar" >nul
echo [TLR] Đang biên dịch mã nguồn Server Java (--release 11)...
"..\Client\jre\bin\javac.exe" --release 11 -encoding UTF-8 -cp "lib\game-proto.jar" -d "classes" src\tlr\server\*.java
if errorlevel 1 (
    echo [LỖI] Biên dịch thất bại!
    pause
    exit /b 1
)
echo [TLR] Đang khởi động KryoNet Server tại 127.0.0.1:7550...
"..\Client\jre\bin\java.exe" -Xms512M -Xmx2G -XX:+UseG1GC -XX:MaxGCPauseMillis=50 "-Dfile.encoding=UTF-8" "-Dtlr.serverDir=%~dp0Server" -cp "classes;lib\game-proto.jar" tlr.server.TlrServerMain
pause
