@echo off
chcp 936 >nul
title 安装律衡签名证书（仅当前用户）
echo 将把「律衡律师事务所」内部代码签名证书装入当前用户的信任存储。
echo 不需要管理员权限，只影响当前登录账户。
echo.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install-cert.ps1" -Scope CurrentUser
echo.
pause
