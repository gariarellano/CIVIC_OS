@echo off
rem Emulador de la computadora del Civic LX 2013 para probar Civic OS sin ir al auto.
cd /d "%~dp0"
rem Primero "py -3": en muchas PCs "python" es el alias de la Microsoft Store y no abre nada.
py -3 --version >nul 2>nul
if not errorlevel 1 (
  py -3 civic_emulador.py %*
  goto fin
)
python --version >nul 2>nul
if not errorlevel 1 (
  python civic_emulador.py %*
  goto fin
)
echo No encuentro Python. Instalalo desde https://www.python.org/downloads/windows/ y marca "Add python.exe to PATH".
:fin
pause
