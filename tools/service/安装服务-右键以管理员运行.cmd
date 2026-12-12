@echo off
chcp 65001 >nul
title LVHENG - install services
echo.
echo   Installing LVHENG Windows services (MySQL / Redis / Backend / Web)
echo   A UAC prompt will appear - click Yes.
echo.
powershell -NoProfile -ExecutionPolicy Bypass -Command "Start-Process -FilePath powershell -Verb RunAs -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-NoExit','-File','%~dp0install-services.ps1'"
