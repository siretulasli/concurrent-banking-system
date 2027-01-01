@echo off
cd /d "%~dp0"
set "SPRING_PROFILES_ACTIVE=postgres"
set "BANK_HTTP_PORT=18080"
if not exist .env powershell.exe -NoProfile -Command "Set-Content -Encoding ascii -LiteralPath .env -Value ('POSTGRES_PASSWORD='+[guid]::NewGuid().ToString('N'))"
docker compose up -d --wait
if errorlevel 1 (
  echo Check Docker Desktop and BANK_PORT in .env, then retry.
  pause
  exit /b 1
)
call Run.cmd
pause
