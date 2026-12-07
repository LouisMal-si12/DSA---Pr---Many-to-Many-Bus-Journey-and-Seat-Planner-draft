@echo off
cd /d "%~dp0\.."
call scripts\build.bat >nul || exit /b 1
java -Dfile.encoding=UTF-8 -cp out com.busplanner.app.BenchmarkMain %*
