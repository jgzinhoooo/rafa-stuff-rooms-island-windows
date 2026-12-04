@echo off
cd /d "%~dp0"
if exist "Island.exe" (
    start "" "%~dp0Island.exe"
    exit /b 0
)
if not exist ".venv\Scripts\python.exe" (
    py -3.11 -m venv .venv || goto :erro
)
".venv\Scripts\python.exe" -m pip install -r windows\requirements.txt || goto :erro
".venv\Scripts\python.exe" windows\updater.py
".venv\Scripts\pythonw.exe" windows\main.py
exit /b %errorlevel%
:erro
echo Instale Python 3.11 de 64 bits com o Python Launcher e tente novamente.
pause
exit /b 1
