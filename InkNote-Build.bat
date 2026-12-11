@echo off
title InkNote bauen
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\build-and-install.ps1"
echo.
echo Fertig. Fenster kann geschlossen werden.
pause
