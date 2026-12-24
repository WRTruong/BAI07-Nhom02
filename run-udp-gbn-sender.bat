@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"
if not exist out\Main.class call build.bat
if not exist out\Main.class exit /b 1
set HOST=%1
if "%HOST%"=="" set HOST=localhost
set PORT=%2
if "%PORT%"=="" set PORT=6021
set FILE=%3
if "%FILE%"=="" set FILE=testdata\test50mb.bin
set WINDOW=%4
if "%WINDOW%"=="" set WINDOW=8
set LOSS=%5
if "%LOSS%"=="" set LOSS=0
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp out Main --mode udp-gbn-sender --host %HOST% --port %PORT% --file %FILE% --window %WINDOW% --loss %LOSS% --csv docs\measurements.csv
pause
endlocal
