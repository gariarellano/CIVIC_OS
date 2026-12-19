@echo off
rem Emulador de la computadora del Civic LX 2013 para probar Civic OS sin ir al auto.
cd /d "%~dp0"
where python >nul 2>nul
if errorlevel 1 (
  where py >nul 2>nul
  if errorlevel 1 (
    echo No encuentro Python. Instalalo desde https://www.python.org/downloads/windows/ y marca "Add python.exe to PATH".
    pause
    exit /b 1
  )
  py -3 civic_emulador.py %*
) else (
  python civic_emulador.py %*
)
pause
