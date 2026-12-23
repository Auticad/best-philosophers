@echo off
rem Avvia Best Philosophers: prepara i segreti, accende i contenitori e apre il browser.
cd /d "%~dp0"
docker info >nul 2>&1
if errorlevel 1 (
  echo Docker Desktop non risponde. Avvialo, attendi che sia pronto e riprova.
  pause
  exit /b 1
)
powershell -NoProfile -ExecutionPolicy Bypass -File "scripts\init-secrets.ps1"
if errorlevel 1 goto errore
echo Avvio in corso. La prima volta servono alcuni minuti.
docker compose up -d --build
if errorlevel 1 goto errore
start "" http://localhost:8095
echo App avviata su http://localhost:8095
echo Per spegnerla: docker compose stop
timeout /t 8 >nul
exit /b 0
:errore
echo Qualcosa non ha funzionato: leggi il messaggio qui sopra.
pause
exit /b 1
