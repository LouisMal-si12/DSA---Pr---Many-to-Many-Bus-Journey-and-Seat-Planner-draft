@echo off
REM Bien dich toan bo ma nguon (main + test) vao thu muc out\ - chi can JDK 11+ (khong can Maven).
setlocal enabledelayedexpansion
cd /d "%~dp0\.."
if exist out rmdir /s /q out
mkdir out
REM Ghi danh sach file .java, doi \ thanh / va dat trong ngoac kep de duong dan co dau cach van dung.
(for /r src %%f in (*.java) do (set "p=%%f" & echo "!p:\=/!")) > out\sources.txt
javac --release 11 -encoding UTF-8 -d out @out\sources.txt || exit /b 1
echo Bien dich xong -^> out\
