@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"
if not exist out\Main.class call build.bat
if not exist out\Main.class exit /b 1
set LOSS=%1
if "%LOSS%"=="" set LOSS=0
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp out Main --mode udp-gbn-receiver --port 6021 --out received --simulate-loss %LOSS%
pause
endlocal
