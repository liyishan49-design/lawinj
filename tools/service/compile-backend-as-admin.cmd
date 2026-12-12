@echo off
chcp 65001 >nul
title LVHENG - compile backend
echo.
echo   Compiling backend (stop LVHENG_APP -^> mvn package -^> restart LVHENG_APP)
echo   A UAC prompt will appear - click Yes.
echo.
powershell -NoProfile -ExecutionPolicy Bypass -Command "Start-Process -FilePath powershell -Verb RunAs -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-NoExit','-File','%~dp0compile-backend-as-admin.ps1'"
