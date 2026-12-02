@echo off
title Install SJ Remote Starter (Auto-Start on Windows Boot)
net session >nul 2>&1
if %errorlevel% neq 0 (
    powershell -NoProfile -Command "Start-Process -FilePath '%~f0' -Verb RunAs"
    exit /b
)
set "TARGET_DIR=F:\ALKA SAREE\SJ SERVER"
if not exist "%TARGET_DIR%" mkdir "%TARGET_DIR%"
copy /Y "%~dp0SJ_Remote_Starter.ps1" "%TARGET_DIR%\SJ_Remote_Starter.ps1" >nul

:: Register Windows Scheduled Task to run silently on Windows startup with Admin rights
schtasks /Create /TN "SJ_Remote_Starter" /TR "powershell.exe -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File \"F:\ALKA SAREE\SJ SERVER\SJ_Remote_Starter.ps1\"" /SC ONLOGON /RL HIGHEST /F
schtasks /Run /TN "SJ_Remote_Starter"

echo.
echo ==========================================================
echo   SJ Remote Starter Installed & Running on Port 7621!
echo   Ab aap mobile app se SJ Server.ps1 start kar sakte ho.
echo ==========================================================
pause
