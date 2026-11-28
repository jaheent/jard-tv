@echo off
setlocal
title JardTV - Offline Android TV Detox Wizard

where powershell >nul 2>&1
if errorlevel 1 (
    echo [jard-tv] ERROR: PowerShell is required on Windows to run the interactive TUI.
    pause
    exit /b 1
)

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0jard-tv.ps1" %*
set "EXIT_CODE=%ERRORLEVEL%"
echo.
pause
exit /b %EXIT_CODE%
