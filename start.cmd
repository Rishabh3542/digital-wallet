@echo off
setlocal
cd /d "%~dp0"
docker compose version >nul 2>&1
if errorlevel 1 (
  echo Install Docker Desktop and start its Linux engine first.
  exit /b 1
)
if not exist .env (
  powershell.exe -NoProfile -Command "Set-Content -Path .env -Encoding ASCII -Value ('DB_PASSWORD=' + [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N'))"
  if errorlevel 1 exit /b 1
)
docker compose up --build --detach
if errorlevel 1 exit /b 1
echo Waiting for Paise...
powershell.exe -NoProfile -Command "for ($i=0; $i -lt 60; $i++) { try { $null=Invoke-RestMethod -Uri 'http://127.0.0.1:8080/api/csrf' -TimeoutSec 3; exit 0 } catch { Start-Sleep -Seconds 2 } }; exit 1"
if errorlevel 1 (
  echo Run docker compose logs app to diagnose startup.
  exit /b 1
)
echo Open http://127.0.0.1:8080
