@echo off
setlocal
cd /d "%~dp0.."
call mvn -B -ntp verify
if errorlevel 1 exit /b %errorlevel%
java -Xmx6g -jar target/yomgaq.jar run %*
