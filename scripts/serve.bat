@echo off
setlocal
cd /d "%~dp0.."
java -Xmx4g -jar target/yomgaq.jar serve --report reports/kazan %*
