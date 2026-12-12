@echo off
chcp 65001 >nul
title LawinJ 停止
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\stop-all.ps1" %*
echo.
pause
