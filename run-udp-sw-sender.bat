@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"
if not exist out\Main.class call build.bat
if not exist out\Main.class exit /b 1
set HOST=%1
if "%HOST%"=="" set HOST=127.0.0.1
set PORT=%2
if "%PORT%"=="" set PORT=6021
set FILE=%3
if "%FILE%"=="" set FILE=testdata\test50mb.bin
set LOSS=%4
if "%LOSS%"=="" set LOSS=0
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp out Main --mode udp-sw-sender --host %HOST% --port %PORT% --file %FILE% --loss %LOSS% --csv docs\measurements.csv
pause
endlocal
