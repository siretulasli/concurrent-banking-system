@echo off
cd /d "%~dp0"
set "SPRING_PROFILES_ACTIVE=demo"
set "BANK_HTTP_PORT=18081"
call Run.cmd
pause
