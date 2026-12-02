@echo off
title Install SJ PC Remote Agent (Auto-Start)
net session >nul 2>&1
if %errorlevel% neq 0 (
    powershell -NoProfile -Command "Start-Process -FilePath '%~f0' -Verb RunAs"
    exit /b
)
set "AGENT_DIR=F:\ALKA SAREE\SJ SERVER\PC_Remote_Agent"
if not exist "%AGENT_DIR%" mkdir "%AGENT_DIR%"
copy /Y "%~dp0SJ_PC_Agent.ps1" "%AGENT_DIR%\SJ_PC_Agent.ps1" >nul

schtasks /Create /TN "SJ_PC_Remote_Agent" /TR "powershell.exe -WindowStyle Hidden -NoProfile -ExecutionPolicy Bypass -File \"%AGENT_DIR%\SJ_PC_Agent.ps1\"" /SC ONLOGON /RL HIGHEST /F
start "" /min powershell.exe -WindowStyle Hidden -NoProfile -ExecutionPolicy Bypass -File "%AGENT_DIR%\SJ_PC_Agent.ps1"
echo.
echo SJ PC Remote Agent Installed & Started on Port 7621!
echo Ab Windows on hote hi ye automatically background me chalega.
pause
