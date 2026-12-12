@echo off
chcp 936 >nul
title 安装律衡签名证书（本机所有用户，需要管理员）
net session >nul 2>&1
if errorlevel 1 (
  echo 请右键本文件，选择「以管理员身份运行」。
  pause
  exit /b 1
)
echo 将把「律衡律师事务所」内部代码签名证书装入本机信任存储（所有用户）。
echo.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install-cert.ps1" -Scope LocalMachine
echo.
pause
