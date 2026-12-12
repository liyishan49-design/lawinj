@echo off
chcp 936 >nul
title 律衡 · 停止全部服务
net session >nul 2>&1
if errorlevel 1 (
  echo 需要管理员权限：请右键本文件，选择「以管理员身份运行」。
  pause
  exit /b 1
)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0stop-services.ps1"
