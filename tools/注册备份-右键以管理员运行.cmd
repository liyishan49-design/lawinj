@echo off
chcp 65001 >nul
title LVHENG - register backup task
echo.
echo   Registering daily backup task (02:00 daily)
echo   A UAC prompt will appear - click Yes.
echo.
powershell -NoProfile -ExecutionPolicy Bypass -Command "Start-Process -FilePath powershell -Verb RunAs -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-NoExit','-File','%~dp0register-backup-task.ps1'"
