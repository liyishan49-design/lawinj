@echo off
chcp 65001 >nul
title LawinJ 启动
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\start-all.ps1" %*
echo.
pause
