@echo off
chcp 936 >nul
title 律衡客户端 安装
cd /d "%~dp0"
echo.
echo   律衡客户端 安装程序
echo   正在调用安装脚本，请稍候...
echo.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install-client.ps1"
echo.
pause
