@echo off
cd /d "%~dp0"
echo http://127.0.0.1:%BANK_HTTP_PORT%/
if not defined BANK_NO_BROWSER start "" /b powershell.exe -NoProfile -WindowStyle Hidden -Command "foreach($attempt in 1..60){try{ $m=Invoke-RestMethod ('http://127.0.0.1:'+ $env:BANK_HTTP_PORT +'/api/mode') -TimeoutSec 1; if($m.storage){Start-Process ('http://127.0.0.1:'+ $env:BANK_HTTP_PORT +'/'); break} }catch{}; Start-Sleep -Seconds 1}"
if exist "runtime\classes" (
  java -cp "runtime/classes;runtime/lib/*" io.github.siretulasli.banking.ConcurrentBankingSystemApplication
) else (
  call mvnw.cmd spring-boot:run
)
