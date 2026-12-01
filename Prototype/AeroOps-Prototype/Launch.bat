@echo off
cd /d "%~dp0"
where py >nul 2>nul
if not errorlevel 1 (
  py -3 serve.py
  pause
  exit /b
)
where python >nul 2>nul
if not errorlevel 1 (
  python serve.py
  pause
  exit /b
)
echo Python 3 is required. Install it from https://www.python.org/downloads/
echo Select Add Python to PATH during installation, then run Launch.bat again.
pause
