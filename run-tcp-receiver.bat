@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"
if not exist out\Main.class call build.bat
if not exist out\Main.class exit /b 1
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp out Main --mode tcp-receiver --port 6020 --out received %*
pause
endlocal
