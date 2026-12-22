@echo off
REM Bien dich toan bo project vao thu muc out\
chcp 65001 >nul
setlocal
cd /d "%~dp0"

if not exist out mkdir out

echo [BUILD] Dang bien dich src\*.java ...
javac --release 17 -encoding UTF-8 -d out src\*.java
if errorlevel 1 (
    echo [BUILD] THAT BAI - xem loi ben tren.
    pause
    exit /b 1
)
echo [BUILD] OK - file .class trong thu muc out\
dir /b out
endlocal
