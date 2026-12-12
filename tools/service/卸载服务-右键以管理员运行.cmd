@echo off
chcp 65001 >nul
title LVHENG - uninstall services
echo.
echo   Uninstalling LVHENG Windows services (data will be kept)
echo   A UAC prompt will appear - click Yes.
echo.
powershell -NoProfile -ExecutionPolicy Bypass -Command "Start-Process -FilePath powershell -Verb RunAs -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-NoExit','-File','%~dp0uninstall-services.ps1'"
