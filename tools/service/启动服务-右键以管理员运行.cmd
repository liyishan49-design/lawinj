@echo off
chcp 65001 >nul
title LVHENG - start services
echo.
echo   Starting LVHENG Windows services (MySQL / Backend / Web)
echo   A UAC prompt will appear - click Yes.
echo.
powershell -NoProfile -ExecutionPolicy Bypass -Command "Start-Process -FilePath powershell -Verb RunAs -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-NoExit','-File','%~dp0start-services.ps1'"
