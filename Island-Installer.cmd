@echo off
cd /d "%~dp0"
py -3.11 windows\installer.py
if errorlevel 1 pause
