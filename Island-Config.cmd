@echo off
cd /d "%~dp0"
if not exist ".venv\Scripts\python.exe" (
    py -3.11 -m venv .venv || goto :erro
)
".venv\Scripts\python.exe" -m pip install -r windows\requirements.txt || goto :erro
".venv\Scripts\pythonw.exe" windows\config_app.py
exit /b %errorlevel%
:erro
echo Instale Python 3.11 de 64 bits com o Python Launcher e tente novamente.
pause
exit /b 1
